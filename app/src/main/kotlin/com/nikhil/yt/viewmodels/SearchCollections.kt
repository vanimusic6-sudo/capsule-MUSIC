/* Capsule MUSIC — original query collections, GPL-3.0. */
package com.nikhil.yt.viewmodels

import com.nikhil.yt.innertube.models.*
import com.nikhil.yt.innertube.pages.SearchSummary
import com.nikhil.yt.innertube.pages.SearchSummaryPage
import java.util.Locale

internal enum class SearchSectionKind { TOP, SONGS, VIDEOS, ALBUMS, ARTISTS, PLAYLISTS, COMMUNITY, FEATURED, PODCASTS, EPISODES, OTHER }
private fun normalized(value: String) = value.trim().lowercase(Locale.ROOT)
private val sectionAliases = mapOf(
    SearchSectionKind.SONGS to setOf("Songs", "Песни", "الأغاني", "Titel", "Canciones", "Lood", "Titres", "गाने", "Lagu", "Brani", "שירים", "曲", "노래", "പാട്ടുകൾ", "Nummers", "Músicas", "Şarkılar", "Bài hát", "歌曲", "Tracks", "Треки"),
    SearchSectionKind.VIDEOS to setOf("Videos", "Видео", "الفيديوهات", "Vídeos", "Videod", "Vidéos", "वीडियो", "Video", "סרטונים", "動画", "동영상", "വീഡിയോകൾ", "Video’s", "Videolar", "视频", "Music videos", "Клипы"),
    SearchSectionKind.ALBUMS to setOf("Albums", "Альбомы", "الألبومات", "Alben", "Álbumes", "Albumid", "एल्बम", "Album", "אלבומים", "アルバム", "앨범", "ആൽബങ്ങൾ", "Álbuns", "Albümler", "专辑"),
    SearchSectionKind.ARTISTS to setOf("Artists", "Исполнители", "الفنانون", "Künstler", "Artistas", "Esitajad", "Artistes", "कलाकार", "Artis", "Artisti", "אמנים", "アーティスト", "아티스트", "കലാകാരന്മാർ", "Artiesten", "Sanatçılar", "Nghệ sĩ", "艺人"),
    SearchSectionKind.PLAYLISTS to setOf("Playlists", "Плейлисты", "قوائم التشغيل", "Listas de reproducción", "Esitusloendid", "प्लेलिस्ट", "Playlist", "פלייליסטים", "プレイリスト", "재생목록", "പ്ലേലിസ്റ്റുകൾ", "Senarai main", "Afspeellijsten", "Oynatma listeleri", "Danh sách phát", "播放列表"),
    SearchSectionKind.COMMUNITY to setOf("Community playlists", "Плейлисты сообщества", "قوائم تشغيل المجتمع", "Community-Playlists", "Listas de la comunidad", "Kogukonna esitusloendid", "Playlists de la communauté", "समुदाय की प्लेलिस्ट", "Playlist komunitas", "Playlist della community", "פלייליסטים של הקהילה", "コミュニティのプレイリスト", "커뮤니티 재생목록", "കമ്മ്യൂണിറ്റി പ്ലേലിസ്റ്റുകൾ", "Senarai main komuniti", "Community-afspeellijsten", "Playlists da comunidade", "Topluluk oynatma listeleri", "Danh sách phát cộng đồng", "社区播放列表"),
    SearchSectionKind.FEATURED to setOf("Featured playlists", "Рекомендуемые плейлисты", "قوائم التشغيل المميزة", "Empfohlene Playlists", "Listas destacadas", "Soovitatud esitusloendid", "Playlists à la une", "चुनिंदा प्लेलिस्ट", "Playlist pilihan", "Playlist in evidenza", "פלייליסטים מומלצים", "おすすめプレイリスト", "추천 재생목록", "തിരഞ്ഞെടുത്ത പ്ലേലിസ്റ്റുകൾ", "Senarai main pilihan", "Uitgelichte afspeellijsten", "Playlists em destaque", "Öne çıkan oynatma listeleri", "Danh sách phát nổi bật", "精选播放列表"),
    SearchSectionKind.TOP to setOf("Top results", "Топ результатов", "أفضل النتائج", "Top-Ergebnisse", "Mejores resultados", "Parimad tulemused", "Meilleurs résultats", "शीर्ष परिणाम", "Hasil teratas", "Risultati migliori", "תוצאות מובילות", "上位の結果", "인기 검색결과", "മികച്ച ഫലങ്ങൾ", "Topresultaten", "Principais resultados", "En iyi sonuçlar", "Kết quả hàng đầu", "热门结果", "Top result", "Лучший результат", "Лучшие результаты"),
    SearchSectionKind.PODCASTS to setOf("Podcasts", "Подкасты", "البودكاست", "Pódcasts", "Taskuhäälingud", "पॉडकास्ट", "Podcast", "פודקאסטים", "ポッドキャスト", "팟캐스트", "പോഡ്‌കാസ്റ്റുകൾ", "Podcast'ler", "播客"),
    SearchSectionKind.EPISODES to setOf("Episodes", "Эпизоды", "الحلقات", "Folgen", "Episodios", "Episoodid", "Épisodes", "एपिसोड", "Episode", "Episodi", "פרקים", "エピソード", "에피소드", "എപ്പിസോഡുകൾ", "Episod", "Afleveringen", "Episódios", "Bölümler", "Tập", "单集", "Podcast episodes", "Выпуски"),
).mapValues { (_, values) -> values.map(::normalized).toSet() }

