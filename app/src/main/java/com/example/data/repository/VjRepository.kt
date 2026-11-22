package com.example.data.repository

import com.example.R
import com.example.model.MovieSummary
import com.example.model.VjMoviePick
import com.example.model.VjProfile

data class VjWithMovies(
    val profile: VjProfile,
    val movies: List<MovieSummary>
)

class VjRepository(
    private val movieRepository: MovieRepository
) {
    private val curatedVjs: List<VjProfile> = listOf(
        VjProfile(
            id = "vj_junior",
            name = "VJ Junior",
            handle = "@vjjunior_cinema",
            specialty = "Action, Heists & Blockbusters",
            tagline = "High-voltage storytelling with iconic commentary.",
            bio = "Known for razor-sharp pacing, adrenaline-soaked action breakdowns, and unforgettable punchlines that turn every living room into a packed cinema hall.",
            narrationStyle = "High-Energy Narration",
            specialtyGenreIds = listOf(28, 12, 53),
            avatarRes = R.drawable.img_vj_junior,
            picks = listOf(
                VjMoviePick(
                    movieId = 155,
                    vjId = "vj_junior",
                    vjName = "VJ Junior",
                    commentaryNote = "Every street chase and interrogation scene hits like thunder—pure big-screen tension from start to finish.",
                    highlightTag = "Top Action Cut"
                ),
                VjMoviePick(
                    movieId = 27205,
                    vjId = "vj_junior",
                    vjName = "VJ Junior",
                    commentaryNote = "A dream-within-a-dream heist that rewards watching closely. Pay attention to the spinning top!",
                    highlightTag = "Heist Masterpiece"
                ),
                VjMoviePick(
                    movieId = 76341,
                    vjId = "vj_junior",
                    vjName = "VJ Junior",
                    commentaryNote = "Zero wasted frames—practical stunts, roaring engines, and relentless momentum.",
                    highlightTag = "Adrenaline Rush"
                ),
                VjMoviePick(
                    movieId = 245891,
                    vjId = "vj_junior",
                    vjName = "VJ Junior",
                    commentaryNote = "Clean choreography and legendary world-building. One of the sharpest action openers ever filmed.",
                    highlightTag = "Fan Favorite"
                ),
                VjMoviePick(
                    movieId = 603,
                    vjId = "vj_junior",
                    vjName = "VJ Junior",
                    commentaryNote = "The bullet-time hallway sequence changed cinema forever. Essential weekend rewatch.",
                    highlightTag = "Cult Classic"
                )
            )
        ),
        VjProfile(
            id = "vj_maya",
            name = "VJ Maya",
            handle = "@vjmaya_reels",
            specialty = "Prestige Drama & World Cinema",
            tagline = "Deep character arcs, hidden symbolism & award winners.",
            bio = "Film essayist and festival curator spotlighting emotionally resonant dramas, animated gems, and international masterpieces you will think about for weeks.",
            narrationStyle = "Story & Subtext Deep-Dive",
            specialtyGenreIds = listOf(18, 16, 10749),
            avatarRes = R.drawable.img_vj_maya,
            picks = listOf(
                VjMoviePick(
                    movieId = 496243,
                    vjId = "vj_maya",
                    vjName = "VJ Maya",
                    commentaryNote = "Every staircase and framing choice tells a story about class and ambition. Watch the tone shift at the halfway mark.",
                    highlightTag = "Oscar Winner"
                ),
                VjMoviePick(
                    movieId = 129,
                    vjId = "vj_maya",
                    vjName = "VJ Maya",
                    commentaryNote = "Hand-painted wonder with a score that feels like memory itself. A masterpiece for all ages.",
                    highlightTag = "Animation Gem"
                ),
                VjMoviePick(
                    movieId = 545611,
                    vjId = "vj_maya",
                    vjName = "VJ Maya",
                    commentaryNote = "Multiverse chaos anchored by an unforgettable mother-daughter heart.",
                    highlightTag = "Emotional Peak"
                ),
                VjMoviePick(
                    movieId = 278,
                    vjId = "vj_maya",
                    vjName = "VJ Maya",
                    commentaryNote = "Patience, hope, and brotherhood told with timeless warmth and precision.",
                    highlightTag = "All-Time Great"
                ),
                VjMoviePick(
                    movieId = 372058,
                    vjId = "vj_maya",
                    vjName = "VJ Maya",
                    commentaryNote = "Radiant skies, comet trails, and aching nostalgia wrapped into one breathtaking romance.",
                    highlightTag = "Heartfelt Pick"
                )
            )
        ),
        VjProfile(
            id = "vj_nova",
            name = "VJ Nova",
            handle = "@vjnova_scifi",
            specialty = "Sci-Fi, Mystery & Neo-Noir",
            tagline = "Decoding timelines, cyberpunk worlds & plot twists.",
            bio = "Your late-night guide to cerebral sci-fi epics, detective whodunits, and atmospheric thrillers packed with lore and Easter eggs.",
            narrationStyle = "Lore & Twist Breakdown",
            specialtyGenreIds = listOf(878, 9648, 53),
            avatarRes = R.drawable.img_vj_nova,
            picks = listOf(
                VjMoviePick(
                    movieId = 157336,
                    vjId = "vj_nova",
                    vjName = "VJ Nova",
                    commentaryNote = "Relativity, docking sequences, and Hans Zimmer's organ—watch with the lights off and volume up.",
                    highlightTag = "Cosmic Epic"
                ),
                VjMoviePick(
                    movieId = 693134,
                    vjId = "vj_nova",
                    vjName = "VJ Nova",
                    commentaryNote = "Monumental desert cinematography and sound design that shakes the room.",
                    highlightTag = "Sci-Fi Benchmark"
                ),
                VjMoviePick(
                    movieId = 335984,
                    vjId = "vj_nova",
                    vjName = "VJ Nova",
                    commentaryNote = "Roger Deakins' amber-and-slate lighting turns every frame into fine art.",
                    highlightTag = "Neo-Noir Visuals"
                ),
                VjMoviePick(
                    movieId = 329865,
                    vjId = "vj_nova",
                    vjName = "VJ Nova",
                    commentaryNote = "Linguistics meets first contact—one of the smartest sci-fi twists of the decade.",
                    highlightTag = "Mind-Bender"
                ),
                VjMoviePick(
                    movieId = 546554,
                    vjId = "vj_nova",
                    vjName = "VJ Nova",
                    commentaryNote = "Sharp wit, cozy mansion intrigue, and clues hidden right in plain sight.",
                    highlightTag = "Mystery Night"
                )
            )
        )
    )

    fun getAllVjs(): List<VjProfile> = curatedVjs

    fun getAllPicksByMovieId(): Map<Int, VjMoviePick> =
        curatedVjs.flatMap { it.picks }.associateBy { it.movieId }

    fun getPickForMovie(movieId: Int): VjMoviePick? =
        getAllPicksByMovieId()[movieId]

    suspend fun loadVjShowcase(): List<VjWithMovies> {
        val allIds = curatedVjs.flatMap { vj -> vj.picks.map { it.movieId } }.distinct()
        val fetched = movieRepository.getMoviesByIds(allIds).associateBy { it.id }
        return curatedVjs.map { vj ->
            val movies = vj.picks.mapNotNull { fetched[it.movieId] }
            VjWithMovies(profile = vj, movies = movies)
        }
    }
}
