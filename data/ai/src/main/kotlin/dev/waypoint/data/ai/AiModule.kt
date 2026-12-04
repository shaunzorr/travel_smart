package dev.waypoint.data.ai

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class AiModule {
    @Binds abstract fun extractor(impl: ClaudeBookingExtractor): BookingExtractor
}