internal fun searchSectionKind(section: SearchSummary): SearchSectionKind {
    if (section.isTopResult) return SearchSectionKind.TOP
    val title = normalized(section.title)
    sectionAliases.entries.firstOrNull { title in it.value }?.let { return it.key }
    val kinds = section.items.map {
        when (it) {
            is SongItem -> if (isPodcastEpisode(it)) SearchSectionKind.EPISODES else if (it.isOriginalVideo) SearchSectionKind.VIDEOS else SearchSectionKind.SONGS
            is ArtistItem -> SearchSectionKind.ARTISTS
            is AlbumItem -> SearchSectionKind.ALBUMS
            is PlaylistItem -> SearchSectionKind.PLAYLISTS
        }
    }.distinct()
    return kinds.singleOrNull() ?: SearchSectionKind.OTHER
}

private val podcastTerms = setOf("podcast","podcasts","episode","episodes","interview","interviews",
    "подкаст","подкасты","подкачты","подкастс","подкастыы","подкастов","подкаста","интервью","эпизоды","выпуски",
    "pódcast","pódcasts","podkasty","podkasts","podkast","podcasty","intervista",
    "ポッドキャスト","팟캐스트","播客","البودكاست","पॉडकास्ट","פודקאסטים","taskuhäälingud","podcast'ler")
private val tokens = Regex("[\\p{L}\\p{N}]+")
private fun words(value: String) = tokens.findAll(normalized(value)).map { it.value }.toList()

private fun isPodcastSearchTerm(word: String): Boolean =
    word in podcastTerms || (word.length in 7..10 && listOf("подкаст", "подкасты", "podcast", "podcasts").any { oneSearchEdit(word, it) })

internal data class PodcastSearchIntent(val subject: String)
internal fun podcastSearchIntent(query: String): PodcastSearchIntent? {
    val normalizedWords = words(query)
    if (normalizedWords.none(::isPodcastSearchTerm)) return null
    return PodcastSearchIntent(normalizedWords.filterNot(::isPodcastSearchTerm).joinToString(" "))
}

private fun isPodcastEpisode(song: SongItem): Boolean =
    song.endpoint?.watchEndpointMusicSupportedConfigs?.watchEndpointMusicConfig?.musicVideoType == "MUSIC_VIDEO_TYPE_PODCAST_EPISODE"

internal fun correctedPodcastQuery(query: String): String =
    tokens.replace(query) { match ->
        if (normalized(match.value) in setOf("подкачты", "подкастс", "подкастыы") ||
            (normalized(match.value) !in podcastTerms && isPodcastSearchTerm(normalized(match.value)))) {
            if (match.value.any { it in 'а'..'я' || it in 'А'..'Я' }) "подкасты" else "podcasts"
        } else match.value
    }

private fun matchesSubject(song: SongItem, subject: String): Boolean =
    searchSubjectMatches(subject, song.title + " " + song.artists.joinToString(" ") { it.name })

// Provider-ranked playlists are already relevance-filtered by the search service.
internal fun findSearchPlaylists(query: String, candidates: List<YTItem>): List<PlaylistItem> {
    val required = searchWords(query)
    if (required.isEmpty()) return emptyList()
    return candidates.filterIsInstance<PlaylistItem>()
        .filter { it.id.isNotBlank() }
        .distinctBy { it.id }
}

internal fun findSearchPlaylist(query: String, candidates: List<YTItem>): PlaylistItem? =
    findSearchPlaylists(query, candidates).firstOrNull()

private val spokenTitle = Regex("(?iu)(?<![\\p{L}\\p{N}])(подкаст[а-яё]*|интервью|бесед[а-яё]*|разговор[а-яё]*|в гостях|гость|podcasts?|interviews?|in conversation)(?![\\p{L}\\p{N}])")
private val musicTitle = Regex("(?iu)(official music video|official audio|lyric video|караоке|клип|remix|ремикс)")

