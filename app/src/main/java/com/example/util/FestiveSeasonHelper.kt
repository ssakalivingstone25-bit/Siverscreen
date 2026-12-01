package com.example.util

import java.util.Calendar

enum class FestiveSeason(
    val title: String,
    val subtitle: String,
    val badgeLabel: String
) {
    CHRISTMAS_NEW_YEAR(
        title = "December Holiday Lineup",
        subtitle = "Unwind with festive VJ movies, holiday comedies, and year-end live football.",
        badgeLabel = "December Festive"
    ),
    EASTER(
        title = "Easter Holiday Specials",
        subtitle = "Discover family cinema picks and weekend match action.",
        badgeLabel = "Easter Special"
    ),
    NONE(
        title = "SilverScreen Cinema",
        subtitle = "Curated VJ action, comedy, and drama for tonight.",
        badgeLabel = "Trending"
    );

    val isFestive: Boolean
        get() = this != NONE
}

object FestiveSeasonHelper {
    fun getCurrentSeason(calendar: Calendar = Calendar.getInstance()): FestiveSeason {
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        return when {
            month == Calendar.DECEMBER || (month == Calendar.JANUARY && day <= 7) ->
                FestiveSeason.CHRISTMAS_NEW_YEAR
            month == Calendar.APRIL && day <= 10 ->
                FestiveSeason.EASTER
            else -> FestiveSeason.NONE
        }
    }
}
