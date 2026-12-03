package com.example.bankingapp

import com.example.bankingapp.common.db.BankingDatabaseStore
import com.example.bankingapp.common.model.BankAccount
import com.example.bankingapp.common.model.Transaction
import com.example.bankingapp.common.model.TransactionStatus
import com.example.bankingapp.common.model.User
import com.example.bankingapp.features.chatbot.ChatActionType
import com.example.bankingapp.features.chatbot.ChatInputType
import com.example.bankingapp.features.chatbot.ChatMessage
import com.example.bankingapp.features.chatbot.ChatSender
import com.example.bankingapp.features.chatbot.ChatbotService
import com.example.bankingapp.features.chatbot.ChatbotSession
import com.example.bankingapp.features.corebanking.AccountService
import com.example.bankingapp.features.corebanking.AuthService
import com.example.bankingapp.features.corebanking.MortgageDetail
import com.example.bankingapp.features.corebanking.SavingDetail
import com.example.bankingapp.features.corebanking.SavingRate
import com.example.bankingapp.features.navigation.BankBranch
import com.example.bankingapp.features.navigation.BranchType
import com.example.bankingapp.features.navigation.MapService
import com.example.bankingapp.features.security.AuditLog
import com.example.bankingapp.features.security.EkycStatus
import com.example.bankingapp.features.security.EkycVerification
import com.example.bankingapp.features.security.OtpChallenge
import com.example.bankingapp.features.security.SecurityService
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.example.bankingapp.features.transactions.MockAccountRepository
import com.example.bankingapp.features.transactions.TransactionService
import com.example.bankingapp.features.utilities.UtilityEngine
import com.example.bankingapp.features.utilities.UtilityOrder
import com.example.bankingapp.features.utilities.UtilityOrderStatus
import com.example.bankingapp.features.utilities.UtilityServiceItem
import com.example.bankingapp.features.utilities.UtilityServiceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

class Member3ServicesAndDbTest {

    private lateinit var accountRepo: MockAccountRepository
    private lateinit var securityService: SecurityService
    private lateinit var accountService: AccountService
    private lateinit var txService: TransactionService
    private lateinit var utilityEngine: UtilityEngine
    private lateinit var mapService: MapService
    private lateinit var chatbotService: ChatbotService

    @Before
    fun setUp() {
        AuthService.logout()
        AuthService.resetDefaultUsers()
        accountRepo = MockAccountRepository()
        securityService = SecurityService()
        accountService = AccountService(accountRepo, securityService)
        txService = TransactionService(accountRepo, securityService)
        utilityEngine = UtilityEngine(txService, securityService)
        txService.onTerminalStatusChanged = { tx ->
            utilityEngine.syncOrderStatusForTransaction(tx.transactionId, tx.status)
        }
        mapService = MapService()
        chatbotService = ChatbotService(accountRepo, accountService, txService, securityService, mapService)
    }

    @Test
    fun utilities_billLookupAndCarrierDetection_returnExpectedValues() {
        val elecDebt = utilityEngine.queryBillDebt(UtilityServiceType.ELECTRICITY, "PE010012345")
        val waterDebt = utilityEngine.queryBillDebt(UtilityServiceType.WATER, "NUOC998877")
        assertEquals(0, BigDecimal("845000").compareTo(elecDebt))
        assertEquals(0, BigDecimal("215000").compareTo(waterDebt))

        assertEquals("Viettel", utilityEngine.detectCarrier("0981234567"))
        assertEquals("MobiFone", utilityEngine.detectCarrier("0901234567"))
        assertEquals("VinaPhone", utilityEngine.detectCarrier("0911234567"))
    }

