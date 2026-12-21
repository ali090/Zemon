package app.zemon.ui

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

/** Full-screen cover with pinch zoom and a save button. */
@Composable
fun CoverDialog(url: String, headers: NetworkHeaders?, source: AnimeSource?, title: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val lang = LocalLang.current
    val scope = rememberCoroutineScope()
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(
                model = ImageRequest.Builder(ctx).data(url).apply { headers?.let { httpHeaders(it) } }.build(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            offset = if (scale <= 1f) Offset.Zero else offset + pan
                        }
                    }
                    .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
            )
            Row(Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                IconButton(onClick = {
                    scope.launch {
                        val ok = saveCover(ctx, source, url, title)
                        Toast.makeText(ctx, Tr.t(lang, if (ok) "Cover saved" else "Could not save the cover"), Toast.LENGTH_SHORT).show()
                    }
                }) { Icon(Icons.Default.Download, null, tint = Color.White) }
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, null, tint = Color.White) }
            }
        }
    }
}

private suspend fun saveCover(ctx: Context, source: AnimeSource?, url: String, title: String): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            val client = Injekt.get<NetworkHelper>().client
            val req = Request.Builder().url(url).apply { (source as? AnimeHttpSource)?.headers?.let { headers(it) } }.build()
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@runCatching false
                val type = r.body.contentType()?.let { it.type + "/" + it.subtype } ?: "image/jpeg"
                val ext = when { "png" in type -> "png"; "webp" in type -> "webp"; else -> "jpg" }
                val bytes = r.body.bytes()
                val name = title.filter { it.isLetterOrDigit() || it == ' ' }.trim().take(60).ifEmpty { "cover" } + "." + ext
                if (Build.VERSION.SDK_INT >= 29) {
                    val cv = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(MediaStore.Images.Media.MIME_TYPE, type)
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Zemon")
                    }
                    val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return@runCatching false
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                } else {
                    val dir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Zemon").apply { mkdirs() }
                    File(dir, name).writeBytes(bytes)
                }
                true
            }
        }.getOrDefault(false)
    }
