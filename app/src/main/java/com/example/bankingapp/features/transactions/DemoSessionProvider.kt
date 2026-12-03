package com.example.bankingapp.features.transactions

import com.example.bankingapp.common.db.BankingDatabaseStore
import com.example.bankingapp.common.model.AccountType
import com.example.bankingapp.common.model.BankAccount
import com.example.bankingapp.common.model.Transaction
import com.example.bankingapp.common.model.TransactionStatus
import com.example.bankingapp.common.model.TransactionType
import com.example.bankingapp.common.model.User
import com.example.bankingapp.common.network.BankServerApiClient
import com.example.bankingapp.features.chatbot.ChatMessage
import com.example.bankingapp.features.chatbot.ChatbotService
import com.example.bankingapp.features.chatbot.ChatbotSession
import com.example.bankingapp.features.corebanking.AccountService
import com.example.bankingapp.features.corebanking.AuthService
import com.example.bankingapp.features.corebanking.MortgageDetail
import com.example.bankingapp.features.corebanking.SavingDetail
import com.example.bankingapp.features.corebanking.SavingRate
import com.example.bankingapp.features.navigation.BankBranch
import com.example.bankingapp.features.navigation.MapService
import com.example.bankingapp.features.security.AuditLog
import com.example.bankingapp.features.security.EkycStatus
import com.example.bankingapp.features.security.EkycVerification
import com.example.bankingapp.features.security.OtpChallenge
import com.example.bankingapp.features.security.SecurityService
import com.example.bankingapp.features.utilities.UtilityEngine
import com.example.bankingapp.features.utilities.UtilityOrder
import com.example.bankingapp.features.utilities.UtilityServiceItem
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal

/**
 * Singleton state holder enabling Member 1, Member 2, and Member 3 screens
 * to share consistent accounts, security records, transactions, utilities, map branches,
 * chatbot history, and optional write-through SQLite persistence.
 */
object DemoSessionProvider {

    const val CURRENT_CUSTOMER_ID = "user_cust_01"
    const val CURRENT_OFFICER_ID = "user_officer_01"

    fun activeCustomerId(): String {
        return AuthService.currentUser?.takeIf { !it.isOfficer() }?.userId ?: CURRENT_CUSTOMER_ID
    }

    fun activeOfficerId(): String {
        return AuthService.currentUser?.takeIf { it.isOfficer() }?.userId ?: CURRENT_OFFICER_ID
    }

    val accountRepository: MockAccountRepository = MockAccountRepository()
    val securityService: SecurityService = SecurityService()
    val accountService: AccountService = AccountService(accountRepository, securityService)
    val transactionService: TransactionService = TransactionService(accountRepository, securityService)
    val utilityEngine: UtilityEngine = UtilityEngine(transactionService, securityService)
    val mapService: MapService = MapService()
    val chatbotService: ChatbotService = ChatbotService(
        accountRepository = accountRepository,
        accountService = accountService,
        transactionRepository = transactionService,
        securityService = securityService,
        mapService = mapService
    )

    @Volatile
    var dbStore: BankingDatabaseStore? = null
        private set

    @Volatile
    private var isHydrating = false

    @Volatile
    private var remoteSyncEnabled = false

    fun enableRemoteSync(enabled: Boolean) {
        remoteSyncEnabled = enabled
    }

    private inline fun syncRemoteIfEnabled(entity: String, buildJson: () -> JSONObject) {
        if (remoteSyncEnabled && !isHydrating) {
            BankServerApiClient.syncRecordAsync(entity, buildJson())
        }
    }

    init {
        wireCallbacks()
        seedInitialDemoData()
    }

