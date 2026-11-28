package com.example.bankingapp

import com.example.bankingapp.common.model.AccountType
import com.example.bankingapp.common.model.UserRole
import com.example.bankingapp.common.model.UserStatus
import com.example.bankingapp.features.corebanking.AccountService
import com.example.bankingapp.features.corebanking.AuthService
import com.example.bankingapp.features.corebanking.PaymentFrequency
import com.example.bankingapp.features.security.SecurityService
import com.example.bankingapp.features.transactions.MockAccountRepository
import com.example.bankingapp.features.transactions.TransactionService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

class Member1CoreBankingTest {

    private lateinit var accountRepo: MockAccountRepository
    private lateinit var securityService: SecurityService
    private lateinit var accountService: AccountService
    private lateinit var txService: TransactionService

    @Before
    fun setUp() {
        AuthService.logout()
        AuthService.resetDefaultUsers()
        accountRepo = MockAccountRepository()
        securityService = SecurityService()
        accountService = AccountService(accountRepo, securityService)
        txService = TransactionService(accountRepo, securityService)
    }

    @Test
    fun auth_loginCustomerAndOfficer_returnsCorrectRolesAndRejectsLockedOrWrongPassword() {
        val cust = AuthService.login("customer", "123456")
        assertNotNull(cust)
        assertEquals(UserRole.CUSTOMER, cust?.role)

        val officer = AuthService.login("officer", "123456")
        assertNotNull(officer)
        assertEquals(UserRole.BANK_OFFICER, officer?.role)

        // Locked account cannot log in
        assertNull(AuthService.login("lehoangcuong", "123456"))
        assertNull(AuthService.login("customer", "wrong_pass"))
    }

    @Test
    fun profile_customerUpdatesInfo_persistsAndSyncsCurrentUser() {
        val loggedIn = AuthService.login("customer", "123456")
        assertNotNull(loggedIn)

        val updated = AuthService.updateCustomerProfile(
            userId = loggedIn!!.userId,
            fullName = "Nguyễn Văn An (Updated)",
            email = "an.new@demo.vn",
            phoneNumber = "0909998887"
        )
        assertEquals("Nguyễn Văn An (Updated)", updated.fullName)
        assertEquals("an.new@demo.vn", updated.email)
        assertEquals("0909998887", AuthService.getCurrentUser()?.phoneNumber)
    }

    @Test
    fun officer_createNewCustomerAndOpenAccounts_succeedsAndLogsAudit() {
        val newCustomer = AuthService.createCustomer(
            username = "khachmoi01",
            rawPwd = "123456",
            fullName = "Phạm Quốc Minh",
            email = "minh.pham@demo.vn",
            phoneNumber = "0987654321"
        )
        assertEquals(UserRole.CUSTOMER, newCustomer.role)
        assertEquals(UserStatus.ACTIVE, newCustomer.status)

        val checking = accountService.createAccount(
            userId = newCustomer.userId,
            type = AccountType.CHECKING,
            initialBalance = BigDecimal("25000000"),
            officerId = "user_officer_01"
        )
        assertEquals(AccountType.CHECKING, checking.accountType)
        assertEquals(0, BigDecimal("25000000").compareTo(checking.balance))
        assertTrue(securityService.getAuditLogs().any { it.action == "ACCOUNT_CREATED" && it.entityId == checking.accountId })

        // Newly created customer can log in immediately
        val loggedIn = AuthService.login("khachmoi01", "123456")
        assertNotNull(loggedIn)
        assertEquals(newCustomer.userId, loggedIn?.userId)
    }

