package dev.waypoint.feature.flights.detail

/** Places the flight screen links out to; the app decides where they go. */
class FlightDetailLinks(val openTrip: (Long) -> Unit)