    private fun wireCallbacks() {
        AuthService.onUserSaved = { user ->
            if (!isHydrating) {
                dbStore?.upsertUser(user)
                syncRemoteIfEnabled("user") { userToJson(user) }
                accountRepository.updateOwnerNameForUser(user.userId, user.fullName)
                securityService.syncUserFullName(user.userId, user.fullName)
            }
        }
        accountRepository.onAccountSaved = { acc ->
            if (!isHydrating) {
                dbStore?.upsertAccount(acc)
                syncRemoteIfEnabled("account") { accountToJson(acc) }
                if (acc.accountType == AccountType.SAVING) {
                    accountService.syncSavingProfitForAccount(acc.accountId, acc.balance)
                }
            }
        }
        accountService.onSavingRateSaved = { rate ->
            if (!isHydrating) {
                dbStore?.upsertSavingRate(rate)
                syncRemoteIfEnabled("saving_rate") { savingRateToJson(rate) }
            }
        }
        accountService.onSavingDetailSaved = { detail ->
            if (!isHydrating) {
                dbStore?.upsertSavingDetail(detail)
                syncRemoteIfEnabled("saving_detail") { savingDetailToJson(detail) }
            }
        }
        accountService.onMortgageDetailSaved = { detail ->
            if (!isHydrating) {
                dbStore?.upsertMortgageDetail(detail)
                syncRemoteIfEnabled("mortgage_detail") { mortgageDetailToJson(detail) }
            }
        }
        securityService.onEkycSaved = { ekyc ->
            if (!isHydrating) {
                dbStore?.upsertEkyc(ekyc)
                syncRemoteIfEnabled("ekyc") { ekycToJson(ekyc) }
            }
        }
        securityService.onEkycApproved = { ekyc ->
            if (!isHydrating && ekyc.fullName.isNotBlank()) {
                val user = AuthService.getUserById(ekyc.userId)
                if (user != null && user.fullName != ekyc.fullName.trim()) {
                    AuthService.updateCustomerProfile(
                        userId = user.userId,
                        fullName = ekyc.fullName.trim(),
                        email = user.email,
                        phoneNumber = user.phoneNumber
                    )
                }
            }
        }
        securityService.onOtpSaved = { otp ->
            if (!isHydrating) {
                dbStore?.upsertOtpChallenge(otp)
                syncRemoteIfEnabled("otp_challenge") { otpToJson(otp) }
            }
        }
        securityService.onAuditLogSaved = { log ->
            if (!isHydrating) {
                dbStore?.upsertAuditLog(log)
                syncRemoteIfEnabled("audit_log") { auditLogToJson(log) }
            }
        }
        transactionService.onTransactionSaved = { tx ->
            if (!isHydrating) {
                dbStore?.upsertTransaction(tx)
                syncRemoteIfEnabled("transaction") { transactionToJson(tx) }
            }
        }
        transactionService.onTerminalStatusChanged = { tx ->
            utilityEngine.syncOrderStatusForTransaction(tx.transactionId, tx.status)
        }
        utilityEngine.onServiceSaved = { svc ->
            if (!isHydrating) {
                dbStore?.upsertUtilityService(svc)
                syncRemoteIfEnabled("utility_service") { utilityServiceToJson(svc) }
            }
        }
        utilityEngine.onOrderSaved = { order ->
            if (!isHydrating) {
                dbStore?.upsertUtilityOrder(order)
                syncRemoteIfEnabled("utility_order") { utilityOrderToJson(order) }
            }
        }
        chatbotService.onSessionSaved = { session ->
            if (!isHydrating) {
                dbStore?.upsertChatSession(session)
                syncRemoteIfEnabled("chat_session") { chatSessionToJson(session) }
            }
        }
        chatbotService.onMessageSaved = { msg ->
            if (!isHydrating) {
                dbStore?.upsertChatMessage(msg)
                syncRemoteIfEnabled("chat_message") { chatMessageToJson(msg) }
            }
        }
    }

    @Synchronized
    fun attachDatabase(store: BankingDatabaseStore) {
        dbStore = store
        if (store.isEmpty()) {
            persistFullSnapshotToDb(store)
        } else {
            hydrateFromDb(store)
        }
    }

    @Synchronized
    fun detachDatabase() {
        dbStore = null
    }

