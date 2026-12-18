package app.zemon.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.zemon.data.logError
import app.zemon.ext.ExtensionManager
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private sealed interface Health {
    data object Pending : Health
    data object Running : Health
    data class Ok(val ms: Long, val count: Int) : Health
    data class Fail(val message: String) : Health
}

@Composable
fun HealthScreen(manager: ExtensionManager, nav: Nav) {
    val installed by manager.installed.collectAsState()
    val sources = remember(installed) { installed.flatMap { it.sources }.filterIsInstance<AnimeCatalogueSource>() }
    val results = remember { mutableStateMapOf<Long, Health>() }
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    var running by remember { mutableStateOf(false) }

    fun runAll(onlyFailed: Boolean) {
        job?.cancel()
        val targets = sources.filter { !onlyFailed || results[it.id] is Health.Fail || results[it.id] == null }
        targets.forEach { results[it.id] = Health.Pending }
        job = scope.launch {
            running = true
            val gate = Semaphore(3)
            try {
                coroutineScope {
                    targets.map { s ->
                        async {
                            gate.withPermit {
                                results[s.id] = Health.Running
                                val t0 = System.currentTimeMillis()
                                results[s.id] = try {
                                    val page = withContext(Dispatchers.IO) {
                                        withTimeout(20_000) { s.getPopularAnime(1) }
                                    }
                                    if (page.animes.isEmpty()) Health.Fail("Returned no results")
                                    else Health.Ok(System.currentTimeMillis() - t0, page.animes.size)
                                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                                    Health.Fail("Timed out (20s)")
                                } catch (e: Throwable) {
                                    e.rethrowIfCancelled()
                                    logError(s.name, "health", e)
                                    Health.Fail(e.readable())
                                }
                            }
                        }
                    }.awaitAll()
                }
            } finally {
                running = false
            }
        }
    }

    LaunchedEffect(sources.size) { if (sources.isNotEmpty() && results.isEmpty()) runAll(false) }

    val ok = results.values.count { it is Health.Ok }
    val bad = results.values.count { it is Health.Fail }

    Column(Modifier.fillMaxSize()) {
        Bar("Source health check", nav.pop)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Working: $ok   Failing: $bad", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row {
                if (bad > 0 && !running) TextButton(onClick = { runAll(true) }) { Text("Retry failed") }
                TextButton(onClick = { runAll(false) }, enabled = !running) { Text("Test all") }
            }
        }
        if (sources.isEmpty()) {
            ErrorText("No sources installed.")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(sources, key = { it.id }) { s ->
                    val h = results[s.id]
                    ListItem(
                        modifier = Modifier.clickable { nav.push(Screen.Source(s.id)) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(s.name, maxLines = 1) },
                        supportingContent = {
                            val line = when (h) {
                                is Health.Ok -> "${h.ms} ms  ·  ${h.count} results"
                                is Health.Fail -> h.message
                                Health.Running -> "Testing…"
                                else -> "Waiting…"
                            }
                            Text(line, maxLines = 2, color = if (h is Health.Fail) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        trailingContent = {
                            when (h) {
                                is Health.Ok -> Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF22C55E))
                                is Health.Fail -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (s is AnimeHttpSource) TextButton(onClick = { nav.push(Screen.Web(s.baseUrl)) }) { Text("Open site") }
                                    Icon(Icons.Default.Error, null, tint = MaterialTheme.colorScheme.error)
                                }
                                Health.Running -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                else -> {}
                            }
                        },
                    )
                }
            }
        }
    }
}
