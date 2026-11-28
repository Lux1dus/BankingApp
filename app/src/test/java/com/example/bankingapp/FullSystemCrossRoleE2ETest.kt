package com.example.bankingapp

import com.example.bankingapp.common.db.BankingDatabaseStore
import com.example.bankingapp.common.model.AccountStatus
import com.example.bankingapp.common.model.AccountType
import com.example.bankingapp.common.model.BankAccount
import com.example.bankingapp.common.model.Transaction
import com.example.bankingapp.common.model.TransactionStatus
import com.example.bankingapp.common.model.User
import com.example.bankingapp.common.model.UserRole
import com.example.bankingapp.common.model.UserStatus
import com.example.bankingapp.features.chatbot.ChatInputType
import com.example.bankingapp.features.corebanking.AuthService
import com.example.bankingapp.features.corebanking.MortgageDetail
import com.example.bankingapp.features.corebanking.PaymentFrequency
import com.example.bankingapp.features.corebanking.SavingDetail
import com.example.bankingapp.features.corebanking.SavingRate
import com.example.bankingapp.features.navigation.BankBranch
import com.example.bankingapp.features.navigation.MapService
import com.example.bankingapp.features.security.AuditLog
import com.example.bankingapp.features.security.EkycStatus
import com.example.bankingapp.features.security.EkycVerification
import com.example.bankingapp.features.security.OtpChallenge
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.example.bankingapp.features.utilities.UtilityOrder
import com.example.bankingapp.features.utilities.UtilityOrderStatus
import com.example.bankingapp.features.utilities.UtilityServiceItem
import com.example.bankingapp.features.utilities.UtilityServiceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Full-system End-to-End tests exercising all nodes, both roles (CUSTOMER & BANK_OFFICER),
 * cross-module synchronization, and the 14-table persistence lifecycle.
 */
class FullSystemCrossRoleE2ETest {

    private fun runWithCleanSystem(block: (store: InMemory14TableStore) -> Unit) {
        val store = InMemory14TableStore()
        AuthService.logout()
        DemoSessionProvider.detachDatabase()
        DemoSessionProvider.resetDemoData()
        DemoSessionProvider.attachDatabase(store)
        try {
            block(store)
        } finally {
            AuthService.logout()
            DemoSessionProvider.detachDatabase()
            DemoSessionProvider.resetDemoData()
        }
    }

