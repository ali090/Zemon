package app.zemon.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.zemon.data.Store
import app.zemon.ext.ExtensionManager

@Composable
fun LibraryTab(manager: ExtensionManager, store: Store, modifier: Modifier, nav: Nav) {
    val library by store.library.collectAsState()
    val installed by manager.installed.collectAsState()
    val sourceById = installed.flatMap { it.sources }.associateBy { it.id }
    var onlyFav by remember { mutableStateOf(false) }
    val shown = library.filter { if (onlyFav) it.favorite else it.inLibrary }.sortedByDescending { it.addedAt }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            FilterChip(selected = !onlyFav, onClick = { onlyFav = false }, label = { Text("Library") })
            FilterChip(
                selected = onlyFav, onClick = { onlyFav = true }, label = { Text("Favorites") },
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        if (shown.isEmpty()) {
            ErrorText(if (onlyFav) "No favorites yet. Tap the heart on an anime page." else "Library is empty. Tap the bookmark on an anime page.")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(shown, key = { it.sourceId.toString() + it.url }) { e ->
                    PosterCard(
                        title = e.title, thumb = e.thumb, headers = rememberHeaders(sourceById[e.sourceId]),
                        onClick = { nav.push(Screen.Details(e.sourceId, e.toAnime())) },
                    )
                }
            }
        }
    }
}
