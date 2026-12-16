package app.zemon.ext

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.Request
import uy.kohesive.injekt.injectLazy
import java.io.File

/**
 * Same mechanism as Aniyomi's PackageInstallerInstallerAnime: a PackageInstaller
 * session (MODE_FULL_INSTALL), result delivered to a broadcast receiver; when the
 * system needs the user it hands us an intent that we start with NEW_TASK.
 */
class ExtensionInstaller(private val context: Context) {

    private val network: NetworkHelper by injectLazy()
    private val packageInstaller = context.packageManager.packageInstaller

    val states = MutableStateFlow<Map<String, InstallState>>(emptyMap())

    // sessionId -> pkgName
    private val sessions = HashMap<Int, String>()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
            val pkg = sessions[sessionId] ?: intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
            when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    val userAction = if (Build.VERSION.SDK_INT >= 33) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                    if (userAction == null) {
                        Log.e(TAG, "Fatal error for $intent")
                        finish(pkg, InstallState.Error("Installer returned no action"))
                        return
                    }
                    userAction.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(userAction)
                }
                PackageInstaller.STATUS_SUCCESS -> finish(pkg, null)
                PackageInstaller.STATUS_FAILURE_ABORTED -> finish(pkg, null)
                else -> {
                    val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Install failed"
                    finish(pkg, InstallState.Error(msg))
                }
            }
        }
    }

    init {
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(INSTALL_ACTION),
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    private fun finish(pkg: String?, state: InstallState?) {
        if (pkg == null) return
        states.update { if (state == null) it - pkg else it + (pkg to state) }
    }

    suspend fun install(ext: AvailableExtension) {
        val pkg = ext.pkgName
        states.update { it + (pkg to InstallState.Downloading) }
        try {
            val file = withContext(Dispatchers.IO) { download(ext) }
            states.update { it + (pkg to InstallState.Installing) }
            withContext(Dispatchers.IO) { commit(pkg, file) }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to install ${ext.pkgName}", e)
            finish(pkg, InstallState.Error(e.message ?: e.javaClass.simpleName))
        }
    }

    private suspend fun download(ext: AvailableExtension): File {
        val dir = File(context.cacheDir, "ext-downloads").apply { mkdirs() }
        val out = File(dir, "${ext.pkgName}.apk")
        network.client.newCall(Request.Builder().url(ext.apkUrl).build()).awaitSuccess().use { resp ->
            resp.body.byteStream().use { input -> out.outputStream().use { input.copyTo(it) } }
        }
        return out
    }

    private fun commit(pkg: String, file: File) {
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        params.setSize(file.length())
        val sessionId = packageInstaller.createSession(params)
        sessions[sessionId] = pkg
        try {
            packageInstaller.openSession(sessionId).use { session ->
                file.inputStream().use { input ->
                    session.openWrite(pkg, 0, file.length()).use { output ->
                        input.copyTo(output)
                        session.fsync(output)
                    }
                }
                val sender = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    Intent(INSTALL_ACTION).setPackage(context.packageName),
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0,
                ).intentSender
                session.commit(sender)
            }
        } catch (e: Exception) {
            packageInstaller.abandonSession(sessionId)
            throw e
        } finally {
            file.delete()
        }
    }

    /** Install an APK the user picked from storage (same session mechanism). */
    suspend fun installLocal(uri: Uri) {
        states.update { it + ("local" to InstallState.Installing) }
        try {
            withContext(Dispatchers.IO) {
                val f = File(context.cacheDir, "local-ext.apk")
                context.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                commit("local", f)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to install local apk", e)
            finish("local", InstallState.Error(e.message ?: e.javaClass.simpleName))
        }
    }

    fun uninstall(pkgName: String) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkgName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    companion object {
        private const val TAG = "ExtensionInstaller"
        private const val INSTALL_ACTION = "app.zemon.INSTALL_ACTION"
    }
}
