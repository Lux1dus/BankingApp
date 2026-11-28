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

class ChatbotActivity : AppCompatActivity() {

    private lateinit var scrollChat: ScrollView
    private lateinit var containerChatMessages: LinearLayout
    private lateinit var etChatInput: EditText
    private lateinit var sessionId: String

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

        findViewById<MaterialButton>(R.id.btnBack).setOnClickListener { finish() }

        val userId = DemoSessionProvider.activeCustomerId()
        sessionId = DemoSessionProvider.chatbotService.getOrCreateSession(userId).sessionId

        findViewById<MaterialButton>(R.id.btnSendChat).setOnClickListener {
            val text = etChatInput.text.toString().trim()
            if (text.isNotEmpty()) {
                etChatInput.setText("")
                sendToBot(text, ChatInputType.TEXT)
            }
        }

        findViewById<MaterialButton>(R.id.chipElec).setOnClickListener {
            sendToBot("Tôi muốn thanh toán tiền điện", ChatInputType.QUICK_REPLY)
        }
        findViewById<MaterialButton>(R.id.chipTopup).setOnClickListener {
            sendToBot("Nạp tiền điện thoại", ChatInputType.QUICK_REPLY)
        }
        findViewById<MaterialButton>(R.id.chipMonthlyTx).setOnClickListener {
            sendToBot("Xem giao dịch tháng này", ChatInputType.QUICK_REPLY)
        }
        findViewById<MaterialButton>(R.id.chipBalance).setOnClickListener {
            sendToBot("Kiểm tra số dư tài khoản và lãi suất", ChatInputType.QUICK_REPLY)
        }
        findViewById<MaterialButton>(R.id.chipBranch).setOnClickListener {
            sendToBot("Tìm chi nhánh ngân hàng gần nhất", ChatInputType.QUICK_REPLY)
        }
        findViewById<MaterialButton>(R.id.chipFlight).setOnClickListener {
            sendToBot("Đặt vé máy bay", ChatInputType.QUICK_REPLY)
        }

        renderMessages()
    }

    private fun sendToBot(text: String, inputType: ChatInputType) {
        val userId = DemoSessionProvider.activeCustomerId()
        DemoSessionProvider.chatbotService.processUserInput(userId, text, inputType)
        renderMessages()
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

            val senderLabel = TextView(this).apply {
                text = if (msg.sender == ChatSender.USER) "Bạn" else "AI Assistant"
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
                val action = DemoSessionProvider.chatbotService.buildDeepLinkAction(
                    msg.detectedIntent.orEmpty(),
                    msg.extractedEntitiesJson ?: "{}"
                )
                if (action != null) {
                    val btnAction = MaterialButton(this).apply {
                        text = "${action.label} →"
                        textSize = 12f
                        setBackgroundColor(ContextCompat.getColor(this@ChatbotActivity, R.color.bank_teal))
                        setTextColor(Color.WHITE)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            topMargin = (8 * dp).toInt()
                        }
                        setOnClickListener { navigateByDeepLink(action.destinationUri) }
                    }
                    bubble.addView(btnAction)
                }
            }

            wrapper.addView(bubble)
            containerChatMessages.addView(wrapper)
        }

        scrollChat.post { scrollChat.fullScroll(View.FOCUS_DOWN) }
    }

    private fun navigateByDeepLink(destinationUri: String) {
        val intent = when (destinationUri) {
            "app://utilities/electricity" -> Intent(this, UtilitiesActivity::class.java)
                .putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, UtilityServiceType.ELECTRICITY.name)
            "app://utilities/water" -> Intent(this, UtilitiesActivity::class.java)
                .putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, UtilityServiceType.WATER.name)
            "app://utilities/phone_topup" -> Intent(this, UtilitiesActivity::class.java)
                .putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, UtilityServiceType.PHONE_TOPUP.name)
            "app://utilities/flight" -> Intent(this, UtilitiesActivity::class.java)
                .putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, UtilityServiceType.FLIGHT.name)
            "app://utilities/movie" -> Intent(this, UtilitiesActivity::class.java)
                .putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, UtilityServiceType.MOVIE.name)
            "app://utilities/hotel" -> Intent(this, UtilitiesActivity::class.java)
                .putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, UtilityServiceType.HOTEL.name)
            "app://utilities/ecommerce" -> Intent(this, UtilitiesActivity::class.java)
                .putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, UtilityServiceType.ECOMMERCE.name)
            "app://transactions/history" -> Intent(this, TransactionHistoryActivity::class.java)
            "app://transactions/deposit_withdraw" -> Intent(this, DepositWithdrawActivity::class.java)
            "app://transactions/transfer" -> Intent(this, TransferActivity::class.java)
            "app://navigation/branches" -> Intent(this, BranchMapActivity::class.java)
            "app://accounts/manage" -> Intent(this, AccountManagementActivity::class.java)
            "app://profile" -> Intent(this, CustomerProfileActivity::class.java)
            "app://security/ekyc" -> Intent(this, EkycActivity::class.java)
            else -> null
        }
        if (intent != null) {
            startActivity(intent)
        }
    }
}