    @Test
    fun utilities_paymentThroughOtpDeductsBalanceAndMarksOrderPaid() {
        val checkingBefore = accountRepo.getAccountById("acc_checking_01")!!.balance
        val svc = utilityEngine.getServiceByType(UtilityServiceType.ELECTRICITY)!!
        val amount = BigDecimal("845000")

        val (order, tx) = utilityEngine.createUtilityOrderAndTransaction(
            userId = "user_cust_01",
            srcAccId = "acc_checking_01",
            serviceId = svc.serviceId,
            providerCustomerId = "PE010012345",
            amount = amount,
            metadataPayload = """{"serviceType":"ELECTRICITY"}""",
            description = "Thanh toán tiền điện EVN"
        )
        assertEquals(UtilityOrderStatus.PENDING, order.status)

        val challenge = securityService.requestOtp("user_cust_01", tx.transactionId)
        val otp = securityService.getDemoOtpForDisplay(challenge.challengeId)!!
        assertTrue(securityService.verifyOtp(challenge.challengeId, otp))

        val committed = txService.commitTransaction(tx.transactionId, challenge.challengeId, null)
        assertEquals(TransactionStatus.COMPLETED, committed.status)

        val updatedOrder = utilityEngine.getOrdersByUser("user_cust_01").first { it.orderId == order.orderId }
        assertEquals(UtilityOrderStatus.PAID, updatedOrder.status)
        assertEquals(0, checkingBefore.subtract(amount).compareTo(accountRepo.getAccountById("acc_checking_01")!!.balance))
    }

    @Test
    fun utilities_highValueBookingRequiresBiometricAndFailsCleanlyIfRejected() {
        val checkingBefore = accountRepo.getAccountById("acc_checking_01")!!.balance
        val svc = utilityEngine.getServiceByType(UtilityServiceType.FLIGHT)!!

        val (order, tx) = utilityEngine.createUtilityOrderAndTransaction(
            userId = "user_cust_01",
            srcAccId = "acc_checking_01",
            serviceId = svc.serviceId,
            providerCustomerId = "VN-BIZ-01",
            amount = BigDecimal("12500000"),
            metadataPayload = """{"serviceType":"FLIGHT"}""",
            description = "Vé máy bay Thương gia"
        )
        assertTrue(tx.isHighValue)

        val failed = txService.failTransaction(tx.transactionId, "Từ chối sinh trắc học")
        assertEquals(TransactionStatus.FAILED, failed.status)
        val updatedOrder = utilityEngine.getOrdersByUser("user_cust_01").first { it.orderId == order.orderId }
        assertEquals(UtilityOrderStatus.FAILED, updatedOrder.status)
        assertEquals(0, checkingBefore.compareTo(accountRepo.getAccountById("acc_checking_01")!!.balance))
    }

    @Test
    fun navigation_findNearbyBranchesAndBuildWalkingRoute_picksNearestOpenBranch() {
        val nearby = mapService.findNearbyBranches(MapService.DEFAULT_LAT, MapService.DEFAULT_LNG)
        assertTrue(nearby.size >= 5)

        val nearest = mapService.findNearestOpenBranch(MapService.DEFAULT_LAT, MapService.DEFAULT_LNG)
        assertNotNull(nearest)
        assertEquals("br_tdtu_q7", nearest!!.first.branchId)

        val route = mapService.buildWalkingRoute(MapService.DEFAULT_LAT, MapService.DEFAULT_LNG, nearest.first)
        assertTrue(route.distanceMeters > 0)
        assertTrue(route.estimatedMinutes >= 1)
        assertTrue(route.waypoints.size >= 4)
        assertTrue(route.instructions.isNotEmpty())
    }

    @Test
    fun navigation_filterByBranchAndAtm_returnsExpectedSubsets() {
        val branchOnly = mapService.findNearbyBranches(MapService.DEFAULT_LAT, MapService.DEFAULT_LNG, filterType = BranchType.BRANCH)
        val atmOnly = mapService.findNearbyBranches(MapService.DEFAULT_LAT, MapService.DEFAULT_LNG, filterType = BranchType.ATM)

        assertTrue(branchOnly.isNotEmpty())
        assertTrue(atmOnly.isNotEmpty())
        assertTrue(branchOnly.all { it.first.branchType == BranchType.BRANCH || it.first.branchType == BranchType.BOTH })
        assertTrue(atmOnly.all { it.first.branchType == BranchType.ATM || it.first.branchType == BranchType.BOTH })
        val nearestAtm = mapService.findNearestOpenBranch(MapService.DEFAULT_LAT, MapService.DEFAULT_LNG, BranchType.ATM)
        assertNotNull(nearestAtm)
        assertTrue(nearestAtm!!.first.branchType == BranchType.ATM || nearestAtm.first.branchType == BranchType.BOTH)
    }

