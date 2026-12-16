package app.zemon.player

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Hoster.Companion.toHosterList
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.animesource.online.ParsedAnimeHttpSource

/**
 * Port of Aniyomi's ui/player/loader/EpisodeLoader (online sources only).
 */
object EpisodeLoader {

    suspend fun getHosters(episode: SEpisode, source: AnimeSource): List<Hoster> {
        if (source !is AnimeHttpSource) error("source not supported")
        return if (checkHasHosters(source)) {
            source.getHosterList(episode).let { source.run { it.sortHosters() } }
        } else {
            @Suppress("DEPRECATION")
            source.getVideoList(episode).let { source.run { it.sortVideos() } }.toHosterList()
        }
    }

    private fun checkHasHosters(source: AnimeHttpSource): Boolean {
        var current: Class<in AnimeHttpSource> = source.javaClass
        while (true) {
            if (current == ParsedAnimeHttpSource::class.java ||
                current == AnimeHttpSource::class.java ||
                current == AnimeSource::class.java
            ) return false
            if (current.declaredMethods.any {
                    it.name in listOf("getHosterList", "hosterListRequest", "hosterListParse")
                }
            ) return true
            current = current.superclass ?: return false
        }
    }

    /** Videos of one hoster; throws on failure so the UI can show the real error. */
    suspend fun getVideos(source: AnimeSource, hoster: Hoster): List<Video> {
        if (source !is AnimeHttpSource) error("source not supported")
        val videos = when {
            hoster.videoList != null -> hoster.videoList!!.parseVideoUrls(source)
            else -> source.getVideoList(hoster).parseVideoUrls(source)
        }
        return source.run { videos.sortVideos() }
    }

    private suspend fun List<Video>.parseVideoUrls(source: AnimeHttpSource): List<Video> =
        map { video ->
            if (video.videoUrl != "null") return@map video
            video.copy(videoUrl = source.getVideoUrl(video))
        }
}
