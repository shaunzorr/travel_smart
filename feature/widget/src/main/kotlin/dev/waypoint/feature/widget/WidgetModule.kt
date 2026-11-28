package dev.waypoint.feature.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.waypoint.core.data.tracking.FlightSurfaces

@Module
@InstallIn(SingletonComponent::class)
internal object WidgetModule {
    @Provides
    fun surfaces(@ApplicationContext context: Context): FlightSurfaces = FlightSurfaces {
        NextFlightWidget().updateAll(context)
    }
}
