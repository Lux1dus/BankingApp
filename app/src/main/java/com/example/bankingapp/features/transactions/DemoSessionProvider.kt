package com.example.bankingapp.features.transactions

import com.example.bankingapp.common.db.BankingDatabaseStore
import com.example.bankingapp.common.model.AccountType
import com.example.bankingapp.common.model.Transaction
import com.example.bankingapp.common.model.TransactionStatus
import com.example.bankingapp.common.model.TransactionType
import com.example.bankingapp.features.chatbot.ChatbotService
import com.example.bankingapp.features.corebanking.AccountService
import com.example.bankingapp.features.corebanking.AuthService
import com.example.bankingapp.features.navigation.MapService
import com.example.bankingapp.features.security.AuditLog
import com.example.bankingapp.features.security.EkycStatus
import com.example.bankingapp.features.security.EkycVerification
import com.example.bankingapp.features.security.SecurityService
import com.example.bankingapp.features.utilities.UtilityEngine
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

    init {
        wireCallbacks()
        seedInitialDemoData()
    }

    private fun wireCallbacks() {
        AuthService.onUserSaved = { user ->
            if (!isHydrating) {
                dbStore?.upsertUser(user)
                accountRepository.updateOwnerNameForUser(user.userId, user.fullName)
            }
        }
        accountRepository.onAccountSaved = { acc ->
            if (!isHydrating) {
                dbStore?.upsertAccount(acc)
                if (acc.accountType == AccountType.SAVING) {
                    accountService.syncSavingProfitForAccount(acc.accountId, acc.balance)
                }
            }
        }
        accountService.onSavingRateSaved = { rate -> if (!isHydrating) dbStore?.upsertSavingRate(rate) }
        accountService.onSavingDetailSaved = { detail -> if (!isHydrating) dbStore?.upsertSavingDetail(detail) }
        accountService.onMortgageDetailSaved = { detail -> if (!isHydrating) dbStore?.upsertMortgageDetail(detail) }
        securityService.onEkycSaved = { ekyc -> if (!isHydrating) dbStore?.upsertEkyc(ekyc) }
        securityService.onOtpSaved = { otp -> if (!isHydrating) dbStore?.upsertOtpChallenge(otp) }
        securityService.onAuditLogSaved = { log -> if (!isHydrating) dbStore?.upsertAuditLog(log) }
        transactionService.onTransactionSaved = { tx -> if (!isHydrating) dbStore?.upsertTransaction(tx) }
        transactionService.onTerminalStatusChanged = { tx ->
            utilityEngine.syncOrderStatusForTransaction(tx.transactionId, tx.status)
        }
        utilityEngine.onServiceSaved = { svc -> if (!isHydrating) dbStore?.upsertUtilityService(svc) }
        utilityEngine.onOrderSaved = { order -> if (!isHydrating) dbStore?.upsertUtilityOrder(order) }
        chatbotService.onSessionSaved = { session -> if (!isHydrating) dbStore?.upsertChatSession(session) }
        chatbotService.onMessageSaved = { msg -> if (!isHydrating) dbStore?.upsertChatMessage(msg) }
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
}
