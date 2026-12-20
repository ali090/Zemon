package app.zemon.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.zemon.data.ErrorLog
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ErrorLogScreen(nav: Nav) {
    val ctx = LocalContext.current
    val log = remember { Injekt.get<ErrorLog>() }
    val items by log.items.collectAsState()
    var open by remember { mutableStateOf<Long?>(null) }
    val fmt = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.US) }

    Column(Modifier.fillMaxSize()) {
        Bar("Source error log", nav.pop)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            TextButton(onClick = {
                val text = items.joinToString("\n\n") { "[${fmt.format(Date(it.time))}] ${it.source} / ${it.action}\n${it.message}\n${it.trace}" }
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("errors", text))
            }) { Text("Copy all") }
            TextButton(onClick = {
                val text = items.joinToString("\n\n") { "[${fmt.format(Date(it.time))}] ${it.source} / ${it.action}\n${it.message}\n${it.trace}" }
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_SUBJECT, "Zemon error log")
                    putExtra(android.content.Intent.EXTRA_TEXT, text)
                }
                ctx.startActivity(android.content.Intent.createChooser(send, null))
            }) { Text("Share") }
            TextButton(onClick = { log.clear() }) { Text("Clear") }
        }
        if (items.isEmpty()) {
            ErrorText("No errors recorded.")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(items, key = { it.time.toString() + it.source + it.action }) { r ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        overlineContent = { Text("${fmt.format(Date(r.time))}  ·  ${r.action}") },
                        headlineContent = { Text(r.source, color = MaterialTheme.colorScheme.primary) },
                        supportingContent = {
                            Text(
                                if (open == r.time) r.message + "\n\n" + r.trace else r.message,
                                maxLines = if (open == r.time) Int.MAX_VALUE else 3,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        modifier = Modifier.clickable { open = if (open == r.time) null else r.time },
                    )
                }
            }
        }
    }
}