    private fun hydrateFromDb(store: BankingDatabaseStore) {
        isHydrating = true
        try {
            val users = store.loadAllUsers()
            if (users.isNotEmpty()) {
                AuthService.clearAndLoadUsers(users)
            }

            accountRepository.clearAccountsOnly()
            store.loadAllAccounts().forEach { accountRepository.seedAccount(it) }

            accountService.clearAllOnly()
            store.loadAllSavingRates().forEach { accountService.seedSavingRate(it) }
            store.loadAllSavingDetails().forEach { accountService.seedSavingDetail(it) }
            store.loadAllMortgageDetails().forEach { accountService.seedMortgageDetail(it) }

            securityService.clearAll()
            store.loadAllEkyc().forEach { securityService.seedEkyc(it) }
            store.loadAllAuditLogs().forEach { securityService.seedAuditLog(it) }
            securityService.rebuildEkycAttemptCountsFromAuditLogs()

            transactionService.clearAll()
            store.loadAllTransactions().forEach { transactionService.seedTransaction(it) }

            val dbServices = store.loadAllUtilityServices()
            if (dbServices.isNotEmpty()) {
                utilityEngine.clearAllOnly()
                dbServices.forEach { utilityEngine.seedService(it) }
            } else {
                utilityEngine.clearAndSeedDefaults()
            }
            store.loadAllUtilityOrders().forEach { utilityEngine.seedOrder(it) }

            val dbBranches = store.loadAllBranches()
            if (dbBranches.isNotEmpty()) {
                mapService.clearAllOnly()
                dbBranches.forEach { mapService.seedBranch(it) }
            }

            chatbotService.clearAll()
            store.loadAllChatSessions().forEach { chatbotService.seedSession(it) }
            store.loadAllChatMessages().forEach { chatbotService.seedMessage(it) }
        } finally {
            isHydrating = false
        }
    }

    private fun persistFullSnapshotToDb(store: BankingDatabaseStore) {
        AuthService.getAllUsers().forEach { store.upsertUser(it) }
        accountRepository.getAllAccounts().forEach { store.upsertAccount(it) }
        accountService.getAllSavingRates().forEach { store.upsertSavingRate(it) }
        accountService.getAllSavingDetails().forEach { store.upsertSavingDetail(it) }
        accountService.getAllMortgageDetails().forEach { store.upsertMortgageDetail(it) }
        securityService.getAllEkycList().forEach { store.upsertEkyc(it) }
        securityService.getAuditLogs().forEach { store.upsertAuditLog(it) }
        transactionService.getAllTransactions().forEach { store.upsertTransaction(it) }
        utilityEngine.getAllServices().forEach { store.upsertUtilityService(it) }
        utilityEngine.getAllOrders().forEach { store.upsertUtilityOrder(it) }
        mapService.getAllBranches().forEach { store.upsertBankBranch(it) }
        chatbotService.getAllSessions().forEach { store.upsertChatSession(it) }
        chatbotService.getAllMessages().forEach { store.upsertChatMessage(it) }
    }

    fun getDbSummaryText(): String {
        val store = dbStore ?: return "In-Memory Demo Mode"
        val counts = store.getTableRowCounts()
        val totalRows = counts.values.sum()
        return "SQLite ${counts.size} bảng: Đã kết nối ($totalRows bản ghi)"
    }

    @Synchronized
    fun resetDemoData() {
        isHydrating = true
        try {
            AuthService.resetDefaultUsers()
            accountRepository.resetDemoAccounts()
            securityService.clearAll()
            accountService.resetCoreBankingData()
            transactionService.clearAll()
            utilityEngine.clearAndSeedDefaults()
            mapService.clearAndSeedDefaults()
            chatbotService.clearAll()
            seedInitialDemoData()
        } finally {
            isHydrating = false
        }
        dbStore?.let { store ->
            store.clearAllTables()
            persistFullSnapshotToDb(store)
        }
    }

