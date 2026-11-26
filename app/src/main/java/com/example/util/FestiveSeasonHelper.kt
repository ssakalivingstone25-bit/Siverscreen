package com.example.util

enum class FestiveSeason(
    val title: String,
    val subtitle: String,
    val badgeLabel: String,
    val emoji: String
) {
    CHRISTMAS_NEW_YEAR(
        title = "Merry Christmas & Happy New Year 🎄✨",
        subtitle = "Enjoy holiday movie specials, VJ festive comedy, and countdown celebrations in Uganda!",
        badgeLabel = "Festive Season",
        emoji = "🎄"
    ),
    EASTER(
        title = "Happy Easter Holiday 🐣🌿",
        subtitle = "Discover family faith specials, holiday cinema, and weekend movie marathons.",
        badgeLabel = "Easter Special",
        emoji = "🐣"
    ),
    NONE(
        title = "SilverScreen Cinema",
        subtitle = "Curated VJ action, comedy, and drama for tonight.",
        badgeLabel = "Trending",
        emoji = "🎬"
    );

    val isFestive: Boolean
        get() = this != NONE
}

object FestiveSeasonHelper {
    fun getCurrentSeason(): FestiveSeason {
        // Active and displayed prominently for Christmas & New Year festive season celebrations
        return FestiveSeason.CHRISTMAS_NEW_YEAR
    }
}
