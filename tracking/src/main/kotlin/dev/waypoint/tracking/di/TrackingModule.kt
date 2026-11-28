package dev.waypoint.tracking.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.waypoint.core.data.tracking.TrackingController
import dev.waypoint.tracking.DefaultTrackingController

@Module
@InstallIn(SingletonComponent::class)
internal abstract class TrackingModule {
    @Binds abstract fun controller(impl: DefaultTrackingController): TrackingController
}