    private fun seedInitialDemoData() {
        val now = System.currentTimeMillis()

        // Pre-seed 2 eKYC submissions for Customer & Officer Review demo
        securityService.seedEkyc(
            EkycVerification(
                ekycId = "EKYC-DEMO0001",
                userId = CURRENT_CUSTOMER_ID,
                idCardNumber = "079099001234",
                documentPhotoUrl = "demo://cccd_nguyen_van_an.jpg",
                facePhotoUrl = "demo://selfie_nguyen_van_an.jpg",
                status = EkycStatus.PENDING,
                createdAt = now - 3_600_000L,
                updatedAt = now - 3_600_000L,
                fullName = "Nguyễn Văn An",
                dateOfBirth = "15/08/1999",
                address = "19 Nguyễn Hữu Thọ, Quận 7, TP.HCM"
            )
        )
        securityService.seedEkyc(
            EkycVerification(
                ekycId = "EKYC-DEMO0002",
                userId = "user_cust_02",
                idCardNumber = "079200005678",
                documentPhotoUrl = "demo://cccd_tran_thi_binh.jpg",
                facePhotoUrl = "demo://selfie_tran_thi_binh.jpg",
                status = EkycStatus.PENDING,
                createdAt = now - 7_200_000L,
                updatedAt = now - 7_200_000L,
                fullName = "Trần Thị Bình",
                dateOfBirth = "20/11/2000",
                address = "45 Lê Lợi, Quận 1, TP.HCM"
            )
        )
        securityService.seedAuditLog(
            AuditLog(
                logId = "LOG-SEED-EKYC-01",
                actorId = CURRENT_CUSTOMER_ID,
                action = "EKYC_SUBMITTED",
                entityName = "ekyc_verifications",
                entityId = "EKYC-DEMO0001",
                status = "PENDING",
                details = "Khách hàng gửi hồ sơ eKYC lần #1 (CCCD: ****1234)",
                timestamp = now - 3_600_000L
            )
        )
        securityService.seedAuditLog(
            AuditLog(
                logId = "LOG-SEED-EKYC-02",
                actorId = "user_cust_02",
                action = "EKYC_SUBMITTED",
                entityName = "ekyc_verifications",
                entityId = "EKYC-DEMO0002",
                status = "PENDING",
                details = "Khách hàng gửi hồ sơ eKYC lần #1 (CCCD: ****5678)",
                timestamp = now - 7_200_000L
            )
        )

        // Pre-seed 3 sample historical transactions
        transactionService.seedTransaction(
            Transaction(
                transactionId = "DEP-SEED1001",
                userId = CURRENT_CUSTOMER_ID,
                transactionType = TransactionType.DEPOSIT,
                targetAccountId = "acc_checking_01",
                targetAccountNumber = "1001000123456",
                receiverName = "Nguyễn Văn An",
                amount = BigDecimal("10000000"),
                description = "Nạp tiền khởi tạo tài khoản qua VNPay Sandbox",
                status = TransactionStatus.COMPLETED,
                isHighValue = true,
                is2faVerified = true,
                isBiometricVerified = true,
                createdAt = now - 86_400_000L,
                completedAt = now - 86_390_000L
            )
        )
        transactionService.seedTransaction(
            Transaction(
                transactionId = "TRF-SEED1002",
                userId = CURRENT_CUSTOMER_ID,
                transactionType = TransactionType.INTERNAL_TRANSFER,
                sourceAccountId = "acc_checking_01",
                targetAccountId = "acc_checking_02",
                targetAccountNumber = "1001000999888",
                receiverName = "Trần Thị Bình",
                amount = BigDecimal("2500000"),
                description = "Thanh toán tiền ăn trưa nhóm",
                status = TransactionStatus.COMPLETED,
                isHighValue = false,
                is2faVerified = true,
                isBiometricVerified = false,
                createdAt = now - 43_200_000L,
                completedAt = now - 43_190_000L
            )
        )
        transactionService.seedTransaction(
            Transaction(
                transactionId = "EXT-SEED1003",
                userId = CURRENT_CUSTOMER_ID,
                transactionType = TransactionType.EXTERNAL_TRANSFER,
                sourceAccountId = "acc_checking_01",
                targetAccountNumber = "0071001234567",
                targetBankCode = "VCB",
                receiverName = "PHAM MINH TUAN",
                amount = BigDecimal("1500000"),
                description = "Chuyển tiền liên ngân hàng Vietcombank",
                status = TransactionStatus.COMPLETED,
                isHighValue = false,
                is2faVerified = true,
                isBiometricVerified = false,
                createdAt = now - 14_400_000L,
                completedAt = now - 14_390_000L
            )
        )

        securityService.logEvent(
            actorId = "SYSTEM",
            action = "DEMO_ENVIRONMENT_READY",
            entity = "member2_module",
            entityId = "INIT",
            status = "ACTIVE",
            details = "Khởi tạo dữ liệu đầy đủ 14 bảng (Core Banking, Security, Transactions, Utilities, Navigation, Chatbot)"
        )
    }

