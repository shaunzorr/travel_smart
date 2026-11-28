package dev.waypoint.core.domain.budget

enum class BudgetLevel { NORMAL, CONSERVE, EXHAUSTED }

data class BudgetStatus(val spentUsd: Double, val budgetUsd: Double) {
    val fraction: Double get() = if (budgetUsd <= 0.0) 1.0 else spentUsd / budgetUsd
    val level: BudgetLevel get() = BudgetPolicy.levelFor(spentUsd, budgetUsd)
    val remainingUsd: Double get() = (budgetUsd - spentUsd).coerceAtLeast(0.0)
}

object BudgetPolicy {
    const val CONSERVE_AT = 0.80
    const val EXHAUSTED_AT = 1.00

    /** A zero or negative budget means "never spend", i.e. exhausted. */
    fun levelFor(spentUsd: Double, budgetUsd: Double): BudgetLevel {
        if (budgetUsd <= 0.0) return BudgetLevel.EXHAUSTED
        val f = spentUsd / budgetUsd
        return when {
            f >= EXHAUSTED_AT -> BudgetLevel.EXHAUSTED
            f >= CONSERVE_AT -> BudgetLevel.CONSERVE
            else -> BudgetLevel.NORMAL
        }
    }
}
