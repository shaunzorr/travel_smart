package dev.waypoint.core.data.repository

import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.database.mapper.toEntity
import dev.waypoint.core.database.mapper.toModel
import dev.waypoint.core.database.user.dao.ApiCallLogDao
import dev.waypoint.core.datastore.SettingsStore
import dev.waypoint.core.domain.budget.BudgetStatus
import dev.waypoint.core.model.ApiCallLog
import dev.waypoint.data.providers.ApiUsageRecorder
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** API cost log + budget. Months follow the device's calendar (where the user is). */
@Singleton
class UsageRepository @Inject constructor(
    private val dao: ApiCallLogDao,
    private val settings: SettingsStore,
    private val clock: AppClock,
) : ApiUsageRecorder {

    override suspend fun record(log: ApiCallLog) = dao.insert(log.toEntity())

    private fun monthStart(): Instant =
        clock.now().atZone(clock.zone()).toLocalDate().withDayOfMonth(1).atStartOfDay(clock.zone()).toInstant()

    suspend fun budgetStatus(): BudgetStatus =
        BudgetStatus(dao.costSince(monthStart().toEpochMilli()), settings.current().monthlyBudgetUsd)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeBudget(): Flow<BudgetStatus> =
        combine(dao.observeCostSince(monthStart().toEpochMilli()), settings.settings.map { it.monthlyBudgetUsd }) { spent, budget ->
            BudgetStatus(spent, budget)
        }

    fun observeCallsThisMonth(): Flow<Int> = dao.observeCountSince(monthStart().toEpochMilli())

    fun observeRecent(limit: Int = 50): Flow<List<ApiCallLog>> = dao.observeRecent(limit).map { l -> l.map { it.toModel() } }
}