    @Test
    fun chatbot_intentsAndDeepLinks_returnLiveBalancesAndActionLinks() {
        val elecReply = chatbotService.processUserInput("user_cust_01", "Tôi muốn thanh toán tiền điện", ChatInputType.TEXT)
        assertEquals(ChatSender.BOT, elecReply.sender)
        assertEquals("PAY_ELECTRICITY", elecReply.detectedIntent)
        assertEquals(ChatActionType.NAVIGATE, elecReply.actionType)
        assertEquals("app://utilities/electricity", elecReply.actionDestination)

        val mapReply = chatbotService.processUserInput("user_cust_01", "Tìm chi nhánh gần nhất", ChatInputType.QUICK_REPLY)
        assertEquals("FIND_NEAREST_BRANCH", mapReply.detectedIntent)
        assertEquals("app://navigation/branches", mapReply.actionDestination)
        assertTrue(mapReply.messageText.contains("PGD Nguyễn Hữu Thọ"))

        val balReply = chatbotService.processUserInput("user_cust_01", "Kiểm tra số dư và lãi suất", ChatInputType.TEXT)
        assertEquals("VIEW_ACCOUNTS", balReply.detectedIntent)
        assertEquals("app://accounts/manage", balReply.actionDestination)
        assertTrue(balReply.messageText.contains("50,000,000 VNĐ"))
    }

    @Test
    fun chatbot_disambiguatesDepositWithdrawTopupAndSavingRateIntents() {
        val depReply = chatbotService.processUserInput("user_cust_01", "Nạp tiền vào tài khoản", ChatInputType.TEXT)
        assertEquals("DEPOSIT_WITHDRAW", depReply.detectedIntent)
        assertEquals("app://transactions/deposit_withdraw", depReply.actionDestination)

        val wdrReply = chatbotService.processUserInput("user_cust_01", "Rút tiền ngay", ChatInputType.TEXT)
        assertEquals("DEPOSIT_WITHDRAW", wdrReply.detectedIntent)
        assertEquals("app://transactions/deposit_withdraw", wdrReply.actionDestination)

        val topupReply = chatbotService.processUserInput("user_cust_01", "Nạp tiền điện thoại Viettel", ChatInputType.TEXT)
        assertEquals("PHONE_TOPUP", topupReply.detectedIntent)
        assertEquals("app://utilities/phone_topup", topupReply.actionDestination)

        val rateReply = chatbotService.processUserInput("user_cust_01", "Lãi suất 12 tháng hiện tại", ChatInputType.TEXT)
        assertEquals("VIEW_ACCOUNTS", rateReply.detectedIntent)
        assertEquals("app://accounts/manage", rateReply.actionDestination)

        val txReply = chatbotService.processUserInput("user_cust_01", "Xem giao dịch tháng này", ChatInputType.QUICK_REPLY)
        assertEquals("VIEW_MONTHLY_TRANSACTIONS", txReply.detectedIntent)
        assertEquals("app://transactions/history", txReply.actionDestination)
    }

