package com.xinghou.core.domain.destinations

/** 添加页仅展示少量推荐目的地，覆盖 12 个主天体，不铺开全部点位。 */
object FeaturedDestinations {
    val Ids: List<String> = listOf(
        "mars_029",
        "mars_027",
        "earth_everest",
        "earth_mariana",
        "moon_017",
        "moon_026",
        "mercury_001",
        "venus_009",
        "jupiter_044",
        "saturn_049",
        "uranus_052",
        "neptune_056",
        "pluto_039",
        "sun_photosphere_equator",
        "exo_trappist_1e",
        "exo_hd_189733b",
    )

    fun order(bodies: List<com.xinghou.core.model.CelestialBody>): List<com.xinghou.core.model.CelestialBody> {
        val byId = bodies.associateBy { it.id }
        return Ids.mapNotNull { byId[it] }
    }
}
