package app.zemon

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.View
import android.widget.RemoteViews
import app.zemon.data.Store
import app.zemon.ui.Tr
import eu.kanade.tachiyomi.network.NetworkHelper
import okhttp3.Request
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.concurrent.thread

/** Home-screen widget showing the latest unfinished episode; tapping it opens that anime. */
class ContinueWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        thread {
            try { update(context, manager, ids) } finally { pending.finish() }
        }
    }

    companion object {
        const val ACTION_OPEN = "app.zemon.OPEN_DETAILS"

        /** Called by the app after the watch history changed. */
        fun refresh(context: Context) {
            val ctx = context.applicationContext
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, ContinueWidget::class.java))
            if (ids.isEmpty()) return
            thread { runCatching { update(ctx, mgr, ids) } }
        }

        private fun update(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
            val store = runCatching { Injekt.get<Store>() }.getOrNull()
            val lang = store?.lang?.value ?: "en"
            val e = runCatching { store?.continueWatching()?.firstOrNull() }.getOrNull()
            val views = RemoteViews(ctx.packageName, R.layout.widget_continue)
            views.setTextViewText(R.id.widget_label, Tr.t(lang, "Continue watching"))
            if (e == null) {
                views.setTextViewText(R.id.widget_title, Tr.t(lang, "Nothing to continue yet"))
                views.setTextViewText(R.id.widget_episode, "")
                views.setViewVisibility(R.id.widget_progress, View.GONE)
                views.setViewVisibility(R.id.widget_thumb, View.GONE)
                views.setOnClickPendingIntent(
                    R.id.widget_root,
                    PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
                )
                mgr.updateAppWidget(ids, views)
                return
            }
            views.setTextViewText(R.id.widget_title, e.animeTitle)
            views.setTextViewText(R.id.widget_episode, e.episodeName)
            views.setViewVisibility(R.id.widget_progress, View.VISIBLE)
            views.setProgressBar(R.id.widget_progress, 100, (e.fraction * 100).toInt(), false)
            val open = Intent(ctx, MainActivity::class.java)
                .setAction(ACTION_OPEN)
                .putExtra("sid", e.sourceId)
                .putExtra("url", e.animeUrl)
                .putExtra("title", e.animeTitle)
                .putExtra("thumb", e.thumb)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(ctx, (e.sourceId xor e.animeUrl.hashCode().toLong()).toInt(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            // Show text right away; the poster follows once it has been downloaded.
            views.setViewVisibility(R.id.widget_thumb, View.GONE)
            mgr.updateAppWidget(ids, views)

            val bmp = e.thumb?.let { loadThumb(it) } ?: return
            views.setImageViewBitmap(R.id.widget_thumb, bmp)
            views.setViewVisibility(R.id.widget_thumb, View.VISIBLE)
            mgr.updateAppWidget(ids, views)
        }

        private fun loadThumb(url: String): Bitmap? = runCatching {
            val client = Injekt.get<NetworkHelper>().client
            client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) return null
                val full = BitmapFactory.decodeStream(r.body.byteStream()) ?: return null
                val h = 240
                val w = (full.width * (h / full.height.toFloat())).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(full, w, h, true)
            }
        }.getOrNull()
    }
}
