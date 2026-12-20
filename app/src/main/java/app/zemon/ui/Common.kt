package app.zemon.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import coil3.network.NetworkHeaders
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun ErrorText(message: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Text(message, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
fun Bar(title: String, onBack: () -> Unit, actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}) {
    TopAppBar(
        colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent,
        ),
        actions = actions,
        title = { Text(title, maxLines = 1) },
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
        },
    )
}

fun AnimeSource.imageHeaders(): NetworkHeaders {
    val b = NetworkHeaders.Builder()
    if (this is AnimeHttpSource) {
        headers.names().forEach { n -> headers[n]?.let { b.add(n, it) } }
    }
    return b.build()
}

fun Throwable.readable(): String = "${javaClass.simpleName}: ${message ?: ""}".trim()

fun Throwable.rethrowIfCancelled() {
    if (this is kotlinx.coroutines.CancellationException) throw this
}

/** Error text plus Retry / "open site in browser" (for Cloudflare-style verification). */
@androidx.compose.runtime.Composable
fun ErrorWithActions(message: String, source: eu.kanade.tachiyomi.animesource.AnimeSource?, nav: Nav, onRetry: () -> Unit) {
    androidx.compose.foundation.layout.Column(
        androidx.compose.ui.Modifier.fillMaxWidth(),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
    ) {
        Text(message, color = MaterialTheme.colorScheme.error, modifier = androidx.compose.ui.Modifier.padding(16.dp))
        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.OutlinedButton(onClick = onRetry) { Text("Retry") }
            val base = (source as? eu.kanade.tachiyomi.animesource.online.AnimeHttpSource)?.baseUrl
            if (!base.isNullOrBlank()) {
                androidx.compose.material3.Button(onClick = { nav.push(Screen.Web(base)) }) { Text("Open site in browser") }
            }
        }
    }
}


/** Copies [text] to the clipboard and confirms with a toast (long-press on titles, like Aniyomi). */
fun copyText(ctx: android.content.Context, text: String, lang: String) {
    (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
        .setPrimaryClip(android.content.ClipData.newPlainText("text", text))
    android.widget.Toast.makeText(ctx, Tr.t(lang, "Copied"), android.widget.Toast.LENGTH_SHORT).show()
}
