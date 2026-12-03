package com.example.bankingapp.features.chatbot

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.bankingapp.R
import com.example.bankingapp.common.network.BankServerApiClient
import com.example.bankingapp.features.corebanking.AccountManagementActivity
import com.example.bankingapp.features.corebanking.CustomerProfileActivity
import com.example.bankingapp.features.navigation.BranchMapActivity
import com.example.bankingapp.features.security.EkycActivity
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.example.bankingapp.features.transactions.DepositWithdrawActivity
import com.example.bankingapp.features.transactions.TransactionHistoryActivity
import com.example.bankingapp.features.transactions.TransferActivity
import com.example.bankingapp.features.utilities.UtilitiesActivity
import com.example.bankingapp.features.utilities.UtilityServiceType
import com.google.android.material.button.MaterialButton
import org.json.JSONObject
import java.util.concurrent.Executors

class ChatbotActivity : AppCompatActivity() {

    private lateinit var scrollChat: ScrollView
    private lateinit var containerChatMessages: LinearLayout
    private lateinit var etChatInput: EditText
    private lateinit var btnSendChat: MaterialButton
    private lateinit var sessionId: String
    private var isThinking: Boolean = false
    private val chatExecutor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_chatbot)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        scrollChat = findViewById(R.id.scrollChat)
        containerChatMessages = findViewById(R.id.containerChatMessages)
        etChatInput = findViewById(R.id.etChatInput)
        btnSendChat = findViewById(R.id.btnSendChat)

        findViewById<MaterialButton>(R.id.btnBack).setOnClickListener { finish() }

        val userId = DemoSessionProvider.activeCustomerId()
        sessionId = DemoSessionProvider.chatbotService.getOrCreateSession(userId).sessionId

        btnSendChat.setOnClickListener {
            val text = etChatInput.text.toString().trim()
            if (text.isNotEmpty() && !isThinking) {
                etChatInput.setText("")
                sendToBot(text, ChatInputType.TEXT)
            }
        }

        findViewById<MaterialButton>(R.id.chipElec).setOnClickListener {
            if (!isThinking) sendToBot("Tôi muốn thanh toán tiền điện", ChatInputType.QUICK_REPLY)
        }
        findViewById<MaterialButton>(R.id.chipTopup).setOnClickListener {
            if (!isThinking) sendToBot("Nạp tiền điện thoại", ChatInputType.QUICK_REPLY)
        }
        findViewById<MaterialButton>(R.id.chipMonthlyTx).setOnClickListener {
            if (!isThinking) sendToBot("Xem giao dịch tháng này", ChatInputType.QUICK_REPLY)
        }
        findViewById<MaterialButton>(R.id.chipBalance).setOnClickListener {
            if (!isThinking) sendToBot("Kiểm tra số dư tài khoản và lãi suất", ChatInputType.QUICK_REPLY)
        }
        findViewById<MaterialButton>(R.id.chipBranch).setOnClickListener {
            if (!isThinking) sendToBot("Tìm chi nhánh ngân hàng gần nhất", ChatInputType.QUICK_REPLY)
        }
        findViewById<MaterialButton>(R.id.chipFlight).setOnClickListener {
            if (!isThinking) sendToBot("Đặt vé máy bay đi Hà Nội", ChatInputType.QUICK_REPLY)
        }

        renderMessages()
    }

    override fun onDestroy() {
        super.onDestroy()
        chatExecutor.shutdownNow()
    }

    private fun sendToBot(text: String, inputType: ChatInputType) {
        val userId = DemoSessionProvider.activeCustomerId()
        val chatbot = DemoSessionProvider.chatbotService
        chatbot.recordUserMessage(userId, text, inputType)
        val contextSummary = chatbot.buildClientContextSummary(userId)

        isThinking = true
        btnSendChat.isEnabled = false
        renderMessages()

        chatExecutor.execute {
            try {
                val remote = BankServerApiClient.sendChatMessageSync(
                    message = text,
                    sessionId = sessionId,
                    clientContextSummary = contextSummary
                )
                chatbot.recordExternalBotReply(
                    sessionId = sessionId,
                    replyText = remote.replyText,
                    intent = remote.intent,
                    actionDestination = remote.deepLink,
                    actionLabel = remote.actionLabel,
                    aiProvider = remote.aiProvider,
                    aiModel = remote.aiModel
                )
            } catch (_: Exception) {
                // Fallback offline sang rule-based nội bộ khi BankServer chưa bật hoặc mất mạng
                chatbot.recordOfflineBotReply(userId, sessionId, text)
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                isThinking = false
                btnSendChat.isEnabled = true
                renderMessages()
            }
        }
    }

    private fun renderMessages() {
        containerChatMessages.removeAllViews()
        val messages = DemoSessionProvider.chatbotService.getMessages(sessionId)
        val dp = resources.displayMetrics.density

        messages.forEach { msg ->
            val wrapper = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = if (msg.sender == ChatSender.USER) Gravity.END else Gravity.START
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (10 * dp).toInt()
                }
            }

            val bubble = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                val pad = (12 * dp).toInt()
                setPadding(pad, pad, pad, pad)
                if (msg.sender == ChatSender.USER) {
                    setBackgroundColor(ContextCompat.getColor(this@ChatbotActivity, R.color.bank_primary))
                } else {
                    setBackgroundResource(R.drawable.bg_card_rounded)
                }
                layoutParams = LinearLayout.LayoutParams(
                    (resources.displayMetrics.widthPixels * 0.80).toInt(),
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            val meta = parseBotParams(msg.actionParamsJson)
            val botTitle = when {
                meta.aiProvider.equals("gemini", ignoreCase = true) && meta.aiModel.isNotBlank() ->
                    "BakaBank Gemini AI (${meta.aiModel})"
                meta.aiProvider.equals("gemini", ignoreCase = true) ->
                    "BakaBank Gemini AI"
                else -> "AI Assistant"
            }

            val senderLabel = TextView(this).apply {
                text = if (msg.sender == ChatSender.USER) "Bạn" else botTitle
                textSize = 10f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(
                    if (msg.sender == ChatSender.USER) Color.parseColor("#CBD5FF")
                    else ContextCompat.getColor(this@ChatbotActivity, R.color.bank_teal)
                )
            }
            val bodyTv = TextView(this).apply {
                text = msg.messageText
                textSize = 13f
                setTextColor(
                    if (msg.sender == ChatSender.USER) Color.WHITE
                    else ContextCompat.getColor(this@ChatbotActivity, R.color.bank_text_primary)
                )
                setPadding(0, (4 * dp).toInt(), 0, 0)
            }
            bubble.addView(senderLabel)
            bubble.addView(bodyTv)

            if (msg.sender == ChatSender.BOT && msg.hasAction()) {
                val fallbackAction = DemoSessionProvider.chatbotService.buildDeepLinkAction(
                    msg.detectedIntent.orEmpty(),
                    msg.extractedEntitiesJson ?: "{}"
                )
                val destUri = msg.actionDestination?.takeIf { it.isNotBlank() } ?: fallbackAction?.destinationUri
                val btnLabel = meta.label.ifBlank { fallbackAction?.label ?: "Mở tính năng" }
                if (!destUri.isNullOrBlank()) {
                    val btnAction = MaterialButton(this).apply {
                        text = "$btnLabel →"
                        textSize = 12f
                        setBackgroundColor(ContextCompat.getColor(this@ChatbotActivity, R.color.bank_teal))
                        setTextColor(Color.WHITE)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            topMargin = (8 * dp).toInt()
                        }
                        setOnClickListener { navigateByDeepLink(destUri) }
                    }
                    bubble.addView(btnAction)
                }
            }

            wrapper.addView(bubble)
            containerChatMessages.addView(wrapper)
        }

        if (isThinking) {
            val thinkingTv = TextView(this).apply {
                text = "BakaBank Gemini AI đang xử lý..."
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@ChatbotActivity, R.color.bank_text_secondary))
                setBackgroundResource(R.drawable.bg_card_rounded)
                val pad = (10 * dp).toInt()
                setPadding(pad, pad, pad, pad)
            }
            containerChatMessages.addView(thinkingTv)
        }

        scrollChat.post { scrollChat.fullScroll(View.FOCUS_DOWN) }
    }

    private data class BotMeta(val label: String, val aiProvider: String, val aiModel: String)

    private fun parseBotParams(rawJson: String?): BotMeta {
        if (rawJson.isNullOrBlank()) return BotMeta("", "", "")
        return try {
            val obj = JSONObject(rawJson)
            BotMeta(
                label = obj.optString("label", ""),
                aiProvider = obj.optString("aiProvider", ""),
                aiModel = obj.optString("aiModel", "")
            )
        } catch (_: Exception) {
            BotMeta("", "", "")
        }
    }

    private fun navigateByDeepLink(destinationUri: String) {
        val uri = destinationUri.trim().lowercase()
        val intent = when {
            uri.contains("flight") -> Intent(this, UtilitiesActivity::class.java)
                .putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, UtilityServiceType.FLIGHT.name)
            uri.contains("water") -> Intent(this, UtilitiesActivity::class.java)
                .putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, UtilityServiceType.WATER.name)
            uri.contains("electricity") || uri.contains("bill-payment") -> Intent(this, UtilitiesActivity::class.java)
                .putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, UtilityServiceType.ELECTRICITY.name)
            uri.contains("topup") -> Intent(this, UtilitiesActivity::class.java)
                .putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, UtilityServiceType.PHONE_TOPUP.name)
            uri.contains("movie") -> Intent(this, UtilitiesActivity::class.java)
                .putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, UtilityServiceType.MOVIE.name)
            uri.contains("hotel") -> Intent(this, UtilitiesActivity::class.java)
                .putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, UtilityServiceType.HOTEL.name)
            uri.contains("ecommerce") -> Intent(this, UtilitiesActivity::class.java)
                .putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, UtilityServiceType.ECOMMERCE.name)
            uri.contains("branch") || uri.contains("navigation") -> Intent(this, BranchMapActivity::class.java)
            uri.contains("history") -> Intent(this, TransactionHistoryActivity::class.java)
            uri.contains("deposit") -> Intent(this, DepositWithdrawActivity::class.java)
            uri.contains("transfer") -> Intent(this, TransferActivity::class.java)
            uri.contains("account") || uri.contains("loan") -> Intent(this, AccountManagementActivity::class.java)
            uri.contains("profile") -> Intent(this, CustomerProfileActivity::class.java)
            uri.contains("ekyc") -> Intent(this, EkycActivity::class.java)
            else -> null
        }
        if (intent != null) {
            startActivity(intent)
        }
    }
}