internal fun relevantPodcast(song: SongItem, subject: String, episodeShelf: Boolean): Boolean {
    if (song.unavailable || !matchesSubject(song, subject)) return false
    val type = song.endpoint?.watchEndpointMusicSupportedConfigs?.watchEndpointMusicConfig?.musicVideoType
    if (type == "MUSIC_VIDEO_TYPE_ATV" || type == "MUSIC_VIDEO_TYPE_OMV") return false
    if (musicTitle.containsMatchIn(song.title)) return false
    // Even a typed episode must name the requested guest in its title, rather
    // than merely being uploaded by their channel.
    if (isPodcastEpisode(song)) return searchSubjectMatches(subject, song.title)
    val titleMatch = searchSubjectMatches(subject, song.title)
    val spoken = spokenTitle.containsMatchIn(song.title)
    return titleMatch && spoken && (song.duration ?: 0) >= 180
}

internal fun buildSearchCollection(page: SearchSummaryPage, podcast: PodcastSearchIntent?, episodes: List<YTItem>, videos: List<YTItem> = emptyList()): List<YTItem> {
    if (podcast == null) return emptyList()
    val verified = episodes.filterIsInstance<SongItem>().filter { relevantPodcast(it, podcast.subject, true) }
    val fromSummary = page.summaries.flatMap { section ->
        val episodeShelf = searchSectionKind(section) == SearchSectionKind.EPISODES
        section.items.filterIsInstance<SongItem>().filter {
            (episodeShelf || isPodcastEpisode(it) || it.isOriginalVideo) && relevantPodcast(it, podcast.subject, episodeShelf)
        }
    }
    return (verified + fromSummary + videos.filterIsInstance<SongItem>().filter {
        relevantPodcast(it, podcast.subject, false)
    }).distinctBy { it.id }
}

internal fun searchMixSeeds(items: List<YTItem>): List<SongItem> =
    items.filterIsInstance<SongItem>()
        .filter { !it.unavailable && !isPodcastEpisode(it) && !it.isOriginalVideo && it.id.isNotBlank() }
        .distinctBy { it.id }.take(16)

internal fun chooseSearchMixSeed(seeds: List<SongItem>, previousId: String?): SongItem? =
    seeds.filterNot { it.id == previousId }.randomOrNull() ?: seeds.firstOrNull()

internal fun appendSearchMix(existing: List<SongItem>, incoming: List<SongItem>, hideExplicit: Boolean): List<SongItem> =
    (existing + incoming).filter { !it.unavailable && !isPodcastEpisode(it) && !it.isOriginalVideo && (!hideExplicit || !it.explicit) }
        .distinctBy { it.id }

/** A song/artist/album search must never be promoted into a genre radio. */
private fun collectionKey(value: String): String {
    val key = searchWords(searchLatin(value)).joinToString("")
    return when (key) {
        "dipkhaus", "diphaus", "dipkhauss", "deepkhaus", "deephause" -> "deephouse"
        else -> key
    }
}

// Deep House is a style even when the provider's mood catalogue omits it.
internal fun isKnownSearchStyle(query: String): Boolean = collectionKey(query) == "deephouse"
internal fun isNamedMusicQuery(query: String, items: List<YTItem>): Boolean {
    val key = collectionKey(query)
    if (key.isBlank()) return true
    return items.any { item ->
        when (item) {
            is ArtistItem, is AlbumItem -> collectionKey(item.title) == key
            is SongItem -> collectionKey(item.title) == key ||
                item.artists.any { collectionKey(it.name) == key }
            else -> false
        }
    }
}

internal fun stylePlaylistMatches(query: String, title: String): Boolean {
    val required = searchWords(searchLatin(query))
    val actual = searchWords(searchLatin(title))
    if (required.isEmpty() || actual.isEmpty()) return false
    val key = collectionKey(query)
    return actual.indices.any { start ->
        (1..minOf(6, actual.size - start)).any { count ->
            collectionKey(actual.subList(start, start + count).joinToString(" ")) == key
        }
    }
}

internal fun isStyleCollectionQuery(
    query: String,
    items: List<YTItem>,
    genreTitles: List<String>,
    playlists: List<PlaylistItem>,
): Boolean {
    if (podcastSearchIntent(query) != null) return false
    // An explicitly known genre may also be the title of a song or album.
    if (isKnownSearchStyle(query)) return true
    if (isNamedMusicQuery(query, items)) return false
    val key = collectionKey(query)
    if (key.isBlank()) return false
    if (genreTitles.any { collectionKey(it) == key }) return true
    // A narrow subgenre may not have its own browse tile. Require corroboration
    // by independent provider playlists and multiple distinct credited artists.
    val related = playlists.filter { stylePlaylistMatches(query, it.title) }.distinctBy { it.id }
    val artists = searchMixSeeds(items).flatMap { it.artists }.map { collectionKey(it.name) }
        .filter { it.isNotBlank() }.distinct()
    return related.size >= 2 && artists.size >= 3 &&
        searchWords(query).size <= 4
}
