package com.example.bankingapp.features.corebanking

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.pow

enum class PaymentFrequency {
    MONTHLY,
    BI_WEEKLY
}

data class SavingRate(
    val rateId: String,
    val termMonths: Int,
    val interestRate: BigDecimal,
    val updatedByOfficerId: String,
    val updatedAt: Long = System.currentTimeMillis()
)

data class SavingDetail(
    val accountId: String,
    val rateId: String,
    val initialDeposit: BigDecimal,
    val startDate: Long,
    val maturityDate: Long,
    val monthlyProfit: BigDecimal,
    val autoRenew: Boolean = true
) {
    /**
     * Computes estimated monthly profit = balance * (annualRatePercent / 100) / 12.
     */
    fun calculateEstimatedProfit(currentBalance: BigDecimal, annualRatePercent: BigDecimal): BigDecimal {
        if (currentBalance.compareTo(BigDecimal.ZERO) <= 0 || annualRatePercent.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO
        }
        return currentBalance
            .multiply(annualRatePercent)
            .divide(BigDecimal("1200"), 0, RoundingMode.HALF_UP)
    }
}

data class MortgageDetail(
    val accountId: String,
    val totalLoan: BigDecimal,
    val remainingDebt: BigDecimal,
    val interestRate: BigDecimal,
    val paymentFrequency: PaymentFrequency,
    val paymentAmount: BigDecimal,
    val nextDueDate: Long,
    val termMonths: Int = 120
) {
    fun isOverdue(now: Long = System.currentTimeMillis()): Boolean = now > nextDueDate

    fun monthlyPayment(): BigDecimal {
        if (totalLoan.compareTo(BigDecimal.ZERO) <= 0 || termMonths <= 0) return BigDecimal.ZERO
        val monthlyRate = interestRate.toDouble() / 100.0 / 12.0
        if (monthlyRate <= 0.0) {
            return totalLoan.divide(BigDecimal.valueOf(termMonths.toLong()), 0, RoundingMode.HALF_UP)
        }
        val factor = (1.0 + monthlyRate).pow(termMonths.toDouble())
        val monthlyDouble = totalLoan.toDouble() * (monthlyRate * factor) / (factor - 1.0)
        return BigDecimal.valueOf(monthlyDouble).setScale(0, RoundingMode.HALF_UP)
    }

    fun biWeeklyPayment(): BigDecimal {
        return monthlyPayment().divide(BigDecimal("2"), 0, RoundingMode.HALF_UP)
    }
}
