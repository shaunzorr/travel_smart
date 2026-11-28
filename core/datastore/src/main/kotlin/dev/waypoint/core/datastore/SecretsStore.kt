package dev.waypoint.core.datastore

import javax.inject.Qualifier

/** The DataStore holding encrypted secrets; excluded from Android backup. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SecretsStore