    /**
     * Đẩy toàn bộ 14 bảng từ SQLite cache hiện tại lên BankServer (SQL Server 2022)
     * theo đúng thứ tự khóa ngoại (cha -> con).
     */
    fun syncFullSnapshotToServerAsync() {
        if (!remoteSyncEnabled) return
        val snapshot = JSONObject().apply {
            put("users", JSONArray().apply { AuthService.getAllUsers().forEach { put(userToJson(it)) } })
            put("accounts", JSONArray().apply { accountRepository.getAllAccounts().forEach { put(accountToJson(it)) } })
            put("savingRates", JSONArray().apply { accountService.getAllSavingRates().forEach { put(savingRateToJson(it)) } })
            put("savingDetails", JSONArray().apply { accountService.getAllSavingDetails().forEach { put(savingDetailToJson(it)) } })
            put("mortgageDetails", JSONArray().apply { accountService.getAllMortgageDetails().forEach { put(mortgageDetailToJson(it)) } })
            put("ekycList", JSONArray().apply { securityService.getAllEkycList().forEach { put(ekycToJson(it)) } })
            put("auditLogs", JSONArray().apply { securityService.getAuditLogs().forEach { put(auditLogToJson(it)) } })
            put("transactions", JSONArray().apply { transactionService.getAllTransactions().forEach { put(transactionToJson(it)) } })
            put("utilityServices", JSONArray().apply { utilityEngine.getAllServices().forEach { put(utilityServiceToJson(it)) } })
            put("utilityOrders", JSONArray().apply { utilityEngine.getAllOrders().forEach { put(utilityOrderToJson(it)) } })
            put("branches", JSONArray().apply { mapService.getAllBranches().forEach { put(branchToJson(it)) } })
            put("chatSessions", JSONArray().apply { chatbotService.getAllSessions().forEach { put(chatSessionToJson(it)) } })
            put("chatMessages", JSONArray().apply { chatbotService.getAllMessages().forEach { put(chatMessageToJson(it)) } })
        }
        BankServerApiClient.syncSnapshotAsync(snapshot)
    }

    private fun userToJson(u: User) = JSONObject().apply {
        put("userId", u.userId)
        put("username", u.username)
        put("passwordHash", u.passwordHash)
        put("fullName", u.fullName)
        put("email", u.email)
        put("phoneNumber", u.phoneNumber)
        put("role", u.role.name)
        put("status", u.status.name)
        put("createdAt", u.createdAt)
    }

    private fun accountToJson(a: BankAccount) = JSONObject().apply {
        put("accountId", a.accountId)
        put("accountNumber", a.accountNumber)
        put("userId", a.userId)
        put("accountType", a.accountType.name)
        put("balance", a.balance.toDouble())
        put("currency", a.currency)
        put("status", a.status.name)
        put("createdAt", a.createdAt)
    }

    private fun savingRateToJson(r: SavingRate) = JSONObject().apply {
        put("rateId", r.rateId)
        put("termMonths", r.termMonths)
        put("interestRate", r.interestRate.toDouble())
        put("updatedByOfficerId", r.updatedByOfficerId)
        put("updatedAt", r.updatedAt)
    }

    private fun savingDetailToJson(d: SavingDetail) = JSONObject().apply {
        put("accountId", d.accountId)
        put("rateId", d.rateId)
        put("initialDeposit", d.initialDeposit.toDouble())
        put("startDate", d.startDate)
        put("maturityDate", d.maturityDate)
        put("monthlyProfit", d.monthlyProfit.toDouble())
        put("autoRenew", d.autoRenew)
    }

    private fun mortgageDetailToJson(m: MortgageDetail) = JSONObject().apply {
        put("accountId", m.accountId)
        put("totalLoan", m.totalLoan.toDouble())
        put("remainingDebt", m.remainingDebt.toDouble())
        put("interestRate", m.interestRate.toDouble())
        put("paymentFrequency", m.paymentFrequency.name)
        put("paymentAmount", m.paymentAmount.toDouble())
        put("nextDueDate", m.nextDueDate)
    }

