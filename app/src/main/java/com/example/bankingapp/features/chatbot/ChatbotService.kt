package com.example.bankingapp.features.chatbot

import com.example.bankingapp.common.model.AccountType
import com.example.bankingapp.common.model.TransactionStatus
import com.example.bankingapp.common.repository.AccountRepository
import com.example.bankingapp.common.repository.TransactionRepository
import com.example.bankingapp.common.utils.FormatAndSecurityUtils
import com.example.bankingapp.features.corebanking.AccountService
import com.example.bankingapp.features.navigation.MapService
import com.example.bankingapp.features.security.SecurityService
import java.math.BigDecimal
import java.util.UUID

/**
 * Member 3 AI Chatbot Service aligned with `chatbot_sessions` & `chat_messages` in ERD_Unified.drawio.
 * Reads live balances, transaction totals, eKYC status, and nearest branches, and attaches
 * actionable Deep Links to Customer screens.
 */
class ChatbotService(
    private val accountRepository: AccountRepository,
    private val accountService: AccountService,
    private val transactionRepository: TransactionRepository,
    private val securityService: SecurityService,
    private val mapService: MapService
) {
    private val sessions = LinkedHashMap<String, ChatbotSession>()
    private val messagesBySession = LinkedHashMap<String, MutableList<ChatMessage>>()

    var onSessionSaved: ((ChatbotSession) -> Unit)? = null
    var onMessageSaved: ((ChatMessage) -> Unit)? = null

    @Synchronized
    fun clearAll() {
        sessions.clear()
        messagesBySession.clear()
    }

    @Synchronized
    fun seedSession(session: ChatbotSession) {
        sessions[session.sessionId] = session
        messagesBySession.putIfAbsent(session.sessionId, mutableListOf())
    }

    @Synchronized
    fun seedMessage(message: ChatMessage) {
        messagesBySession.getOrPut(message.sessionId) { mutableListOf() }.add(message)
    }

    @Synchronized
    fun getOrCreateSession(userId: String): ChatbotSession {
        val existing = sessions.values.lastOrNull { it.userId == userId && it.status == "ACTIVE" }
        if (existing != null) return existing

        val newSession = ChatbotSession(
            sessionId = "CHAT-${UUID.randomUUID().toString().take(8).uppercase()}",
            userId = userId
        )
        sessions[newSession.sessionId] = newSession
        messagesBySession[newSession.sessionId] = mutableListOf()
        onSessionSaved?.invoke(newSession)

        val greeting = ChatMessage(
            messageId = "MSG-${UUID.randomUUID().toString().take(8).uppercase()}",
            sessionId = newSession.sessionId,
            sender = ChatSender.BOT,
            inputType = ChatInputType.TEXT,
            messageText = "Xin chào! Tôi là Trợ lý AI Ngân hàng. Bạn có thể hỏi tôi về: thanh toán điện/nước, nạp tiền điện thoại, đặt vé máy bay/phim/khách sạn, xem giao dịch tháng, số dư/lãi suất hoặc tìm chi nhánh gần nhất.",
            detectedIntent = "GREETING"
        )
        messagesBySession[newSession.sessionId]!!.add(greeting)
        onMessageSaved?.invoke(greeting)
        return newSession
    }

    @Synchronized
    fun getMessages(sessionId: String): List<ChatMessage> {
        return messagesBySession[sessionId]?.sortedBy { it.createdAt } ?: emptyList()
    }

    @Synchronized
    fun getAllSessions(): List<ChatbotSession> = sessions.values.toList()

    @Synchronized
    fun getAllMessages(): List<ChatMessage> = messagesBySession.values.flatten()

    @Synchronized
    fun processUserInput(
        userId: String,
        rawInput: String,
        inputType: ChatInputType = ChatInputType.TEXT
    ): ChatMessage {
        val session = getOrCreateSession(userId)
        val cleanInput = rawInput.trim()

        val userMsg = ChatMessage(
            messageId = "MSG-${UUID.randomUUID().toString().take(8).uppercase()}",
            sessionId = session.sessionId,
            sender = ChatSender.USER,
            inputType = inputType,
            messageText = cleanInput
        )
        messagesBySession.getOrPut(session.sessionId) { mutableListOf() }.add(userMsg)
        onMessageSaved?.invoke(userMsg)

        val (intent, entitiesJson) = extractIntentAndEntities(cleanInput)
        val action = buildDeepLinkAction(intent, entitiesJson)
        val replyText = buildContextualReply(userId, intent)

        val botMsg = ChatMessage(
            messageId = "MSG-${UUID.randomUUID().toString().take(8).uppercase()}",
            sessionId = session.sessionId,
            sender = ChatSender.BOT,
            inputType = ChatInputType.TEXT,
            messageText = replyText,
            detectedIntent = intent,
            extractedEntitiesJson = entitiesJson,
            actionType = action?.actionType ?: ChatActionType.NONE,
            actionDestination = action?.destinationUri,
            actionParamsJson = action?.paramsJson,
            createdAt = System.currentTimeMillis() + 1L
        )
        messagesBySession.getOrPut(session.sessionId) { mutableListOf() }.add(botMsg)
        onMessageSaved?.invoke(botMsg)
        return botMsg
    }

    @Synchronized
    fun recordUserMessage(
        userId: String,
        rawInput: String,
        inputType: ChatInputType = ChatInputType.TEXT
    ): ChatMessage {
        val session = getOrCreateSession(userId)
        val userMsg = ChatMessage(
            messageId = "MSG-${UUID.randomUUID().toString().take(8).uppercase()}",
            sessionId = session.sessionId,
            sender = ChatSender.USER,
            inputType = inputType,
            messageText = rawInput.trim()
        )
        messagesBySession.getOrPut(session.sessionId) { mutableListOf() }.add(userMsg)
        onMessageSaved?.invoke(userMsg)
        return userMsg
    }

    @Synchronized
    fun recordExternalBotReply(
        sessionId: String,
        replyText: String,
        intent: String,
        actionDestination: String?,
        actionLabel: String?,
        aiProvider: String,
        aiModel: String?
    ): ChatMessage {
        val hasAction = !actionDestination.isNullOrBlank()
        val safeLabel = (actionLabel ?: "").replace("\\", "\\\\").replace("\"", "\\\"")
        val safeModel = (aiModel ?: "").replace("\\", "\\\\").replace("\"", "\\\"")
        val paramsJson = """{"label":"$safeLabel","aiProvider":"$aiProvider","aiModel":"$safeModel"}"""
        val botMsg = ChatMessage(
            messageId = "MSG-${UUID.randomUUID().toString().take(8).uppercase()}",
            sessionId = sessionId,
            sender = ChatSender.BOT,
            inputType = ChatInputType.TEXT,
            messageText = replyText,
            detectedIntent = intent,
            extractedEntitiesJson = "{}",
            actionType = if (hasAction) ChatActionType.NAVIGATE else ChatActionType.NONE,
            actionDestination = actionDestination?.takeIf { it.isNotBlank() },
            actionParamsJson = paramsJson,
            createdAt = System.currentTimeMillis() + 1L
        )
        messagesBySession.getOrPut(sessionId) { mutableListOf() }.add(botMsg)
        onMessageSaved?.invoke(botMsg)
        return botMsg
    }

    @Synchronized
    fun recordOfflineBotReply(userId: String, sessionId: String, rawInput: String): ChatMessage {
        val (intent, entitiesJson) = extractIntentAndEntities(rawInput.trim())
        val action = buildDeepLinkAction(intent, entitiesJson)
        val replyText = buildContextualReply(userId, intent)
        val botMsg = ChatMessage(
            messageId = "MSG-${UUID.randomUUID().toString().take(8).uppercase()}",
            sessionId = sessionId,
            sender = ChatSender.BOT,
            inputType = ChatInputType.TEXT,
            messageText = replyText,
            detectedIntent = intent,
            extractedEntitiesJson = entitiesJson,
            actionType = action?.actionType ?: ChatActionType.NONE,
            actionDestination = action?.destinationUri,
            actionParamsJson = action?.paramsJson,
            createdAt = System.currentTimeMillis() + 1L
        )
        messagesBySession.getOrPut(sessionId) { mutableListOf() }.add(botMsg)
        onMessageSaved?.invoke(botMsg)
        return botMsg
    }

    fun buildClientContextSummary(userId: String): String {
        val accounts = accountRepository.getAccountsByUserId(userId)
        val checking = accounts.firstOrNull { it.accountType == AccountType.CHECKING }
        val saving = accounts.firstOrNull { it.accountType == AccountType.SAVING }
        val mortgage = accounts.firstOrNull { it.accountType == AccountType.MORTGAGE }
        val rate12 = accountService.getSavingRateById("RATE_12M")?.interestRate ?: BigDecimal("6.5")
        val ekycStatus = securityService.getLatestEkycForUser(userId)?.status?.name ?: "NOT_SUBMITTED"
        return buildString {
            append("UserId=$userId")
            if (checking != null) append(" | TK Thanh toán (${checking.accountNumber}): ${FormatAndSecurityUtils.formatVnd(checking.balance)}")
            if (saving != null) append(" | TK Tiết kiệm: ${FormatAndSecurityUtils.formatVnd(saving.balance)} (Lãi suất 12T: ${rate12}%/năm)")
            if (mortgage != null) append(" | Dư nợ vay: ${FormatAndSecurityUtils.formatVnd(mortgage.balance)}")
            append(" | eKYC: $ekycStatus")
        }
    }

    fun extractIntentAndEntities(cleanInput: String): Pair<String, String> {
        val q = cleanInput.lowercase()
        return when {
            q.contains("điện") && !q.contains("điện thoại") ->
                "PAY_ELECTRICITY" to """{"serviceType":"ELECTRICITY"}"""
            q.contains("nước") ->
                "PAY_WATER" to """{"serviceType":"WATER"}"""
            q.contains("chi nhánh") || q.contains("atm") || q.contains("bản đồ") ||
                q.contains("đường đi") || q.contains("gần nhất") ->
                "FIND_NEAREST_BRANCH" to """{"mode":"walking"}"""
            q.contains("nạp tiền vào") || q.contains("nạp tiền tài khoản") || q.contains("nạp tài khoản") ||
                q.contains("rút tiền") || (q.contains("nạp tiền") && !q.contains("điện thoại") && !q.contains("đt")) ->
                "DEPOSIT_WITHDRAW" to """{"flow":"deposit_withdraw"}"""
            q.contains("điện thoại") || q.contains("nạp đt") || q.contains("card") ||
                q.contains("nạp thẻ") || q.contains("topup") || q.contains("nạp") ->
                "PHONE_TOPUP" to """{"serviceType":"PHONE_TOPUP"}"""
            q.contains("máy bay") || q.contains("flight") || q.contains("vé bay") ->
                "BOOK_FLIGHT" to """{"serviceType":"FLIGHT"}"""
            q.contains("phim") || q.contains("cgv") || q.contains("movie") ->
                "BOOK_MOVIE" to """{"serviceType":"MOVIE"}"""
            q.contains("khách sạn") || q.contains("hotel") || q.contains("phòng") ->
                "BOOK_HOTEL" to """{"serviceType":"HOTEL"}"""
            q.contains("mua sắm") || q.contains("shopee") || q.contains("ecommerce") ->
                "PAY_ECOMMERCE" to """{"serviceType":"ECOMMERCE"}"""
            q.contains("chuyển tiền") || q.contains("chuyển khoản") ->
                "TRANSFER_MONEY" to """{"flow":"transfer"}"""
            q.contains("số dư") || q.contains("lãi suất") || q.contains("tiết kiệm") || q.contains("vay") ||
                (q.contains("tài khoản") && !q.contains("lịch sử") && !q.contains("giao dịch")) ->
                "VIEW_ACCOUNTS" to """{"scope":"all"}"""
            q.contains("giao dịch") || q.contains("lịch sử") || q.contains("tháng") ->
                "VIEW_MONTHLY_TRANSACTIONS" to """{"period":"CURRENT_MONTH"}"""
            q.contains("ekyc") || q.contains("định danh") || q.contains("cccd") ->
                "CHECK_EKYC" to """{"scope":"ekyc"}"""
            q.contains("hồ sơ") || q.contains("profile") || q.contains("cá nhân") ||
                q.contains("đổi tên") || q.contains("đổi số điện thoại") ->
                "VIEW_PROFILE" to """{"scope":"profile"}"""
            else -> "GENERAL_HELP" to "{}"
        }
    }

    fun buildDeepLinkAction(intent: String, entitiesJson: String): ChatbotAction? {
        return when (intent) {
            "PAY_ELECTRICITY" -> ChatbotAction(
                "ACT_ELEC", ChatActionType.NAVIGATE, "app://utilities/electricity",
                entitiesJson, "Mở Thanh toán Tiền Điện"
            )
            "PAY_WATER" -> ChatbotAction(
                "ACT_WATER", ChatActionType.NAVIGATE, "app://utilities/water",
                entitiesJson, "Mở Thanh toán Tiền Nước"
            )
            "PHONE_TOPUP" -> ChatbotAction(
                "ACT_TOPUP", ChatActionType.NAVIGATE, "app://utilities/phone_topup",
                entitiesJson, "Mở Nạp tiền Điện thoại"
            )
            "BOOK_FLIGHT" -> ChatbotAction(
                "ACT_FLIGHT", ChatActionType.NAVIGATE, "app://utilities/flight",
                entitiesJson, "Mở Đặt vé Máy bay"
            )
            "BOOK_MOVIE" -> ChatbotAction(
                "ACT_MOVIE", ChatActionType.NAVIGATE, "app://utilities/movie",
                entitiesJson, "Mở Đặt vé Xem phim"
            )
            "BOOK_HOTEL" -> ChatbotAction(
                "ACT_HOTEL", ChatActionType.NAVIGATE, "app://utilities/hotel",
                entitiesJson, "Mở Đặt phòng Khách sạn"
            )
            "PAY_ECOMMERCE" -> ChatbotAction(
                "ACT_ECOM", ChatActionType.NAVIGATE, "app://utilities/ecommerce",
                entitiesJson, "Mở Thanh toán E-Commerce"
            )
            "VIEW_MONTHLY_TRANSACTIONS" -> ChatbotAction(
                "ACT_TX", ChatActionType.NAVIGATE, "app://transactions/history",
                entitiesJson, "Xem Lịch sử Giao dịch tháng"
            )
            "FIND_NEAREST_BRANCH" -> ChatbotAction(
                "ACT_MAP", ChatActionType.NAVIGATE, "app://navigation/branches",
                entitiesJson, "Mở Bản đồ Chi nhánh & Chỉ đường"
            )
            "DEPOSIT_WITHDRAW" -> ChatbotAction(
                "ACT_DEP_WDR", ChatActionType.NAVIGATE, "app://transactions/deposit_withdraw",
                entitiesJson, "Mở Nạp / Rút tiền"
            )
            "TRANSFER_MONEY" -> ChatbotAction(
                "ACT_TRF", ChatActionType.NAVIGATE, "app://transactions/transfer",
                entitiesJson, "Mở Chuyển tiền ngay"
            )
            "VIEW_ACCOUNTS" -> ChatbotAction(
                "ACT_ACC", ChatActionType.NAVIGATE, "app://accounts/manage",
                entitiesJson, "Xem Tài khoản & Lãi suất"
            )
            "CHECK_EKYC" -> ChatbotAction(
                "ACT_EKYC", ChatActionType.NAVIGATE, "app://security/ekyc",
                entitiesJson, "Kiểm tra Hồ sơ eKYC"
            )
            "VIEW_PROFILE" -> ChatbotAction(
                "ACT_PROFILE", ChatActionType.NAVIGATE, "app://profile",
                entitiesJson, "Mở Hồ sơ Cá nhân"
            )
            else -> null
        }
    }

    private fun buildContextualReply(userId: String, intent: String): String {
        return when (intent) {
            "PAY_ELECTRICITY" ->
                "Bạn có thể thanh toán hóa đơn điện EVN qua cổng Payoo/Sandbox. Mã mẫu kiểm thử: PE010012345 (845,000 VNĐ). Nhấn nút bên dưới để mở thẳng màn hình thanh toán!"
            "PAY_WATER" ->
                "Hỗ trợ tra cứu & thanh toán tiền nước SAWACO. Mã mẫu kiểm thử: NUOC998877 (215,000 VNĐ). Nhấn nút bên dưới để thực hiện ngay!"
            "PHONE_TOPUP" ->
                "Hệ thống tự nhận diện nhà mạng (Viettel, MobiFone, VinaPhone) và hỗ trợ mệnh giá từ 50,000 đến 500,000 VNĐ. Nhấn nút bên dưới để nạp ngay!"
            "BOOK_FLIGHT" ->
                "Bạn có thể chọn đặt vé máy bay nội địa/quốc tế và xác thực giao dịch bằng OTP / Sinh trắc học. Nhấn nút bên dưới để mở danh mục vé máy bay!"
            "BOOK_MOVIE" ->
                "Đặt vé xem phim CGV cực nhanh bằng tài khoản ngân hàng. Nhấn nút bên dưới để chọn dịch vụ!"
            "BOOK_HOTEL" ->
                "Bạn có thể đặt phòng khách sạn/resort và thanh toán trực tiếp qua hệ thống bảo mật 2 lớp. Nhấn nút bên dưới để tiếp tục!"
            "PAY_ECOMMERCE" ->
                "Hỗ trợ thanh toán đơn hàng E-Commerce qua cổng Napas Sandbox. Nhấn nút bên dưới để mở trang thanh toán!"
            "VIEW_MONTHLY_TRANSACTIONS" -> {
                val userAccounts = accountRepository.getAccountsByUserId(userId)
                val txs = userAccounts.flatMap { transactionRepository.getTransactionsByAccount(it.accountId) }
                    .distinctBy { it.transactionId }
                val completedTxs = txs.filter { it.status == TransactionStatus.COMPLETED }
                val totalAmount = completedTxs.fold(BigDecimal.ZERO) { acc, tx -> acc.add(tx.amount) }
                "Thống kê tháng này của bạn: có ${txs.size} giao dịch (${completedTxs.size} hoàn thành) với tổng giá trị ${FormatAndSecurityUtils.formatVnd(totalAmount)}. Bấm nút bên dưới để xem chi tiết!"
            }
            "FIND_NEAREST_BRANCH" -> {
                val nearest = mapService.findNearestOpenBranch(MapService.DEFAULT_LAT, MapService.DEFAULT_LNG)
                if (nearest != null) {
                    val (branch, distKm) = nearest
                    val meters = (distKm * 1000).toInt()
                    "Chi nhánh mở cửa gần bạn nhất là ${branch.name} (${branch.address}), cách khoảng ${meters}m. Nhấn nút bên dưới để mở bản đồ & tuyến đường đi bộ ngắn nhất!"
                } else {
                    "Nhấn nút bên dưới để mở bản đồ và tìm chi nhánh gần vị trí của bạn."
                }
            }
            "DEPOSIT_WITHDRAW" ->
                "Bạn có thể nạp tiền qua cổng Sandbox (VNPay, MoMo, Napas) hoặc rút tiền về tài khoản liên kết với xác thực OTP 2FA & Sinh trắc học (>= 10,000,000 VNĐ). Nhấn nút bên dưới để thực hiện!"
            "TRANSFER_MONEY" ->
                "Bạn có thể chuyển tiền nội bộ hoặc liên ngân hàng (VCB, MB, TCB...) an toàn với OTP 2FA & Sinh trắc học cho khoản >= 10,000,000 VNĐ."
            "VIEW_ACCOUNTS" -> {
                val accounts = accountRepository.getAccountsByUserId(userId)
                val checking = accounts.firstOrNull { it.accountType == AccountType.CHECKING }
                val saving = accounts.firstOrNull { it.accountType == AccountType.SAVING }
                val mortgage = accounts.firstOrNull { it.accountType == AccountType.MORTGAGE }
                val mortgageDetail = mortgage?.let { accountService.getMortgageDetail(it.accountId) }
                val rate12 = accountService.getSavingRateById("RATE_12M")?.interestRate
                val checkingStr = checking?.let { FormatAndSecurityUtils.formatVnd(it.balance) } ?: "Chưa có"
                val savingStr = saving?.let { FormatAndSecurityUtils.formatVnd(it.balance) } ?: "Chưa có"
                val mortgageLine = if (mortgageDetail != null) {
                    "\n• Mortgage: Dư nợ ${FormatAndSecurityUtils.formatVnd(mortgageDetail.remainingDebt)} (Trả góp ${FormatAndSecurityUtils.formatVnd(mortgageDetail.paymentAmount)} / ${mortgageDetail.paymentFrequency.name})"
                } else {
                    ""
                }
                "Thông tin tài khoản hiện tại:\n• Checking: $checkingStr\n• Saving: $savingStr (Lãi suất 12T: ${rate12 ?: "6.5"}%/năm)$mortgageLine\nNhấn nút bên dưới để xem chi tiết!"
            }
            "CHECK_EKYC" -> {
                val latest = securityService.getLatestEkycForUser(userId)
                "Trạng thái hồ sơ eKYC của bạn hiện tại: ${latest?.status?.name ?: "CHƯA NỘP"}. Nhấn nút bên dưới để xem chi tiết!"
            }
            "VIEW_PROFILE" ->
                "Bạn có thể xem và cập nhật họ tên, email và số điện thoại trong mục Hồ sơ Cá nhân. Nhấn nút bên dưới để mở ngay!"
            else ->
                "Tôi chưa rõ yêu cầu này, bạn hãy thử hỏi: 'Thanh toán tiền điện', 'Nạp điện thoại', 'Nạp tiền vào tài khoản', 'Xem giao dịch tháng', 'Số dư tài khoản', 'Sửa hồ sơ cá nhân', hoặc 'Chi nhánh gần nhất'."
        }
    }
}
