package dev.waypoint.core.ui.map

import dev.waypoint.core.common.geo.LatLon
import dev.waypoint.core.model.Airport

object MapLabels {
    /** "Manila (Pasay)" → "Manila", "Cebu City/Lapu-Lapu City" → "Cebu City". */
    fun cityName(a: Airport): String = dev.waypoint.core.model.AirportPoint.cleanCity(a.city ?: a.name) ?: a.code

    fun endpoint(a: Airport) = MapLabel("${a.code} ${cityName(a)}", LatLon(a.latitude, a.longitude), priority = 100, emphasis = true)

    fun city(a: Airport) = MapLabel(cityName(a), LatLon(a.latitude, a.longitude), priority = 1)

    /** Endpoints first; cities that duplicate an endpoint's city are dropped. */
    fun build(endpoints: List<Airport>, cities: List<Airport>): List<MapLabel> {
        val taken = endpoints.map { cityName(it) }.toSet()
        return endpoints.map(::endpoint) + cities.filter { cityName(it) !in taken }.map(::city)
    }
}