    private fun ekycToJson(e: EkycVerification) = JSONObject().apply {
        put("ekycId", e.ekycId)
        put("userId", e.userId)
        put("idCardNumber", e.idCardNumber)
        put("documentPhotoUrl", e.documentPhotoUrl)
        put("facePhotoUrl", e.facePhotoUrl)
        put("status", e.status.name)
        put("reviewedBy", e.reviewedBy)
        put("reviewedAt", e.reviewedAt)
        put("rejectionReason", e.rejectionReason)
        put("createdAt", e.createdAt)
        put("updatedAt", e.updatedAt)
    }

    private fun otpToJson(o: OtpChallenge) = JSONObject().apply {
        put("challengeId", o.challengeId)
        put("transactionId", o.transactionId)
        put("userId", o.userId)
        put("otpHash", o.otpHash)
        put("channel", o.channel.name)
        put("attemptsCount", o.attemptsCount)
        put("maxAttempts", o.maxAttempts)
        put("isUsed", o.isUsed)
        put("expiresAt", o.expiresAt)
        put("status", o.status.name)
        put("createdAt", o.createdAt)
    }

    private fun auditLogToJson(l: AuditLog) = JSONObject().apply {
        put("logId", l.logId)
        put("actorId", l.actorId)
        put("action", l.action)
        put("entityName", l.entityName)
        put("entityId", l.entityId)
        put("status", l.status)
        put("details", l.details)
        put("ipAddress", l.ipAddress)
        put("timestamp", l.timestamp)
    }

    private fun transactionToJson(t: Transaction) = JSONObject().apply {
        put("transactionId", t.transactionId)
        put("userId", t.userId)
        put("transactionType", t.transactionType.name)
        put("sourceAccountId", t.sourceAccountId)
        put("targetAccountId", t.targetAccountId)
        put("targetAccountNumber", t.targetAccountNumber)
        put("targetBankCode", t.targetBankCode)
        put("receiverName", t.receiverName)
        put("amount", t.amount.toDouble())
        put("currency", t.currency)
        put("description", t.description)
        put("status", t.status.name)
        put("isHighValue", t.isHighValue)
        put("is2faVerified", t.is2faVerified)
        put("isBiometricVerified", t.isBiometricVerified)
        put("createdAt", t.createdAt)
        put("completedAt", t.completedAt)
    }

    private fun utilityServiceToJson(s: UtilityServiceItem) = JSONObject().apply {
        put("serviceId", s.serviceId)
        put("providerCode", s.providerCode)
        put("serviceName", s.serviceName)
        put("serviceType", s.serviceType.name)
        put("aggregatorGateway", s.aggregatorGateway)
        put("status", s.status.name)
        put("createdAt", s.createdAt)
    }

    private fun utilityOrderToJson(o: UtilityOrder) = JSONObject().apply {
        put("orderId", o.orderId)
        put("userId", o.userId)
        put("serviceId", o.serviceId)
        put("transactionId", o.transactionId)
        put("providerCustomerId", o.providerCustomerId)
        put("totalAmount", o.totalAmount.toDouble())
        put("metadataPayload", o.metadataPayload)
        put("status", o.status.name)
        put("holdExpiresAt", o.holdExpiresAt)
        put("createdAt", o.createdAt)
    }

    private fun branchToJson(b: BankBranch) = JSONObject().apply {
        put("branchId", b.branchId)
        put("name", b.name)
        put("branchType", b.branchType.name)
        put("address", b.address)
        put("latitude", b.latitude)
        put("longitude", b.longitude)
        put("openingHours", b.openingHours)
        put("status", b.status)
    }

    private fun chatSessionToJson(s: ChatbotSession) = JSONObject().apply {
        put("sessionId", s.sessionId)
        put("userId", s.userId)
        put("status", s.status)
        put("startedAt", s.startedAt)
        put("endedAt", s.endedAt)
    }

    private fun chatMessageToJson(m: ChatMessage) = JSONObject().apply {
        put("messageId", m.messageId)
        put("sessionId", m.sessionId)
        put("sender", m.sender.name)
        put("inputType", m.inputType.name)
        put("messageText", m.messageText)
        put("detectedIntent", m.detectedIntent)
        put("extractedEntitiesJson", m.extractedEntitiesJson)
        put("actionType", m.actionType.name)
        put("actionDestination", m.actionDestination)
        put("actionParamsJson", m.actionParamsJson)
        put("createdAt", m.createdAt)
    }
}