    @Test
    fun e2e_officerCustomerLifecycle_createEditLockFreezeUnfreezeAndTransferIsolation() = runWithCleanSystem { store ->
        val officer = AuthService.login("officer", "123456")
        assertNotNull(officer)
        assertEquals(UserRole.BANK_OFFICER, officer!!.role)
        assertEquals(officer.userId, DemoSessionProvider.activeOfficerId())

        // Officer creates a brand new customer + Checking, Saving, and Mortgage (0 -> 500M)
        val newCustomer = AuthService.createCustomer(
            username = "khachmoi_e2e",
            rawPwd = "123456",
            fullName = "Phạm Minh Khôi",
            email = "khoi.pham@demo.vn",
            phoneNumber = "0981112223"
        )
        val checkingAcc = DemoSessionProvider.accountService.createAccount(
            userId = newCustomer.userId,
            type = AccountType.CHECKING,
            initialBalance = BigDecimal("20000000"),
            officerId = officer.userId
        )
        val savingAcc = DemoSessionProvider.accountService.createAccount(
            userId = newCustomer.userId,
            type = AccountType.SAVING,
            initialBalance = BigDecimal("30000000"),
            rateId = "RATE_12M",
            officerId = officer.userId
        )
        val mortgageAcc = DemoSessionProvider.accountService.createAccount(
            userId = newCustomer.userId,
            type = AccountType.MORTGAGE,
            initialBalance = BigDecimal.ZERO,
            officerId = officer.userId
        )
        assertEquals(0, BigDecimal("500000000").compareTo(mortgageAcc.balance))
        assertEquals(0, BigDecimal("500000000").compareTo(DemoSessionProvider.accountService.getMortgageDetail(mortgageAcc.accountId)!!.remainingDebt))

        // Officer updates customer name -> ownerName across all their accounts syncs automatically & persists
        AuthService.updateCustomerProfile(newCustomer.userId, "Phạm Minh Khôi VIP", "khoi.vip@demo.vn", "0989990001")
        assertEquals("Phạm Minh Khôi VIP", DemoSessionProvider.accountRepository.getAccountById(checkingAcc.accountId)?.ownerName)
        assertEquals("Phạm Minh Khôi VIP", store.loadAllAccounts().first { it.accountId == savingAcc.accountId }.ownerName)

        // Officer LOCKS user -> login fails, transfers to & from locked user are blocked
        assertTrue(AuthService.updateUserStatus(newCustomer.userId, UserStatus.LOCKED))
        assertNull(AuthService.login("khachmoi_e2e", "123456"))
        assertThrows(IllegalArgumentException::class.java) {
            DemoSessionProvider.transactionService.processTransfer(
                srcId = "acc_checking_01",
                dstNum = checkingAcc.accountNumber,
                bankCode = null,
                amt = BigDecimal("500000")
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            DemoSessionProvider.transactionService.processWithdraw(checkingAcc.accountId, BigDecimal("500000"))
        }

        // Officer UNLOCKS user -> login succeeds; now Officer FREEZES Checking account
        assertTrue(AuthService.updateUserStatus(newCustomer.userId, UserStatus.ACTIVE))
        val loggedCust = AuthService.login("khachmoi_e2e", "123456")
        assertNotNull(loggedCust)
        assertEquals(newCustomer.userId, DemoSessionProvider.activeCustomerId())

        val frozen = DemoSessionProvider.accountService.updateAccountStatus(checkingAcc.accountId, AccountStatus.FROZEN, officer.userId)
        assertEquals(AccountStatus.FROZEN, frozen?.status)
        assertThrows(IllegalArgumentException::class.java) {
            DemoSessionProvider.transactionService.processWithdraw(checkingAcc.accountId, BigDecimal("500000"))
        }

        // Officer UNFREEZES Checking account -> transfer succeeds via OTP
        val unfrozen = DemoSessionProvider.accountService.updateAccountStatus(checkingAcc.accountId, AccountStatus.ACTIVE, officer.userId)
        assertEquals(AccountStatus.ACTIVE, unfrozen?.status)

        val pendingTx = DemoSessionProvider.transactionService.processTransfer(
            srcId = checkingAcc.accountId,
            dstNum = "1001000999888",
            bankCode = null,
            amt = BigDecimal("1000000")
        )
        val ch = DemoSessionProvider.securityService.requestOtp(newCustomer.userId, pendingTx.transactionId)
        val otp = DemoSessionProvider.securityService.getDemoOtpForDisplay(ch.challengeId)!!
        assertTrue(DemoSessionProvider.securityService.verifyOtp(ch.challengeId, otp))
        val committed = DemoSessionProvider.transactionService.commitTransaction(pendingTx.transactionId, ch.challengeId, null)
        assertEquals(TransactionStatus.COMPLETED, committed.status)
        assertEquals(0, BigDecimal("19000000").compareTo(DemoSessionProvider.accountRepository.getAccountById(checkingAcc.accountId)!!.balance))

        // Verify isolation: khachmoi sees only their own transaction, not An's seeded ones
        val myTxs = DemoSessionProvider.transactionService.getAllTransactions().filter { it.userId == newCustomer.userId }
        assertEquals(1, myTxs.size)
        assertTrue(DemoSessionProvider.securityService.getAuditLogs().any { it.action == "ACCOUNT_STATUS_UPDATED" && it.entityId == checkingAcc.accountId })
    }

    @Test
    fun e2e_ekycTwoWayWorkflow_highValueGateAndColdRestartPersistence() = runWithCleanSystem { store ->
        val customer = AuthService.login("customer", "123456")!!
        val sec = DemoSessionProvider.securityService
        val txSvc = DemoSessionProvider.transactionService

        // Initially PENDING (#1) -> customer blocked from submitting duplicate
        val initialEkyc = sec.getLatestEkycForUser(customer.userId)!!
        assertEquals(EkycStatus.PENDING, initialEkyc.status)
        assertThrows(IllegalStateException::class.java) {
            sec.submitEkyc(customer.userId, "079099001234", "demo://doc.jpg", "demo://face.jpg")
        }

        // Officer rejects eKYC -> high-value transfer & flight booking >= 10M blocked
        AuthService.login("officer", "123456")
        assertTrue(sec.reviewEkyc(initialEkyc.ekycId, DemoSessionProvider.activeOfficerId(), approved = false, reason = "Ảnh mờ"))
        assertFalse(sec.reviewEkyc(initialEkyc.ekycId, DemoSessionProvider.activeOfficerId(), approved = true))

        AuthService.login("customer", "123456")
        assertThrows(IllegalArgumentException::class.java) {
            txSvc.processTransfer("acc_checking_01", "0071001234567", "VCB", BigDecimal("15000000"))
        }
        val flightSvc = DemoSessionProvider.utilityEngine.getServiceByType(UtilityServiceType.FLIGHT)!!
        assertThrows(IllegalArgumentException::class.java) {
            DemoSessionProvider.utilityEngine.createUtilityOrderAndTransaction(
                userId = customer.userId,
                srcAccId = "acc_checking_01",
                serviceId = flightSvc.serviceId,
                providerCustomerId = "VN240",
                amount = BigDecimal("12500000"),
                metadataPayload = """{"serviceType":"FLIGHT"}""",
                description = "Vé Thương gia"
            )
        }

        // Customer resubmits (Attempt #2)
        val resubmitted = sec.submitEkyc(customer.userId, "079099001234", "demo://doc_hd.jpg", "demo://face_hd.jpg", "Nguyễn Văn An")
        assertEquals(EkycStatus.PENDING, resubmitted.status)
        assertEquals(2, sec.getEkycAttemptCount(customer.userId))

        // Simulate Cold App Restart from persisted SQLite store -> attempt #2 must survive
        DemoSessionProvider.attachDatabase(store)
        assertEquals(2, DemoSessionProvider.securityService.getEkycAttemptCount(customer.userId))
        assertEquals(EkycStatus.PENDING, DemoSessionProvider.securityService.getLatestEkycForUser(customer.userId)?.status)

        // Officer approves #2 -> Customer high-value transfer requires Biometric (fails without bio, succeeds with bio + OTP)
        val officer = AuthService.login("officer", "123456")!!
        assertTrue(DemoSessionProvider.securityService.reviewEkyc(resubmitted.ekycId, officer.userId, approved = true))

        AuthService.login("customer", "123456")
        val failTx = txSvc.processTransfer("acc_checking_01", "0071001234567", "VCB", BigDecimal("15000000"))
        val ch1 = sec.requestOtp(customer.userId, failTx.transactionId)
        val otp1 = sec.getDemoOtpForDisplay(ch1.challengeId)!!
        assertTrue(sec.verifyOtp(ch1.challengeId, otp1))
        val failedCommit = txSvc.commitTransaction(failTx.transactionId, ch1.challengeId, bioId = null)
        assertEquals(TransactionStatus.FAILED, failedCommit.status)
        assertEquals(0, BigDecimal("50000000").compareTo(DemoSessionProvider.accountRepository.getAccountById("acc_checking_01")!!.balance))

        val passTx = txSvc.processTransfer("acc_checking_01", "0071001234567", "VCB", BigDecimal("15000000"))
        val bio = sec.verifyBiometrics(customer.userId, passTx.transactionId, passed = true)
        val ch2 = sec.requestOtp(customer.userId, passTx.transactionId)
        val otp2 = sec.getDemoOtpForDisplay(ch2.challengeId)!!
        assertTrue(sec.verifyOtp(ch2.challengeId, otp2))
        val okCommit = txSvc.commitTransaction(passTx.transactionId, ch2.challengeId, bio.verificationId)
        assertEquals(TransactionStatus.COMPLETED, okCommit.status)
        assertEquals(0, BigDecimal("35000000").compareTo(DemoSessionProvider.accountRepository.getAccountById("acc_checking_01")!!.balance))
    }

    @Test
    fun e2e_savingProfitSync_rateUpdate_internalTransferAndOfficerRefunds() = runWithCleanSystem { store ->
        val customer = AuthService.login("customer", "123456")!!
        val sec = DemoSessionProvider.securityService
        val txSvc = DemoSessionProvider.transactionService

        // Deposit 12M to Saving (120M -> 132M): SavingDetail monthly_profit in DB must sync to 715,000 automatically!
        val depTx = txSvc.processDeposit("acc_saving_01", BigDecimal("12000000"))
        val bio = sec.verifyBiometrics(customer.userId, depTx.transactionId, passed = true)
        val chDep = sec.requestOtp(customer.userId, depTx.transactionId)
        assertTrue(sec.verifyOtp(chDep.challengeId, sec.getDemoOtpForDisplay(chDep.challengeId)!!))
        assertEquals(TransactionStatus.COMPLETED, txSvc.commitTransaction(depTx.transactionId, chDep.challengeId, bio.verificationId).status)

        val storedSavingAfterDeposit = store.loadAllSavingDetails().first { it.accountId == "acc_saving_01" }
        assertEquals(0, BigDecimal("715000").compareTo(storedSavingAfterDeposit.monthlyProfit))

        // Officer updates RATE_12M to 7.5% -> SavingDetail monthly_profit updates to 825,000 in DB
        val officer = AuthService.login("officer", "123456")!!
        DemoSessionProvider.accountService.updateSavingRate("RATE_12M", BigDecimal("7.5"), officer.userId)
        val storedSavingAfterRate = store.loadAllSavingDetails().first { it.accountId == "acc_saving_01" }
        assertEquals(0, BigDecimal("825000").compareTo(storedSavingAfterRate.monthlyProfit))

        // Customer pays Electricity utility (845,000) -> order PAID
        AuthService.login("customer", "123456")
        val elecSvc = DemoSessionProvider.utilityEngine.getServiceByType(UtilityServiceType.ELECTRICITY)!!
        val (order, utilTx) = DemoSessionProvider.utilityEngine.createUtilityOrderAndTransaction(
            userId = customer.userId,
            srcAccId = "acc_checking_01",
            serviceId = elecSvc.serviceId,
            providerCustomerId = "PE010012345",
            amount = BigDecimal("845000"),
            metadataPayload = """{"serviceType":"ELECTRICITY"}""",
            description = "EVN HCMC"
        )
        val chUtil = sec.requestOtp(customer.userId, utilTx.transactionId)
        assertTrue(sec.verifyOtp(chUtil.challengeId, sec.getDemoOtpForDisplay(chUtil.challengeId)!!))
        assertEquals(TransactionStatus.COMPLETED, txSvc.commitTransaction(utilTx.transactionId, chUtil.challengeId, null).status)
        assertEquals(UtilityOrderStatus.PAID, DemoSessionProvider.utilityEngine.getOrdersByUser(customer.userId).first { it.orderId == order.orderId }.status)

        // Officer refunds utility transaction -> balance restored, order marked REFUNDED, audit actor = officer
        AuthService.login("officer", "123456")
        assertTrue(txSvc.refundTransactionByActor(utilTx.transactionId, "Hoàn tiền hóa đơn trùng", officer.userId))
        assertEquals(0, BigDecimal("50000000").compareTo(DemoSessionProvider.accountRepository.getAccountById("acc_checking_01")!!.balance))
        assertEquals(UtilityOrderStatus.REFUNDED, store.loadAllUtilityOrders().first { it.orderId == order.orderId }.status)
        assertTrue(sec.getAuditLogs().any { it.action == "TX_REFUNDED" && it.actorId == officer.userId && it.entityId == utilTx.transactionId })
    }

    @Test
    fun e2e_member3NodesLiveCrossLinkage_chatbotIntentsProfileAtmAndMortgage() = runWithCleanSystem { _ ->
        val customer = AuthService.login("customer", "123456")!!
        val bot = DemoSessionProvider.chatbotService
        val map = DemoSessionProvider.mapService

        // Mortgage switch to BI_WEEKLY reflects in live Chatbot VIEW_ACCOUNTS reply
        DemoSessionProvider.accountService.updateMortgagePaymentFrequency("acc_mortgage_01", PaymentFrequency.BI_WEEKLY)
        val accReply = bot.processUserInput(customer.userId, "Xem số dư tài khoản và khoản vay", ChatInputType.TEXT)
        assertEquals("VIEW_ACCOUNTS", accReply.detectedIntent)
        assertTrue(accReply.messageText.contains("50,000,000 VNĐ"))
        assertTrue(accReply.messageText.contains("850,000,000 VNĐ"))
        assertTrue(accReply.messageText.contains("BI_WEEKLY"))

        // Disambiguation checks across ATM + withdraw, Profile vs eKYC, and Deposit
        val atmReply = bot.processUserInput(customer.userId, "Tìm cây ATM rút tiền gần nhất", ChatInputType.TEXT)
        assertEquals("FIND_NEAREST_BRANCH", atmReply.detectedIntent)
        assertEquals("app://navigation/branches", atmReply.actionDestination)

        val ekycReply = bot.processUserInput(customer.userId, "Kiểm tra hồ sơ eKYC của tôi", ChatInputType.TEXT)
        assertEquals("CHECK_EKYC", ekycReply.detectedIntent)
        assertEquals("app://security/ekyc", ekycReply.actionDestination)

        val profileReply = bot.processUserInput(customer.userId, "Tôi muốn sửa hồ sơ cá nhân", ChatInputType.TEXT)
        assertEquals("VIEW_PROFILE", profileReply.detectedIntent)
        assertEquals("app://profile", profileReply.actionDestination)

        val depReply = bot.processUserInput(customer.userId, "Nạp tiền vào tài khoản", ChatInputType.TEXT)
        assertEquals("DEPOSIT_WITHDRAW", depReply.detectedIntent)
        assertEquals("app://transactions/deposit_withdraw", depReply.actionDestination)

        // Emulator default GPS in US (Mountain View) yields empty within 50km -> triggers TDTU Q7 fallback in UI
        assertTrue(map.findNearbyBranches(37.422, -122.084, radiusKm = 50.0).isEmpty())
        assertEquals("br_tdtu_q7", map.findNearestOpenBranch(MapService.DEFAULT_LAT, MapService.DEFAULT_LNG)?.first?.branchId)
    }

    @Test
    fun e2e_securityAuditRedactionAnd14TableReset() = runWithCleanSystem { store ->
        val officer = AuthService.login("officer", "123456")!!
        val sec = DemoSessionProvider.securityService

        // Generate real OTP & inject sensitive test string into audit logs
        val tx = DemoSessionProvider.transactionService.processDeposit("acc_checking_01", BigDecimal("500000"))
        val challenge = sec.requestOtp("user_cust_01", tx.transactionId)
        val plainOtp = sec.getDemoOtpForDisplay(challenge.challengeId)!!

        sec.logEvent(
            actorId = officer.userId,
            action = "TEST_SENSITIVE_AUDIT",
            entity = "security_audit_logs",
            entityId = "SENSITIVE-1",
            status = "INFO",
            details = "password=SecretDemo2026 otp=$plainOtp secret=sk_live_secret"
        )

        store.loadAllAuditLogs().forEach { log ->
            assertFalse("Leaked plain OTP in DB log!", log.details.contains(plainOtp))
            assertFalse("Leaked password in DB log!", log.details.contains("SecretDemo2026"))
            assertFalse("Leaked secret key in DB log!", log.details.contains("sk_live_secret"))
        }

        // Verify all 14 tables exist in summary and resetDemoData restores clean defaults
        val counts = store.getTableRowCounts()
        assertEquals(14, counts.size)
        DemoSessionProvider.resetDemoData()
        assertEquals(0, BigDecimal("6.5").compareTo(DemoSessionProvider.accountService.getSavingRateById("RATE_12M")!!.interestRate))
        assertEquals(EkycStatus.PENDING, DemoSessionProvider.securityService.getLatestEkycForUser("user_cust_01")?.status)
    }

    private class InMemory14TableStore : BankingDatabaseStore {
        private val users = LinkedHashMap<String, User>()
        private val accounts = LinkedHashMap<String, BankAccount>()
        private val savingRates = LinkedHashMap<String, SavingRate>()
        private val savingDetails = LinkedHashMap<String, SavingDetail>()
        private val mortgageDetails = LinkedHashMap<String, MortgageDetail>()
        private val ekycList = LinkedHashMap<String, EkycVerification>()
        private val auditLogs = LinkedHashMap<String, AuditLog>()
        private val transactions = LinkedHashMap<String, Transaction>()
        private val otpChallenges = LinkedHashMap<String, OtpChallenge>()
        private val utilityServices = LinkedHashMap<String, UtilityServiceItem>()
        private val utilityOrders = LinkedHashMap<String, UtilityOrder>()
        private val branches = LinkedHashMap<String, BankBranch>()
        private val chatSessions = LinkedHashMap<String, com.example.bankingapp.features.chatbot.ChatbotSession>()
        private val chatMessages = LinkedHashMap<String, com.example.bankingapp.features.chatbot.ChatMessage>()

        override fun isEmpty(): Boolean = users.isEmpty()

        override fun clearAllTables() {
            users.clear()
            accounts.clear()
            savingRates.clear()
            savingDetails.clear()
            mortgageDetails.clear()
            ekycList.clear()
            auditLogs.clear()
            transactions.clear()
            otpChallenges.clear()
            utilityServices.clear()
            utilityOrders.clear()
            branches.clear()
            chatSessions.clear()
            chatMessages.clear()
        }

        override fun getTableRowCounts(): Map<String, Int> = linkedMapOf(
            "users" to users.size,
            "accounts" to accounts.size,
            "saving_rates" to savingRates.size,
            "saving_details" to savingDetails.size,
            "mortgage_details" to mortgageDetails.size,
            "ekyc_verifications" to ekycList.size,
            "security_audit_logs" to auditLogs.size,
            "transactions" to transactions.size,
            "otp_challenges" to otpChallenges.size,
            "utility_services" to utilityServices.size,
            "utility_orders" to utilityOrders.size,
            "bank_branches" to branches.size,
            "chatbot_sessions" to chatSessions.size,
            "chat_messages" to chatMessages.size
        )

        override fun loadAllUsers(): List<User> = users.values.toList()
        override fun upsertUser(user: User) { users[user.userId] = user }

        override fun loadAllAccounts(): List<BankAccount> = accounts.values.toList()
        override fun upsertAccount(account: BankAccount) { accounts[account.accountId] = account }

        override fun loadAllSavingRates(): List<SavingRate> = savingRates.values.toList()
        override fun upsertSavingRate(rate: SavingRate) { savingRates[rate.rateId] = rate }

        override fun loadAllSavingDetails(): List<SavingDetail> = savingDetails.values.toList()
        override fun upsertSavingDetail(detail: SavingDetail) { savingDetails[detail.accountId] = detail }

        override fun loadAllMortgageDetails(): List<MortgageDetail> = mortgageDetails.values.toList()
        override fun upsertMortgageDetail(detail: MortgageDetail) { mortgageDetails[detail.accountId] = detail }

        override fun loadAllEkyc(): List<EkycVerification> = ekycList.values.toList()
        override fun upsertEkyc(ekyc: EkycVerification) { ekycList[ekyc.ekycId] = ekyc }

        override fun loadAllAuditLogs(): List<AuditLog> = auditLogs.values.toList()
        override fun upsertAuditLog(log: AuditLog) { auditLogs[log.logId] = log }

        override fun loadAllTransactions(): List<Transaction> = transactions.values.toList()
        override fun upsertTransaction(tx: Transaction) { transactions[tx.transactionId] = tx }

        override fun upsertOtpChallenge(challenge: OtpChallenge) { otpChallenges[challenge.challengeId] = challenge }

        override fun loadAllUtilityServices(): List<UtilityServiceItem> = utilityServices.values.toList()
        override fun upsertUtilityService(service: UtilityServiceItem) { utilityServices[service.serviceId] = service }

        override fun loadAllUtilityOrders(): List<UtilityOrder> = utilityOrders.values.toList()
        override fun upsertUtilityOrder(order: UtilityOrder) { utilityOrders[order.orderId] = order }

        override fun loadAllBranches(): List<BankBranch> = branches.values.toList()
        override fun upsertBankBranch(branch: BankBranch) { branches[branch.branchId] = branch }

        override fun loadAllChatSessions(): List<com.example.bankingapp.features.chatbot.ChatbotSession> = chatSessions.values.toList()
        override fun upsertChatSession(session: com.example.bankingapp.features.chatbot.ChatbotSession) { chatSessions[session.sessionId] = session }

        override fun loadAllChatMessages(): List<com.example.bankingapp.features.chatbot.ChatMessage> = chatMessages.values.toList()
        override fun upsertChatMessage(message: com.example.bankingapp.features.chatbot.ChatMessage) { chatMessages[message.messageId] = message }
    }
}
