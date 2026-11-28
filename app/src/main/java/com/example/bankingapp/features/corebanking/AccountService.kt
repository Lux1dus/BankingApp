package com.example.bankingapp.features.corebanking

import com.example.bankingapp.common.model.AccountStatus
import com.example.bankingapp.common.model.AccountType
import com.example.bankingapp.common.model.BankAccount
import com.example.bankingapp.common.repository.AccountRepository
import com.example.bankingapp.common.utils.FormatAndSecurityUtils
import com.example.bankingapp.features.security.SecurityService
import com.example.bankingapp.features.transactions.MockAccountRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

/**
 * Member 1 Core Banking Account Service implementing [AccountRepository].
 * Manages Checking, Saving (with interest rates & monthly profit), and Mortgage accounts,
 * staying synchronized with [MockAccountRepository] and [SecurityService] audit logs.
 */
class AccountService(
    private val accountRepository: MockAccountRepository,
    private val securityService: SecurityService
) : AccountRepository {

    private val savingRates = LinkedHashMap<String, SavingRate>()
    private val savingDetails = LinkedHashMap<String, SavingDetail>()
    private val mortgageDetails = LinkedHashMap<String, MortgageDetail>()

    var onSavingRateSaved: ((SavingRate) -> Unit)? = null
    var onSavingDetailSaved: ((SavingDetail) -> Unit)? = null
    var onMortgageDetailSaved: ((MortgageDetail) -> Unit)? = null

    init {
        seedDefaultCoreBankingData()
    }

    @Synchronized
    fun clearAllOnly() {
        savingRates.clear()
        savingDetails.clear()
        mortgageDetails.clear()
    }

    @Synchronized
    fun seedSavingRate(rate: SavingRate) {
        savingRates[rate.rateId] = rate
    }

    @Synchronized
    fun seedSavingDetail(detail: SavingDetail) {
        savingDetails[detail.accountId] = detail
    }

    @Synchronized
    fun seedMortgageDetail(detail: MortgageDetail) {
        mortgageDetails[detail.accountId] = detail
    }

    @Synchronized
    fun getAllSavingDetails(): List<SavingDetail> = savingDetails.values.toList()

    @Synchronized
    fun getAllMortgageDetails(): List<MortgageDetail> = mortgageDetails.values.toList()

    @Synchronized
    fun resetCoreBankingData() {
        savingRates.clear()
        savingDetails.clear()
        mortgageDetails.clear()
        seedDefaultCoreBankingData()
    }

    @Synchronized
    private fun seedDefaultCoreBankingData() {
        val now = System.currentTimeMillis()
        val dayMs = 86_400_000L

        savingRates["RATE_3M"] = SavingRate("RATE_3M", 3, BigDecimal("4.2"), "user_officer_01", now)
        savingRates["RATE_6M"] = SavingRate("RATE_6M", 6, BigDecimal("5.3"), "user_officer_01", now)
        savingRates["RATE_12M"] = SavingRate("RATE_12M", 12, BigDecimal("6.5"), "user_officer_01", now)
        savingRates["RATE_24M"] = SavingRate("RATE_24M", 24, BigDecimal("7.0"), "user_officer_01", now)

        val savingAcc = accountRepository.getAccountById("acc_saving_01")
        if (savingAcc != null) {
            val rate12 = savingRates["RATE_12M"]!!
            val monthlyProfit = calculateMonthlyProfit(savingAcc.balance, rate12.interestRate)
            savingDetails[savingAcc.accountId] = SavingDetail(
                accountId = savingAcc.accountId,
                rateId = rate12.rateId,
                initialDeposit = savingAcc.balance,
                startDate = now - 30 * dayMs,
                maturityDate = now + 335 * dayMs,
                monthlyProfit = monthlyProfit,
                autoRenew = true
            )
        }

        // Seed Mortgage account for primary customer (user_cust_01)
        val mortgageAcc = BankAccount(
            accountId = "acc_mortgage_01",
            accountNumber = "1003000777888",
            userId = "user_cust_01",
            accountType = AccountType.MORTGAGE,
            balance = BigDecimal("850000000"),
            status = AccountStatus.ACTIVE,
            ownerName = "Nguyễn Văn An",
            createdAt = now - 180 * dayMs
        )
        accountRepository.seedAccount(mortgageAcc)

        val initialMortgage = MortgageDetail(
            accountId = mortgageAcc.accountId,
            totalLoan = BigDecimal("1200000000"),
            remainingDebt = BigDecimal("850000000"),
            interestRate = BigDecimal("8.5"),
            paymentFrequency = PaymentFrequency.MONTHLY,
            paymentAmount = BigDecimal.ZERO,
            nextDueDate = now + 15 * dayMs,
            termMonths = 120
        )
        mortgageDetails[mortgageAcc.accountId] = initialMortgage.copy(
            paymentAmount = initialMortgage.monthlyPayment()
        )
    }

    @Synchronized
    fun createAccount(
        userId: String,
        type: AccountType,
        initialBalance: BigDecimal = BigDecimal.ZERO,
        rateId: String = "RATE_12M",
        officerId: String? = null
    ): BankAccount {
        require(initialBalance.compareTo(BigDecimal.ZERO) >= 0) { "Số dư khởi tạo không được âm" }
        val user = AuthService.getUserById(userId)
            ?: throw IllegalArgumentException("Không tìm thấy khách hàng $userId")

        val now = System.currentTimeMillis()
        val dayMs = 86_400_000L
        val effectiveBalance = if (type == AccountType.MORTGAGE && initialBalance.compareTo(BigDecimal.ZERO) <= 0) {
            BigDecimal("500000000")
        } else {
            initialBalance
        }
        val prefix = when (type) {
            AccountType.CHECKING -> "1001"
            AccountType.SAVING -> "1002"
            AccountType.MORTGAGE -> "1003"
        }
        var accNum: String
        do {
            val suffix = ((UUID.randomUUID().leastSignificantBits and Long.MAX_VALUE) % 900_000_000L) + 100_000_000L
            accNum = "$prefix$suffix"
        } while (accountRepository.getAccountByNumber(accNum) != null)
        val accId = "acc_${type.name.lowercase()}_${UUID.randomUUID().toString().take(6)}"

        val account = BankAccount(
            accountId = accId,
            accountNumber = accNum,
            userId = userId,
            accountType = type,
            balance = effectiveBalance,
            status = AccountStatus.ACTIVE,
            ownerName = user.fullName,
            createdAt = now
        )
        accountRepository.seedAccount(account)

        when (type) {
            AccountType.SAVING -> {
                val rate = savingRates[rateId] ?: savingRates["RATE_12M"]!!
                val detail = SavingDetail(
                    accountId = accId,
                    rateId = rate.rateId,
                    initialDeposit = effectiveBalance,
                    startDate = now,
                    maturityDate = now + rate.termMonths * 30L * dayMs,
                    monthlyProfit = calculateMonthlyProfit(effectiveBalance, rate.interestRate),
                    autoRenew = true
                )
                savingDetails[accId] = detail
                onSavingDetailSaved?.invoke(detail)
            }
            AccountType.MORTGAGE -> {
                val draft = MortgageDetail(
                    accountId = accId,
                    totalLoan = effectiveBalance,
                    remainingDebt = effectiveBalance,
                    interestRate = BigDecimal("8.5"),
                    paymentFrequency = PaymentFrequency.MONTHLY,
                    paymentAmount = BigDecimal.ZERO,
                    nextDueDate = now + 30 * dayMs,
                    termMonths = 120
                )
                val finalMortgage = draft.copy(paymentAmount = draft.monthlyPayment())
                mortgageDetails[accId] = finalMortgage
                onMortgageDetailSaved?.invoke(finalMortgage)
            }
            AccountType.CHECKING -> Unit
        }

        securityService.logEvent(
            actorId = officerId ?: userId,
            action = "ACCOUNT_CREATED",
            entity = "accounts",
            entityId = accId,
            status = "ACTIVE",
            details = "Mở tài khoản ${type.name} ($accNum) cho ${user.fullName} — Số tiền: ${FormatAndSecurityUtils.formatVnd(effectiveBalance)}"
        )
        return account
    }

    @Synchronized
    fun openSavingAccount(accId: String, rateId: String, amt: BigDecimal): SavingDetail {
        val acc = accountRepository.getAccountById(accId)
            ?: throw IllegalArgumentException("Không tìm thấy tài khoản $accId")
        val rate = savingRates[rateId]
            ?: throw IllegalArgumentException("Không tìm thấy gói lãi suất $rateId")
        val now = System.currentTimeMillis()
        val detail = SavingDetail(
            accountId = acc.accountId,
            rateId = rate.rateId,
            initialDeposit = amt,
            startDate = now,
            maturityDate = now + rate.termMonths * 30L * 86_400_000L,
            monthlyProfit = calculateMonthlyProfit(amt, rate.interestRate),
            autoRenew = true
        )
        savingDetails[acc.accountId] = detail
        onSavingDetailSaved?.invoke(detail)
        return detail
    }

    @Synchronized
    fun getSavingDetail(accId: String): SavingDetail? {
        val detail = savingDetails[accId] ?: return null
        val acc = accountRepository.getAccountById(accId) ?: return detail
        val rate = savingRates[detail.rateId] ?: return detail
        val liveProfit = detail.calculateEstimatedProfit(acc.balance, rate.interestRate)
        return detail.copy(monthlyProfit = liveProfit)
    }

    @Synchronized
    fun getMortgageDetail(accId: String): MortgageDetail? = mortgageDetails[accId]

    @Synchronized
    fun payMortgageInstallment(mortgageAccId: String, sourceAccId: String): MortgageDetail {
        val mortgageAcc = accountRepository.getAccountById(mortgageAccId)
            ?: throw IllegalArgumentException("Không tìm thấy tài khoản vay $mortgageAccId")
        require(mortgageAcc.accountType == AccountType.MORTGAGE) { "Tài khoản không phải Mortgage" }
        val detail = mortgageDetails[mortgageAccId]
            ?: throw IllegalArgumentException("Không tìm thấy chi tiết khoản vay $mortgageAccId")
        require(detail.remainingDebt.compareTo(BigDecimal.ZERO) > 0) { "Khoản vay đã tất toán hoàn toàn" }

        val srcAcc = accountRepository.getAccountById(sourceAccId)
            ?: throw IllegalArgumentException("Không tìm thấy tài khoản thanh toán $sourceAccId")
        require(srcAcc.userId == mortgageAcc.userId) { "Tài khoản thanh toán không thuộc chủ khoản vay" }
        require(srcAcc.canTransact()) { "Tài khoản thanh toán đang bị khóa (${srcAcc.status.name})" }
        require(srcAcc.accountType != AccountType.MORTGAGE) { "Không thể dùng tài khoản vay để trả nợ" }

        val payAmt = detail.paymentAmount.min(detail.remainingDebt)
        require(srcAcc.hasSufficientBalance(payAmt)) {
            "Số dư tài khoản thanh toán không đủ (Cần: ${FormatAndSecurityUtils.formatVnd(payAmt)})"
        }

        val deducted = accountRepository.updateBalanceAtomic(sourceAccId, null, payAmt)
        require(deducted) { "Trừ tiền kỳ trả góp thất bại" }

        val newDebt = detail.remainingDebt.subtract(payAmt).max(BigDecimal.ZERO)
        val daysToAdd = if (detail.paymentFrequency == PaymentFrequency.MONTHLY) 30L else 14L
        val updatedDetail = detail.copy(
            remainingDebt = newDebt,
            nextDueDate = detail.nextDueDate + daysToAdd * 86_400_000L
        )
        mortgageDetails[mortgageAccId] = updatedDetail
        accountRepository.seedAccount(mortgageAcc.copy(balance = newDebt))
        onMortgageDetailSaved?.invoke(updatedDetail)

        securityService.logEvent(
            actorId = mortgageAcc.userId,
            action = "MORTGAGE_INSTALLMENT_PAID",
            entity = "mortgage_details",
            entityId = mortgageAccId,
            status = "COMPLETED",
            details = "Thanh toán 1 kỳ Mortgage (${FormatAndSecurityUtils.formatVnd(payAmt)}) từ STK ${srcAcc.accountNumber} — Dư nợ mới: ${FormatAndSecurityUtils.formatVnd(newDebt)}"
        )
        return updatedDetail
    }

    @Synchronized
    fun updateMortgagePaymentFrequency(accId: String, frequency: PaymentFrequency): MortgageDetail? {
        val existing = mortgageDetails[accId] ?: return null
        val updatedAmount = when (frequency) {
            PaymentFrequency.MONTHLY -> existing.monthlyPayment()
            PaymentFrequency.BI_WEEKLY -> existing.biWeeklyPayment()
        }
        val updated = existing.copy(
            paymentFrequency = frequency,
            paymentAmount = updatedAmount
        )
        mortgageDetails[accId] = updated
        onMortgageDetailSaved?.invoke(updated)

        val acc = accountRepository.getAccountById(accId)
        securityService.logEvent(
            actorId = acc?.userId ?: "SYSTEM",
            action = "MORTGAGE_FREQUENCY_UPDATED",
            entity = "mortgage_details",
            entityId = accId,
            status = "UPDATED",
            details = "Đổi kỳ hạn trả góp Mortgage ($accId) sang ${frequency.name}: ${FormatAndSecurityUtils.formatVnd(updatedAmount)}"
        )
        return updated
    }

    @Synchronized
    fun getAllSavingRates(): List<SavingRate> = savingRates.values.sortedBy { it.termMonths }

    @Synchronized
    fun getSavingRateById(rateId: String): SavingRate? = savingRates[rateId]

    @Synchronized
    fun updateSavingRate(rateId: String, newRate: BigDecimal, officerId: String): SavingRate {
        require(newRate.compareTo(BigDecimal.ZERO) > 0 && newRate.compareTo(BigDecimal("30")) <= 0) {
            "Lãi suất phải nằm trong khoảng > 0% và <= 30%/năm"
        }
        val existing = savingRates[rateId]
            ?: throw IllegalArgumentException("Không tìm thấy kỳ hạn lãi suất $rateId")
        val updated = existing.copy(
            interestRate = newRate.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().let {
                if (it.scale() < 1) it.setScale(1, RoundingMode.HALF_UP) else it
            },
            updatedByOfficerId = officerId,
            updatedAt = System.currentTimeMillis()
        )
        savingRates[rateId] = updated
        onSavingRateSaved?.invoke(updated)

        // Recalculate monthlyProfit for all Saving accounts using this rateId
        savingDetails.entries.filter { it.value.rateId == rateId }.forEach { (accId, detail) ->
            val currentBal = accountRepository.getAccountById(accId)?.balance ?: detail.initialDeposit
            val recalculated = detail.copy(
                monthlyProfit = calculateMonthlyProfit(currentBal, updated.interestRate)
            )
            savingDetails[accId] = recalculated
            onSavingDetailSaved?.invoke(recalculated)
        }

        securityService.logEvent(
            actorId = officerId,
            action = "SAVING_RATE_UPDATED",
            entity = "saving_rates",
            entityId = rateId,
            status = "UPDATED",
            details = "Bank Officer ($officerId) cập nhật lãi suất kỳ hạn ${updated.termMonths} tháng từ ${existing.interestRate}% → ${updated.interestRate}%/năm"
        )
        return updated
    }

    fun calculateMonthlyProfit(balance: BigDecimal, annualRatePercent: BigDecimal): BigDecimal {
        if (balance.compareTo(BigDecimal.ZERO) <= 0 || annualRatePercent.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO
        }
        return balance.multiply(annualRatePercent).divide(BigDecimal("1200"), 0, RoundingMode.HALF_UP)
    }

    @Synchronized
    fun updateAccountStatus(accountId: String, status: AccountStatus, officerId: String): BankAccount? {
        val updated = accountRepository.updateAccountStatus(accountId, status) ?: return null
        securityService.logEvent(
            actorId = officerId,
            action = "ACCOUNT_STATUS_UPDATED",
            entity = "accounts",
            entityId = accountId,
            status = status.name,
            details = "Bank Officer ($officerId) cập nhật trạng thái tài khoản ${updated.accountNumber} (${updated.ownerName}) thành ${status.name}"
        )
        return updated
    }

    @Synchronized
    fun syncSavingProfitForAccount(accountId: String, currentBalance: BigDecimal) {
        val detail = savingDetails[accountId] ?: return
        val rate = savingRates[detail.rateId] ?: return
        val newProfit = calculateMonthlyProfit(currentBalance, rate.interestRate)
        if (newProfit.compareTo(detail.monthlyProfit) != 0) {
            val updated = detail.copy(monthlyProfit = newProfit)
            savingDetails[accountId] = updated
            onSavingDetailSaved?.invoke(updated)
        }
    }

    override fun getAccountById(accountId: String): BankAccount? = accountRepository.getAccountById(accountId)

    override fun getAccountByNumber(accNum: String): BankAccount? = accountRepository.getAccountByNumber(accNum)

    override fun getAccountsByUserId(userId: String): List<BankAccount> = accountRepository.getAccountsByUserId(userId)

    override fun updateBalanceAtomic(srcId: String?, dstId: String?, amt: BigDecimal): Boolean =
        accountRepository.updateBalanceAtomic(srcId, dstId, amt)
}
