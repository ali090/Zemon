package app.zemon.ui

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode

sealed interface Screen {
    data class Source(val sourceId: Long, val query: String = "") : Screen
    data class Search(val query: String) : Screen
    data class Details(val sourceId: Long, val anime: SAnime) : Screen
    data class Watch(val sourceId: Long, val anime: SAnime, val episodes: List<SEpisode>, val index: Int) : Screen
    data object Settings : Screen
    data object Downloads : Screen
    data object ErrorLog : Screen
    data object Health : Screen
    data object Stats : Screen
    data object History : Screen
    data class Web(val url: String) : Screen
}

class Nav(val push: (Screen) -> Unit, val pop: () -> Unit, val openTab: (Int) -> Unit = {})
