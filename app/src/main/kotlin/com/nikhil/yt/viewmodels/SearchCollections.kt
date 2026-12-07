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

internal data class PodcastSearchIntent(val subject: String)
internal fun podcastSearchIntent(query: String): PodcastSearchIntent? {
    val normalizedWords = words(query)
    if (normalizedWords.none { it in podcastTerms }) return null
    return PodcastSearchIntent(normalizedWords.filterNot { it in podcastTerms }.joinToString(" "))
}

private fun isPodcastEpisode(song: SongItem): Boolean =
    song.endpoint?.watchEndpointMusicSupportedConfigs?.watchEndpointMusicConfig?.musicVideoType == "MUSIC_VIDEO_TYPE_PODCAST_EPISODE"

internal fun correctedPodcastQuery(query: String): String =
    tokens.replace(query) { match ->
        if (normalized(match.value) in setOf("подкачты", "подкастс", "подкастыы")) "подкасты" else match.value
    }

private fun matchesSubject(song: SongItem, subject: String): Boolean {
    val searchable = words(song.title + " " + song.artists.joinToString(" ") { it.name }).toSet()
    return words(subject).all { it in searchable }
}

// Only a provider playlist with a matching title is a real catalog collection.
internal fun findSearchPlaylist(query: String, candidates: List<YTItem>): PlaylistItem? {
    val required = words(query).toSet()
    if (required.isEmpty()) return null
    return candidates.filterIsInstance<PlaylistItem>()
        .filter { it.id.isNotBlank() && required.all { word -> word in words(it.title) } }
        .distinctBy { it.id }
        .minByOrNull { words(it.title).size - required.size }
}

internal fun buildSearchCollection(page: SearchSummaryPage, podcast: PodcastSearchIntent?, episodes: List<YTItem>, videos: List<YTItem> = emptyList()): List<YTItem> {
    if (podcast == null) return emptyList()
    val verified = episodes.filterIsInstance<SongItem>().filter {
        it.endpoint?.watchEndpointMusicSupportedConfigs?.watchEndpointMusicConfig?.musicVideoType != "MUSIC_VIDEO_TYPE_ATV"
    } + page.summaries.flatMap { section ->
        section.items.filterIsInstance<SongItem>().filter { item ->
            isPodcastEpisode(item) || searchSectionKind(section) == SearchSectionKind.EPISODES
        }
    }
    val interviews = videos.filterIsInstance<SongItem>().filter { item ->
        isPodcastEpisode(item) || (item.isOriginalVideo && (item.duration ?: 0) >= 480 &&
            words(item.title).any { it in podcastTerms })
    }
    return (verified + interviews).filter { !it.unavailable && matchesSubject(it, podcast.subject) }
        .distinctBy { it.id }
}
