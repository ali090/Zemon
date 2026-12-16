package app.zemon.ui

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode

sealed interface Screen {
    data class Source(val sourceId: Long) : Screen
    data class Details(val sourceId: Long, val anime: SAnime) : Screen
    data class Watch(val sourceId: Long, val anime: SAnime, val episode: SEpisode) : Screen
}
