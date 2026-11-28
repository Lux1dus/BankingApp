package com.example.bankingapp.common.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.bankingapp.common.model.AccountStatus
import com.example.bankingapp.common.model.AccountType
import com.example.bankingapp.common.model.BankAccount
import com.example.bankingapp.common.model.Transaction
import com.example.bankingapp.common.model.TransactionStatus
import com.example.bankingapp.common.model.TransactionType
import com.example.bankingapp.common.model.User
import com.example.bankingapp.common.model.UserRole
import com.example.bankingapp.common.model.UserStatus
import com.example.bankingapp.features.chatbot.ChatActionType
import com.example.bankingapp.features.chatbot.ChatInputType
import com.example.bankingapp.features.chatbot.ChatMessage
import com.example.bankingapp.features.chatbot.ChatSender
import com.example.bankingapp.features.chatbot.ChatbotSession
import com.example.bankingapp.features.corebanking.MortgageDetail
import com.example.bankingapp.features.corebanking.PaymentFrequency
import com.example.bankingapp.features.corebanking.SavingDetail
import com.example.bankingapp.features.corebanking.SavingRate
import com.example.bankingapp.features.navigation.BankBranch
import com.example.bankingapp.features.navigation.BranchStatus
import com.example.bankingapp.features.navigation.BranchType
import com.example.bankingapp.features.security.AuditLog
import com.example.bankingapp.features.security.EkycStatus
import com.example.bankingapp.features.security.EkycVerification
import com.example.bankingapp.features.security.OtpChallenge
import com.example.bankingapp.features.utilities.ServiceStatus
import com.example.bankingapp.features.utilities.UtilityOrder
import com.example.bankingapp.features.utilities.UtilityOrderStatus
import com.example.bankingapp.features.utilities.UtilityServiceItem
import com.example.bankingapp.features.utilities.UtilityServiceType
import java.math.BigDecimal

/**
 * On-device SQLite implementation of all 14 tables defined in `ERD_Unified.drawio`.
 */
class BankingDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION),
    BankingDatabaseStore {

    companion object {
        private const val DB_NAME = "banking_app.db"
        private const val DB_VERSION = 2

        private val ALL_TABLES = listOf(
            "users",
            "accounts",
            "saving_rates",
            "saving_details",
            "mortgage_details",
            "ekyc_verifications",
            "security_audit_logs",
            "transactions",
            "otp_challenges",
            "utility_services",
            "utility_orders",
            "bank_branches",
            "chatbot_sessions",
            "chat_messages"
        )
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE users (
                user_id TEXT PRIMARY KEY,
                username TEXT UNIQUE NOT NULL,
                password_hash TEXT NOT NULL,
                full_name TEXT NOT NULL,
                email TEXT NOT NULL,
                phone_number TEXT NOT NULL,
                role TEXT NOT NULL,
                status TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE accounts (
                account_id TEXT PRIMARY KEY,
                account_number TEXT UNIQUE NOT NULL,
                user_id TEXT NOT NULL,
                account_type TEXT NOT NULL,
                balance TEXT NOT NULL,
                currency TEXT NOT NULL,
                status TEXT NOT NULL,
                owner_name TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                FOREIGN KEY(user_id) REFERENCES users(user_id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE saving_rates (
                rate_id TEXT PRIMARY KEY,
                term_months INTEGER NOT NULL,
                interest_rate TEXT NOT NULL,
                updated_by_officer_id TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE saving_details (
                account_id TEXT PRIMARY KEY,
                rate_id TEXT NOT NULL,
                initial_deposit TEXT NOT NULL,
                start_date INTEGER NOT NULL,
                maturity_date INTEGER NOT NULL,
                monthly_profit TEXT NOT NULL,
                auto_renew INTEGER NOT NULL,
                FOREIGN KEY(account_id) REFERENCES accounts(account_id) ON DELETE CASCADE,
                FOREIGN KEY(rate_id) REFERENCES saving_rates(rate_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE mortgage_details (
                account_id TEXT PRIMARY KEY,
                total_loan TEXT NOT NULL,
                remaining_debt TEXT NOT NULL,
                interest_rate TEXT NOT NULL,
                payment_frequency TEXT NOT NULL,
                payment_amount TEXT NOT NULL,
                next_due_date INTEGER NOT NULL,
                term_months INTEGER NOT NULL,
                FOREIGN KEY(account_id) REFERENCES accounts(account_id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE ekyc_verifications (
                ekyc_id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                id_card_number TEXT NOT NULL,
                document_photo_url TEXT NOT NULL,
                face_photo_url TEXT NOT NULL,
                status TEXT NOT NULL,
                reviewed_by TEXT,
                reviewed_at INTEGER,
                rejection_reason TEXT,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                full_name TEXT NOT NULL,
                date_of_birth TEXT NOT NULL,
                address TEXT NOT NULL,
                FOREIGN KEY(user_id) REFERENCES users(user_id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE security_audit_logs (
                log_id TEXT PRIMARY KEY,
                actor_id TEXT NOT NULL,
                action TEXT NOT NULL,
                entity_name TEXT NOT NULL,
                entity_id TEXT NOT NULL,
                status TEXT NOT NULL,
                details TEXT NOT NULL,
                ip_address TEXT,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE transactions (
                transaction_id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                transaction_type TEXT NOT NULL,
                source_account_id TEXT,
                target_account_id TEXT,
                target_account_number TEXT,
                target_bank_code TEXT,
                receiver_name TEXT,
                amount TEXT NOT NULL,
                currency TEXT NOT NULL,
                description TEXT NOT NULL,
                status TEXT NOT NULL,
                is_high_value INTEGER NOT NULL,
                is_2fa_verified INTEGER NOT NULL,
                is_biometric_verified INTEGER NOT NULL,
                created_at INTEGER NOT NULL,
                completed_at INTEGER,
                FOREIGN KEY(user_id) REFERENCES users(user_id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE otp_challenges (
                challenge_id TEXT PRIMARY KEY,
                transaction_id TEXT NOT NULL,
                user_id TEXT NOT NULL,
                otp_hash TEXT NOT NULL,
                channel TEXT NOT NULL,
                attempts_count INTEGER NOT NULL,
                max_attempts INTEGER NOT NULL,
                is_used INTEGER NOT NULL,
                expires_at INTEGER NOT NULL,
                status TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                FOREIGN KEY(transaction_id) REFERENCES transactions(transaction_id) ON DELETE CASCADE,
                FOREIGN KEY(user_id) REFERENCES users(user_id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE utility_services (
                service_id TEXT PRIMARY KEY,
                provider_code TEXT UNIQUE NOT NULL,
                service_name TEXT NOT NULL,
                service_type TEXT NOT NULL,
                aggregator_gateway TEXT NOT NULL,
                status TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE utility_orders (
                order_id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                service_id TEXT NOT NULL,
                transaction_id TEXT,
                provider_customer_id TEXT NOT NULL,
                total_amount TEXT NOT NULL,
                metadata_payload TEXT NOT NULL,
                status TEXT NOT NULL,
                hold_expires_at INTEGER,
                created_at INTEGER NOT NULL,
                FOREIGN KEY(user_id) REFERENCES users(user_id) ON DELETE CASCADE,
                FOREIGN KEY(service_id) REFERENCES utility_services(service_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE bank_branches (
                branch_id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                branch_type TEXT NOT NULL,
                address TEXT NOT NULL,
                latitude REAL NOT NULL,
                longitude REAL NOT NULL,
                opening_hours TEXT NOT NULL,
                status TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE chatbot_sessions (
                session_id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                status TEXT NOT NULL,
                started_at INTEGER NOT NULL,
                ended_at INTEGER,
                FOREIGN KEY(user_id) REFERENCES users(user_id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE chat_messages (
                message_id TEXT PRIMARY KEY,
                session_id TEXT NOT NULL,
                sender TEXT NOT NULL,
                input_type TEXT NOT NULL,
                message_text TEXT NOT NULL,
                detected_intent TEXT,
                extracted_entities_json TEXT,
                action_type TEXT NOT NULL,
                action_destination TEXT,
                action_params_json TEXT,
                created_at INTEGER NOT NULL,
                FOREIGN KEY(session_id) REFERENCES chatbot_sessions(session_id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        ALL_TABLES.asReversed().forEach { db.execSQL("DROP TABLE IF EXISTS $it") }
        onCreate(db)
    }

    @Synchronized
    override fun isEmpty(): Boolean {
        val db = readableDatabase
        db.rawQuery("SELECT COUNT(*) FROM users", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) == 0 else true
        }
    }

    @Synchronized
    override fun clearAllTables() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            ALL_TABLES.asReversed().forEach { db.delete(it, null, null) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    override fun getTableRowCounts(): Map<String, Int> {
        val db = readableDatabase
        val result = LinkedHashMap<String, Int>()
        ALL_TABLES.forEach { table ->
            db.rawQuery("SELECT COUNT(*) FROM $table", null).use { cursor ->
                result[table] = if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
        }
        return result
    }

    override fun loadAllUsers(): List<User> = queryList("SELECT * FROM users ORDER BY created_at ASC") { c ->
        User(
            userId = c.str("user_id"),
            username = c.str("username"),
            passwordHash = c.str("password_hash"),
            fullName = c.str("full_name"),
            email = c.str("email"),
            phoneNumber = c.str("phone_number"),
            role = UserRole.valueOf(c.str("role")),
            status = UserStatus.valueOf(c.str("status")),
            createdAt = c.lng("created_at")
        )
    }

    @Synchronized
    override fun upsertUser(user: User) {
        val cv = ContentValues().apply {
            put("user_id", user.userId)
            put("username", user.username)
            put("password_hash", user.passwordHash)
            put("full_name", user.fullName)
            put("email", user.email)
            put("phone_number", user.phoneNumber)
            put("role", user.role.name)
            put("status", user.status.name)
            put("created_at", user.createdAt)
        }
        writableDatabase.insertWithOnConflict("users", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun loadAllAccounts(): List<BankAccount> = queryList("SELECT * FROM accounts ORDER BY created_at ASC") { c ->
        BankAccount(
            accountId = c.str("account_id"),
            accountNumber = c.str("account_number"),
            userId = c.str("user_id"),
            accountType = AccountType.valueOf(c.str("account_type")),
            balance = BigDecimal(c.str("balance")),
            currency = c.str("currency"),
            status = AccountStatus.valueOf(c.str("status")),
            ownerName = c.str("owner_name"),
            createdAt = c.lng("created_at")
        )
    }

    @Synchronized
    override fun upsertAccount(account: BankAccount) {
        val cv = ContentValues().apply {
            put("account_id", account.accountId)
            put("account_number", account.accountNumber)
            put("user_id", account.userId)
            put("account_type", account.accountType.name)
            put("balance", account.balance.toPlainString())
            put("currency", account.currency)
            put("status", account.status.name)
            put("owner_name", account.ownerName)
            put("created_at", account.createdAt)
        }
        writableDatabase.insertWithOnConflict("accounts", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun loadAllSavingRates(): List<SavingRate> = queryList("SELECT * FROM saving_rates ORDER BY term_months ASC") { c ->
        SavingRate(
            rateId = c.str("rate_id"),
            termMonths = c.integer("term_months"),
            interestRate = BigDecimal(c.str("interest_rate")),
            updatedByOfficerId = c.str("updated_by_officer_id"),
            updatedAt = c.lng("updated_at")
        )
    }

    @Synchronized
    override fun upsertSavingRate(rate: SavingRate) {
        val cv = ContentValues().apply {
            put("rate_id", rate.rateId)
            put("term_months", rate.termMonths)
            put("interest_rate", rate.interestRate.toPlainString())
            put("updated_by_officer_id", rate.updatedByOfficerId)
            put("updated_at", rate.updatedAt)
        }
        writableDatabase.insertWithOnConflict("saving_rates", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun loadAllSavingDetails(): List<SavingDetail> = queryList("SELECT * FROM saving_details") { c ->
        SavingDetail(
            accountId = c.str("account_id"),
            rateId = c.str("rate_id"),
            initialDeposit = BigDecimal(c.str("initial_deposit")),
            startDate = c.lng("start_date"),
            maturityDate = c.lng("maturity_date"),
            monthlyProfit = BigDecimal(c.str("monthly_profit")),
            autoRenew = c.integer("auto_renew") == 1
        )
    }

    @Synchronized
    override fun upsertSavingDetail(detail: SavingDetail) {
        val cv = ContentValues().apply {
            put("account_id", detail.accountId)
            put("rate_id", detail.rateId)
            put("initial_deposit", detail.initialDeposit.toPlainString())
            put("start_date", detail.startDate)
            put("maturity_date", detail.maturityDate)
            put("monthly_profit", detail.monthlyProfit.toPlainString())
            put("auto_renew", if (detail.autoRenew) 1 else 0)
        }
        writableDatabase.insertWithOnConflict("saving_details", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun loadAllMortgageDetails(): List<MortgageDetail> = queryList("SELECT * FROM mortgage_details") { c ->
        MortgageDetail(
            accountId = c.str("account_id"),
            totalLoan = BigDecimal(c.str("total_loan")),
            remainingDebt = BigDecimal(c.str("remaining_debt")),
            interestRate = BigDecimal(c.str("interest_rate")),
            paymentFrequency = PaymentFrequency.valueOf(c.str("payment_frequency")),
            paymentAmount = BigDecimal(c.str("payment_amount")),
            nextDueDate = c.lng("next_due_date"),
            termMonths = c.integer("term_months")
        )
    }

    @Synchronized
    override fun upsertMortgageDetail(detail: MortgageDetail) {
        val cv = ContentValues().apply {
            put("account_id", detail.accountId)
            put("total_loan", detail.totalLoan.toPlainString())
            put("remaining_debt", detail.remainingDebt.toPlainString())
            put("interest_rate", detail.interestRate.toPlainString())
            put("payment_frequency", detail.paymentFrequency.name)
            put("payment_amount", detail.paymentAmount.toPlainString())
            put("next_due_date", detail.nextDueDate)
            put("term_months", detail.termMonths)
        }
        writableDatabase.insertWithOnConflict("mortgage_details", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun loadAllEkyc(): List<EkycVerification> = queryList("SELECT * FROM ekyc_verifications ORDER BY updated_at DESC") { c ->
        EkycVerification(
            ekycId = c.str("ekyc_id"),
            userId = c.str("user_id"),
            idCardNumber = c.str("id_card_number"),
            documentPhotoUrl = c.str("document_photo_url"),
            facePhotoUrl = c.str("face_photo_url"),
            status = EkycStatus.valueOf(c.str("status")),
            reviewedBy = c.strOrNull("reviewed_by"),
            reviewedAt = c.lngOrNull("reviewed_at"),
            rejectionReason = c.strOrNull("rejection_reason"),
            createdAt = c.lng("created_at"),
            updatedAt = c.lng("updated_at"),
            fullName = c.str("full_name"),
            dateOfBirth = c.str("date_of_birth"),
            address = c.str("address")
        )
    }

    @Synchronized
    override fun upsertEkyc(ekyc: EkycVerification) {
        val cv = ContentValues().apply {
            put("ekyc_id", ekyc.ekycId)
            put("user_id", ekyc.userId)
            put("id_card_number", ekyc.idCardNumber)
            put("document_photo_url", ekyc.documentPhotoUrl)
            put("face_photo_url", ekyc.facePhotoUrl)
            put("status", ekyc.status.name)
            put("reviewed_by", ekyc.reviewedBy)
            put("reviewed_at", ekyc.reviewedAt)
            put("rejection_reason", ekyc.rejectionReason)
            put("created_at", ekyc.createdAt)
            put("updated_at", ekyc.updatedAt)
            put("full_name", ekyc.fullName)
            put("date_of_birth", ekyc.dateOfBirth)
            put("address", ekyc.address)
        }
        writableDatabase.insertWithOnConflict("ekyc_verifications", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun loadAllAuditLogs(): List<AuditLog> = queryList("SELECT * FROM security_audit_logs ORDER BY timestamp DESC") { c ->
        AuditLog(
            logId = c.str("log_id"),
            actorId = c.str("actor_id"),
            action = c.str("action"),
            entityName = c.str("entity_name"),
            entityId = c.str("entity_id"),
            status = c.str("status"),
            details = c.str("details"),
            ipAddress = c.strOrNull("ip_address"),
            timestamp = c.lng("timestamp")
        )
    }

    @Synchronized
    override fun upsertAuditLog(log: AuditLog) {
        val cv = ContentValues().apply {
            put("log_id", log.logId)
            put("actor_id", log.actorId)
            put("action", log.action)
            put("entity_name", log.entityName)
            put("entity_id", log.entityId)
            put("status", log.status)
            put("details", log.details)
            put("ip_address", log.ipAddress)
            put("timestamp", log.timestamp)
        }
        writableDatabase.insertWithOnConflict("security_audit_logs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun loadAllTransactions(): List<Transaction> = queryList("SELECT * FROM transactions ORDER BY created_at DESC") { c ->
        Transaction(
            transactionId = c.str("transaction_id"),
            userId = c.str("user_id"),
            transactionType = TransactionType.valueOf(c.str("transaction_type")),
            sourceAccountId = c.strOrNull("source_account_id"),
            targetAccountId = c.strOrNull("target_account_id"),
            targetAccountNumber = c.strOrNull("target_account_number"),
            targetBankCode = c.strOrNull("target_bank_code"),
            receiverName = c.strOrNull("receiver_name"),
            amount = BigDecimal(c.str("amount")),
            currency = c.str("currency"),
            description = c.str("description"),
            status = TransactionStatus.valueOf(c.str("status")),
            isHighValue = c.integer("is_high_value") == 1,
            is2faVerified = c.integer("is_2fa_verified") == 1,
            isBiometricVerified = c.integer("is_biometric_verified") == 1,
            createdAt = c.lng("created_at"),
            completedAt = c.lngOrNull("completed_at")
        )
    }

    @Synchronized
    override fun upsertTransaction(tx: Transaction) {
        val cv = ContentValues().apply {
            put("transaction_id", tx.transactionId)
            put("user_id", tx.userId)
            put("transaction_type", tx.transactionType.name)
            put("source_account_id", tx.sourceAccountId)
            put("target_account_id", tx.targetAccountId)
            put("target_account_number", tx.targetAccountNumber)
            put("target_bank_code", tx.targetBankCode)
            put("receiver_name", tx.receiverName)
            put("amount", tx.amount.toPlainString())
            put("currency", tx.currency)
            put("description", tx.description)
            put("status", tx.status.name)
            put("is_high_value", if (tx.isHighValue) 1 else 0)
            put("is_2fa_verified", if (tx.is2faVerified) 1 else 0)
            put("is_biometric_verified", if (tx.isBiometricVerified) 1 else 0)
            put("created_at", tx.createdAt)
            put("completed_at", tx.completedAt)
        }
        writableDatabase.insertWithOnConflict("transactions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    override fun upsertOtpChallenge(challenge: OtpChallenge) {
        val cv = ContentValues().apply {
            put("challenge_id", challenge.challengeId)
            put("transaction_id", challenge.transactionId)
            put("user_id", challenge.userId)
            put("otp_hash", challenge.otpHash)
            put("channel", challenge.channel.name)
            put("attempts_count", challenge.attemptsCount)
            put("max_attempts", challenge.maxAttempts)
            put("is_used", if (challenge.isUsed) 1 else 0)
            put("expires_at", challenge.expiresAt)
            put("status", challenge.status.name)
            put("created_at", challenge.createdAt)
        }
        writableDatabase.insertWithOnConflict("otp_challenges", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun loadAllUtilityServices(): List<UtilityServiceItem> = queryList("SELECT * FROM utility_services ORDER BY created_at ASC") { c ->
        UtilityServiceItem(
            serviceId = c.str("service_id"),
            providerCode = c.str("provider_code"),
            serviceName = c.str("service_name"),
            serviceType = UtilityServiceType.valueOf(c.str("service_type")),
            aggregatorGateway = c.str("aggregator_gateway"),
            status = ServiceStatus.valueOf(c.str("status")),
            createdAt = c.lng("created_at")
        )
    }

    @Synchronized
    override fun upsertUtilityService(service: UtilityServiceItem) {
        val cv = ContentValues().apply {
            put("service_id", service.serviceId)
            put("provider_code", service.providerCode)
            put("service_name", service.serviceName)
            put("service_type", service.serviceType.name)
            put("aggregator_gateway", service.aggregatorGateway)
            put("status", service.status.name)
            put("created_at", service.createdAt)
        }
        writableDatabase.insertWithOnConflict("utility_services", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun loadAllUtilityOrders(): List<UtilityOrder> = queryList("SELECT * FROM utility_orders ORDER BY created_at DESC") { c ->
        UtilityOrder(
            orderId = c.str("order_id"),
            userId = c.str("user_id"),
            serviceId = c.str("service_id"),
            transactionId = c.strOrNull("transaction_id"),
            providerCustomerId = c.str("provider_customer_id"),
            totalAmount = BigDecimal(c.str("total_amount")),
            metadataPayload = c.str("metadata_payload"),
            status = UtilityOrderStatus.valueOf(c.str("status")),
            holdExpiresAt = c.lngOrNull("hold_expires_at"),
            createdAt = c.lng("created_at")
        )
    }

    @Synchronized
    override fun upsertUtilityOrder(order: UtilityOrder) {
        val cv = ContentValues().apply {
            put("order_id", order.orderId)
            put("user_id", order.userId)
            put("service_id", order.serviceId)
            put("transaction_id", order.transactionId)
            put("provider_customer_id", order.providerCustomerId)
            put("total_amount", order.totalAmount.toPlainString())
            put("metadata_payload", order.metadataPayload)
            put("status", order.status.name)
            put("hold_expires_at", order.holdExpiresAt)
            put("created_at", order.createdAt)
        }
        writableDatabase.insertWithOnConflict("utility_orders", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun loadAllBranches(): List<BankBranch> = queryList("SELECT * FROM bank_branches") { c ->
        BankBranch(
            branchId = c.str("branch_id"),
            name = c.str("name"),
            branchType = BranchType.valueOf(c.str("branch_type")),
            address = c.str("address"),
            latitude = c.dbl("latitude"),
            longitude = c.dbl("longitude"),
            openingHours = c.str("opening_hours"),
            status = BranchStatus.valueOf(c.str("status"))
        )
    }

    @Synchronized
    override fun upsertBankBranch(branch: BankBranch) {
        val cv = ContentValues().apply {
            put("branch_id", branch.branchId)
            put("name", branch.name)
            put("branch_type", branch.branchType.name)
            put("address", branch.address)
            put("latitude", branch.latitude)
            put("longitude", branch.longitude)
            put("opening_hours", branch.openingHours)
            put("status", branch.status.name)
        }
        writableDatabase.insertWithOnConflict("bank_branches", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun loadAllChatSessions(): List<ChatbotSession> = queryList("SELECT * FROM chatbot_sessions ORDER BY started_at ASC") { c ->
        ChatbotSession(
            sessionId = c.str("session_id"),
            userId = c.str("user_id"),
            status = c.str("status"),
            startedAt = c.lng("started_at"),
            endedAt = c.lngOrNull("ended_at")
        )
    }

    @Synchronized
    override fun upsertChatSession(session: ChatbotSession) {
        val cv = ContentValues().apply {
            put("session_id", session.sessionId)
            put("user_id", session.userId)
            put("status", session.status)
            put("started_at", session.startedAt)
            put("ended_at", session.endedAt)
        }
        writableDatabase.insertWithOnConflict("chatbot_sessions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun loadAllChatMessages(): List<ChatMessage> = queryList("SELECT * FROM chat_messages ORDER BY created_at ASC") { c ->
        ChatMessage(
            messageId = c.str("message_id"),
            sessionId = c.str("session_id"),
            sender = ChatSender.valueOf(c.str("sender")),
            inputType = ChatInputType.valueOf(c.str("input_type")),
            messageText = c.str("message_text"),
            detectedIntent = c.strOrNull("detected_intent"),
            extractedEntitiesJson = c.strOrNull("extracted_entities_json"),
            actionType = ChatActionType.valueOf(c.str("action_type")),
            actionDestination = c.strOrNull("action_destination"),
            actionParamsJson = c.strOrNull("action_params_json"),
            createdAt = c.lng("created_at")
        )
    }

    @Synchronized
    override fun upsertChatMessage(message: ChatMessage) {
        val cv = ContentValues().apply {
            put("message_id", message.messageId)
            put("session_id", message.sessionId)
            put("sender", message.sender.name)
            put("input_type", message.inputType.name)
            put("message_text", message.messageText)
            put("detected_intent", message.detectedIntent)
            put("extracted_entities_json", message.extractedEntitiesJson)
            put("action_type", message.actionType.name)
            put("action_destination", message.actionDestination)
            put("action_params_json", message.actionParamsJson)
            put("created_at", message.createdAt)
        }
        writableDatabase.insertWithOnConflict("chat_messages", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun <T> queryList(sql: String, mapper: (Cursor) -> T): List<T> {
        val list = mutableListOf<T>()
        readableDatabase.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                list.add(mapper(c))
            }
        }
        return list
    }

    private fun Cursor.str(col: String): String = getString(getColumnIndexOrThrow(col))
    private fun Cursor.strOrNull(col: String): String? {
        val idx = getColumnIndexOrThrow(col)
        return if (isNull(idx)) null else getString(idx)
    }

    private fun Cursor.integer(col: String): Int = getInt(getColumnIndexOrThrow(col))
    private fun Cursor.lng(col: String): Long = getLong(getColumnIndexOrThrow(col))
    private fun Cursor.lngOrNull(col: String): Long? {
        val idx = getColumnIndexOrThrow(col)
        return if (isNull(idx)) null else getLong(idx)
    }

    private fun Cursor.dbl(col: String): Double = getDouble(getColumnIndexOrThrow(col))
}