    @Test
    fun officer_createDuplicateCustomerOrInvalidPhone_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            AuthService.createCustomer("customer", "123456", "Trùng User", "a@b.com", "0901234567")
        }
        assertThrows(IllegalArgumentException::class.java) {
            AuthService.createCustomer("user999", "123456", "Sai SĐT", "a@b.com", "123")
        }
    }

    @Test
    fun saving_monthlyProfitCalculationAndOfficerRateUpdate_recalculatesProfitAndLogsAudit() {
        // Default 120,000,000 VNĐ at 6.5%/year -> 650,000 VNĐ/month
        val initialDetail = accountService.getSavingDetail("acc_saving_01")
        assertNotNull(initialDetail)
        assertEquals(0, BigDecimal("650000").compareTo(initialDetail!!.monthlyProfit))

        // Officer updates RATE_12M to 7.5%/year -> 750,000 VNĐ/month
        val updatedRate = accountService.updateSavingRate("RATE_12M", BigDecimal("7.5"), "user_officer_01")
        assertEquals(0, BigDecimal("7.5").compareTo(updatedRate.interestRate))

        val recalculated = accountService.getSavingDetail("acc_saving_01")
        assertEquals(0, BigDecimal("750000").compareTo(recalculated!!.monthlyProfit))
        assertTrue(securityService.getAuditLogs().any { it.action == "SAVING_RATE_UPDATED" && it.entityId == "RATE_12M" })
    }

    @Test
    fun officer_updateSavingRateInvalidRange_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            accountService.updateSavingRate("RATE_12M", BigDecimal("0"), "user_officer_01")
        }
        assertThrows(IllegalArgumentException::class.java) {
            accountService.updateSavingRate("RATE_12M", BigDecimal("35"), "user_officer_01")
        }
    }

    @Test
    fun mortgage_displaysMonthlyAndBiWeeklyPayments_andSwitchesSchedule() {
        val detail = accountService.getMortgageDetail("acc_mortgage_01")
        assertNotNull(detail)
        assertEquals(PaymentFrequency.MONTHLY, detail!!.paymentFrequency)

        val monthly = detail.monthlyPayment()
        val biWeekly = detail.biWeeklyPayment()
        assertTrue(monthly > BigDecimal.ZERO)
        assertTrue(biWeekly > BigDecimal.ZERO)
        assertEquals(0, monthly.compareTo(detail.paymentAmount))

        val switched = accountService.updateMortgagePaymentFrequency("acc_mortgage_01", PaymentFrequency.BI_WEEKLY)
        assertNotNull(switched)
        assertEquals(PaymentFrequency.BI_WEEKLY, switched!!.paymentFrequency)
        assertEquals(0, biWeekly.compareTo(switched.paymentAmount))
    }

    @Test
    fun integration_depositToSavingUpdatesBalanceAndMonthlyProfitDynamically() {
        val pendingTx = txService.processDeposit("acc_saving_01", BigDecimal("12000000"))
        val challenge = securityService.requestOtp("user_cust_01", pendingTx.transactionId)
        val otp = securityService.getDemoOtpForDisplay(challenge.challengeId)!!
        assertTrue(securityService.verifyOtp(challenge.challengeId, otp))
        val bio = securityService.verifyBiometrics("user_cust_01", pendingTx.transactionId, passed = true)

        txService.commitTransaction(pendingTx.transactionId, challenge.challengeId, bio.verificationId)

        // New balance = 132,000,000 VNĐ; at 6.5%/yr -> 715,000 VNĐ/month
        val updatedAcc = accountService.getAccountById("acc_saving_01")!!
        val updatedSaving = accountService.getSavingDetail("acc_saving_01")!!
        assertEquals(0, BigDecimal("132000000").compareTo(updatedAcc.balance))
        assertEquals(0, BigDecimal("715000").compareTo(updatedSaving.monthlyProfit))
    }

    @Test
    fun officer_createMortgageWithZeroInitialBalance_syncsAccountBalanceAndRemainingDebt() {
        val mortgageAcc = accountService.createAccount(
            userId = "user_cust_02",
            type = AccountType.MORTGAGE,
            initialBalance = BigDecimal.ZERO,
            officerId = "user_officer_01"
        )
        val detail = accountService.getMortgageDetail(mortgageAcc.accountId)
        assertNotNull(detail)
        assertEquals(0, BigDecimal("500000000").compareTo(mortgageAcc.balance))
        assertEquals(0, mortgageAcc.balance.compareTo(detail!!.totalLoan))
        assertEquals(0, mortgageAcc.balance.compareTo(detail.remainingDebt))
    }

    @Test
    fun auth_changePassword_verifiesCurrentPasswordAndPersistsNewHash() {
        val cust = AuthService.login("customer", "123456")!!
        assertThrows(IllegalArgumentException::class.java) {
            AuthService.changePassword(cust.userId, "wrong_pwd", "newpass123")
        }
        assertTrue(AuthService.changePassword(cust.userId, "123456", "newpass123"))
        assertNull(AuthService.login("customer", "123456"))
        assertNotNull(AuthService.login("customer", "newpass123"))
    }

    @Test
    fun mortgage_payInstallment_deductsCheckingReducesDebtAndAdvancesDueDate() {
        val checkingBefore = accountRepo.getAccountById("acc_checking_01")!!.balance
        val detailBefore = accountService.getMortgageDetail("acc_mortgage_01")!!
        val expectedPayment = detailBefore.paymentAmount

        val detailAfter = accountService.payMortgageInstallment("acc_mortgage_01", "acc_checking_01")
        assertEquals(0, checkingBefore.subtract(expectedPayment).compareTo(accountRepo.getAccountById("acc_checking_01")!!.balance))
        assertEquals(0, detailBefore.remainingDebt.subtract(expectedPayment).compareTo(detailAfter.remainingDebt))
        assertEquals(0, detailAfter.remainingDebt.compareTo(accountRepo.getAccountById("acc_mortgage_01")!!.balance))
        assertTrue(detailAfter.nextDueDate > detailBefore.nextDueDate)
        assertTrue(securityService.getAuditLogs().any { it.action == "MORTGAGE_INSTALLMENT_PAID" && it.entityId == "acc_mortgage_01" })
    }
}
