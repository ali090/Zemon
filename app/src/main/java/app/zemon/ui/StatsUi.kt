package app.zemon.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zemon.data.Store

/** Viewing statistics computed from the watch history (one entry per episode). */
@Composable
fun StatsScreen(store: Store, nav: Nav) {
    val history by store.history.collectAsState()
    val library by store.library.collectAsState()
    val now = System.currentTimeMillis()
    val day = 24L * 60 * 60 * 1000

    val watched = history.filter { it.finished }
    val ms = history.sumOf { if (it.finished && it.durationMs > 0) it.durationMs else it.positionMs }
    val week = watched.count { now - it.updatedAt < 7 * day }
    val month = watched.count { now - it.updatedAt < 30 * day }
    val top = watched.groupBy { it.sourceId to it.animeUrl }
        .map { (_, v) -> v.first().animeTitle to v.size }
        .sortedByDescending { it.second }
        .take(5)

    @Composable
    fun Tile(label: String, value: String, modifier: Modifier) {
        val shape = RoundedCornerShape(16.dp)
        Column(modifier.glass(shape).padding(16.dp)) {
            Text(value, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Bar("Statistics", nav.pop)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile("Hours watched", "%.1f".format(ms / 3_600_000.0), Modifier.weight(1f))
                Tile("Episodes watched", watched.size.toString(), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile("This week", week.toString(), Modifier.weight(1f))
                Tile("This month", month.toString(), Modifier.weight(1f))
            }
            Tile("Library", library.count { it.inLibrary }.toString(), Modifier.fillMaxWidth())
            if (top.isNotEmpty()) {
                SectionTitle("Most watched")
                val max = top.first().second.coerceAtLeast(1)
                top.forEach { (title, n) ->
                    Column {
                        Row(Modifier.fillMaxWidth()) {
                            Text(title, maxLines = 1, modifier = Modifier.weight(1f))
                            Text(n.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        LinearProgressIndicator(progress = { n / max.toFloat() }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    }
                }
            }
            Text(
                "Based on your watch history. Clearing the history resets these numbers.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
            )
        }
    }
}
