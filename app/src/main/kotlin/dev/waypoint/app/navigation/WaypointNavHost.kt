package dev.waypoint.app.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import dev.waypoint.feature.addflight.AddFlightDestination
import dev.waypoint.feature.addflight.addFlightScreen
import dev.waypoint.feature.flights.navigation.FlightDetailDestination
import dev.waypoint.feature.flights.navigation.HomeDestination
import dev.waypoint.feature.flights.navigation.LogbookDestination
import dev.waypoint.feature.stats.RecapDestination
import dev.waypoint.feature.stats.StatsDestination
import dev.waypoint.feature.scan.ScanDestination
import dev.waypoint.feature.scan.scanScreen
import dev.waypoint.feature.stats.statsScreen
import dev.waypoint.feature.flights.navigation.flightsScreens
import dev.waypoint.feature.importer.ImportDestination
import dev.waypoint.feature.importer.importScreen
import dev.waypoint.feature.settings.NotificationsDestination
import dev.waypoint.feature.settings.SettingsDestination
import dev.waypoint.feature.settings.settingsScreen
import dev.waypoint.feature.flights.detail.FlightDetailLinks
import dev.waypoint.feature.trips.DocumentEditDestination
import dev.waypoint.feature.trips.PlanEditDestination
import dev.waypoint.feature.trips.StayEditDestination
import dev.waypoint.feature.trips.TripsNavigator
import dev.waypoint.feature.trips.TripDetailDestination
import dev.waypoint.feature.trips.TripsDestination
import dev.waypoint.feature.trips.tripsScreens
import kotlinx.coroutines.flow.MutableStateFlow

/** The only place features meet: each exposes its destinations, the app wires the edges. */
@Composable
fun WaypointNavHost(pendingLink: MutableStateFlow<DeepLink?>) {
    val nav = rememberNavController()
    val deepLink by pendingLink.collectAsState()
    LaunchedEffect(deepLink) {
        deepLink?.let {
            when (it) {
                is DeepLink.Flight -> nav.navigate(FlightDetailDestination(it.id)) { launchSingleTop = true }
                is DeepLink.Trip -> nav.navigate(TripDetailDestination(it.id)) { launchSingleTop = true }
                is DeepLink.Shared -> nav.navigate(ImportDestination(it.uris, it.text))
            }
            pendingLink.value = null
        }
    }
    NavHost(
        navController = nav,
        startDestination = HomeDestination,
        enterTransition = { slideInHorizontally { it / 4 } + fadeIn() },
        exitTransition = { fadeOut() },
        popEnterTransition = { fadeIn() },
        popExitTransition = { slideOutHorizontally { it / 4 } + fadeOut() },
    ) {
        flightsScreens(
            onAddFlight = { nav.navigate(AddFlightDestination()) },
            onAddPastFlight = { nav.navigate(AddFlightDestination(past = true)) },
            onOpenSettings = { nav.navigate(SettingsDestination) { launchSingleTop = true } },
            onOpenFlight = { nav.navigate(FlightDetailDestination(it)) },
            onOpenLogbook = { nav.navigate(LogbookDestination) { launchSingleTop = true } },
            onOpenStats = { nav.navigate(StatsDestination) { launchSingleTop = true } },
            onOpenTrips = { nav.navigate(TripsDestination) { launchSingleTop = true } },
            detailLinks = FlightDetailLinks(
                openTrip = { nav.navigate(TripDetailDestination(it)) },
                addDocument = { nav.navigate(DocumentEditDestination(flightId = it)) },
                editDocument = { nav.navigate(DocumentEditDestination(documentId = it)) },
            ),
            onBack = { nav.popBackStack() },
        )
        statsScreen(
            onBack = { nav.popBackStack() },
            onOpenFlight = { nav.navigate(FlightDetailDestination(it)) },
            onOpenLogbook = { nav.navigate(LogbookDestination) { launchSingleTop = true } },
            onOpenRecap = { nav.navigate(RecapDestination(it)) },
        )
        addFlightScreen(
            onDone = { id, notice ->
                nav.navigate(FlightDetailDestination(id, notice)) { popUpTo(HomeDestination) }
            },
            onBack = { nav.popBackStack() },
            onOpenSettings = { nav.navigate(SettingsDestination) },
            onScan = { nav.navigate(ScanDestination) },
        )
        scanScreen(
            onBack = { nav.popBackStack() },
            onLeg = { leg ->
                nav.navigate(
                    AddFlightDestination(
                        flightNumber = leg.flightDesignator,
                        date = leg.date.toString(),
                        seat = leg.seat,
                        bookingReference = leg.bookingReference,
                        cabin = leg.cabin.name,
                    ),
                ) { popUpTo(HomeDestination) }
            },
            onAdded = { id, notice -> nav.navigate(FlightDetailDestination(id, notice)) { popUpTo(HomeDestination) } },
        )
        tripsScreens(
            TripsNavigator(
                back = { nav.popBackStack() },
                openTrip = { nav.navigate(TripDetailDestination(it)) },
                openFlight = { nav.navigate(FlightDetailDestination(it)) },
                editStay = { trip, stay -> nav.navigate(StayEditDestination(trip, stay)) },
                editPlan = { trip, plan -> nav.navigate(PlanEditDestination(trip, plan)) },
                editDocument = { nav.navigate(it) },
                importBooking = { uris, text -> nav.navigate(ImportDestination(uris, text)) },
            ),
        )
        importScreen(
            onBack = { nav.popBackStack() },
            onDone = { tripId -> nav.navigate(TripDetailDestination(tripId)) { popUpTo(HomeDestination) } },
            onOpenSettings = { nav.navigate(SettingsDestination) { launchSingleTop = true } },
        )
        settingsScreen(
            onBack = { nav.popBackStack() },
            onOpenNotifications = { nav.navigate(NotificationsDestination) { launchSingleTop = true } },
        )
    }
}
