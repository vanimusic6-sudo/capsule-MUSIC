/*
 * Velune Project Original (2026)
 * Kòi Natsuko (github.com/koiverse)
 * Licensed Under GPL-3.0 | see git history for contributors
 */



package com.nikhil.yt.innertube.models

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@Serializable
data class SectionListRenderer(
    val header: Header?,
    val contents: List<Content>?,
    val continuations: List<Continuation>?,
) {
    @Serializable
    data class Header(
        val chipCloudRenderer: ChipCloudRenderer?,
    ) {
        @Serializable
        data class ChipCloudRenderer(
            val chips: List<Chip>,
        ) {
            @Serializable
            data class Chip(
                val chipCloudChipRenderer: ChipCloudChipRenderer,
            ) {
                @Serializable
                data class ChipCloudChipRenderer(
                    val isSelected: Boolean,
                    val navigationEndpoint: NavigationEndpoint,
                    val onDeselectedCommand: NavigationEndpoint? = null,
                    // The close button doesn't have the following two fields
                    val text: Runs?,
                    val uniqueId: String?,
                )
            }
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    @Serializable
    data class Content(
        @JsonNames("musicImmersiveCarouselShelfRenderer")
        val musicCarouselShelfRenderer: MusicCarouselShelfRenderer?,
        val musicShelfRenderer: MusicShelfRenderer?,
        val musicCardShelfRenderer: MusicCardShelfRenderer?,
        val musicPlaylistShelfRenderer: MusicPlaylistShelfRenderer?,
        val musicDescriptionShelfRenderer: MusicDescriptionShelfRenderer?,
        val musicResponsiveHeaderRenderer: MusicResponsiveHeaderRenderer?,
        val musicEditablePlaylistDetailHeaderRenderer: MusicEditablePlaylistDetailHeaderRenderer?,
        val gridRenderer: GridRenderer?,
        val itemSectionRenderer: ItemSectionRenderer?,
        val showingResultsForRenderer: SearchCorrection? = null,
        val didYouMeanRenderer: SearchCorrection? = null,
    )

    @Serializable
    data class SearchCorrection(
        val correctedQuery: Runs? = null,
        val correctedQueryEndpoint: NavigationEndpoint? = null,
    ) {
        val query: String?
            get() = correctedQueryEndpoint?.searchEndpoint?.query
                ?: correctedQuery?.runs?.firstNotNullOfOrNull { it.navigationEndpoint?.searchEndpoint?.query }
                ?: correctedQuery?.runs?.joinToString("") { it.text }
    }

    @Serializable
    data class ItemSectionRenderer(
        val contents: List<ItemSectionContent>?,
    ) {
        @Serializable
        data class ItemSectionContent(
            val gridRenderer: GridRenderer?,
            val musicShelfRenderer: MusicShelfRenderer?,
            val showingResultsForRenderer: SearchCorrection? = null,
            val didYouMeanRenderer: SearchCorrection? = null,
        )
    }
}