    @Test
    fun databaseStore_persistHydrateAndReset_preservesAll14TablesAndEkycAttempts() {
        val fakeStore = FakeBankingDatabaseStore()
        DemoSessionProvider.detachDatabase()
        DemoSessionProvider.resetDemoData()

        try {
            // Initial attach on empty DB snapshots all demo data into 14 tables
            DemoSessionProvider.attachDatabase(fakeStore)
            val initialCounts = fakeStore.getTableRowCounts()
            assertEquals(14, initialCounts.size)
            assertTrue(initialCounts["users"]!! >= 4)
            assertTrue(initialCounts["utility_services"]!! >= 7)
            assertTrue(initialCounts["bank_branches"]!! >= 6)

            // Perform mutations across Member 1, Member 2, and Member 3
            AuthService.updateCustomerProfile(
                userId = "user_cust_01",
                fullName = "Nguyễn Văn An DB",
                email = "an.db@demo.vn",
                phoneNumber = "0909888777"
            )
            DemoSessionProvider.accountService.updateSavingRate("RATE_12M", BigDecimal("7.5"), "user_officer_01")

            val ekyc = DemoSessionProvider.securityService.getLatestEkycForUser("user_cust_01")!!
            assertTrue(DemoSessionProvider.securityService.reviewEkyc(ekyc.ekycId, "user_officer_01", approved = false, reason = "Ảnh mờ"))
            DemoSessionProvider.securityService.submitEkyc(
                userId = "user_cust_01",
                idCard = "079099001234",
                docUrl = "demo://cccd_v2.jpg",
                faceUrl = "demo://face_v2.jpg",
                fullName = "Nguyễn Văn An DB"
            )

            val svc = DemoSessionProvider.utilityEngine.getServiceByType(UtilityServiceType.ELECTRICITY)!!
            val (order, tx) = DemoSessionProvider.utilityEngine.createUtilityOrderAndTransaction(
                userId = "user_cust_01",
                srcAccId = "acc_checking_01",
                serviceId = svc.serviceId,
                providerCustomerId = "PE010012345",
                amount = BigDecimal("845000"),
                metadataPayload = """{"serviceType":"ELECTRICITY"}""",
                description = "Thanh toán tiền điện EVN"
            )
            val challenge = DemoSessionProvider.securityService.requestOtp("user_cust_01", tx.transactionId)
            val otp = DemoSessionProvider.securityService.getDemoOtpForDisplay(challenge.challengeId)!!
            assertTrue(DemoSessionProvider.securityService.verifyOtp(challenge.challengeId, otp))
            DemoSessionProvider.transactionService.commitTransaction(tx.transactionId, challenge.challengeId, null)

            DemoSessionProvider.chatbotService.processUserInput("user_cust_01", "Kiểm tra số dư", ChatInputType.TEXT)

            // Re-hydrate from persisted store (simulates cold app restart)
            DemoSessionProvider.attachDatabase(fakeStore)

            assertEquals("Nguyễn Văn An DB", AuthService.getUserById("user_cust_01")?.fullName)
            assertEquals(
                "Nguyễn Văn An DB",
                DemoSessionProvider.accountRepository.getAccountById("acc_checking_01")?.ownerName
            )
            assertEquals(
                0,
                BigDecimal("7.5").compareTo(DemoSessionProvider.accountService.getSavingRateById("RATE_12M")!!.interestRate)
            )
            assertEquals(2, DemoSessionProvider.securityService.getEkycAttemptCount("user_cust_01"))
            val hydratedOrder = DemoSessionProvider.utilityEngine.getOrdersByUser("user_cust_01").first { it.orderId == order.orderId }
            assertEquals(UtilityOrderStatus.PAID, hydratedOrder.status)
            val session = DemoSessionProvider.chatbotService.getOrCreateSession("user_cust_01")
            assertTrue(DemoSessionProvider.chatbotService.getMessages(session.sessionId).size >= 3)
            assertTrue(fakeStore.getTableRowCounts()["otp_challenges"]!! >= 1)

            // Reset restores defaults across in-memory & persisted store
            DemoSessionProvider.resetDemoData()
            assertEquals("Nguyễn Văn An", AuthService.getUserById("user_cust_01")?.fullName)
            assertEquals(
                0,
                BigDecimal("6.5").compareTo(DemoSessionProvider.accountService.getSavingRateById("RATE_12M")!!.interestRate)
            )
        } finally {
            DemoSessionProvider.detachDatabase()
            DemoSessionProvider.resetDemoData()
        }
    }

    @Test
    fun bankServerApiClient_normalizesBaseUrlAndHealthEndpoint() {
        val original = com.example.bankingapp.common.network.BankServerApiClient.baseUrl
        try {
            assertEquals(
                "http://10.0.2.2:3030/v1",
                com.example.bankingapp.common.network.BankServerApiClient.DEFAULT_EMULATOR_BASE_URL
            )
            com.example.bankingapp.common.network.BankServerApiClient.setServerBaseUrl("http://192.168.18.35:3030/")
            assertEquals("http://192.168.18.35:3030/v1", com.example.bankingapp.common.network.BankServerApiClient.baseUrl)
            assertEquals("http://192.168.18.35:3030/health", com.example.bankingapp.common.network.BankServerApiClient.healthUrl())
        } finally {
            com.example.bankingapp.common.network.BankServerApiClient.setServerBaseUrl(original)
        }
    }

    private class FakeBankingDatabaseStore : BankingDatabaseStore {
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
        private val chatSessions = LinkedHashMap<String, ChatbotSession>()
        private val chatMessages = LinkedHashMap<String, ChatMessage>()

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

        override fun loadAllChatSessions(): List<ChatbotSession> = chatSessions.values.toList()
        override fun upsertChatSession(session: ChatbotSession) { chatSessions[session.sessionId] = session }

        override fun loadAllChatMessages(): List<ChatMessage> = chatMessages.values.toList()
        override fun upsertChatMessage(message: ChatMessage) { chatMessages[message.messageId] = message }
    }
}
