package com.example.bankingapp.features.corebanking

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.bankingapp.R
import com.example.bankingapp.common.model.AccountStatus
import com.example.bankingapp.common.model.AccountType
import com.example.bankingapp.common.model.BankAccount
import com.example.bankingapp.common.utils.FormatAndSecurityUtils
import com.example.bankingapp.common.utils.UiFilterHelper
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.example.bankingapp.features.transactions.DepositWithdrawActivity
import com.example.bankingapp.features.transactions.TransactionHistoryActivity
import com.example.bankingapp.features.transactions.TransferActivity
import com.google.android.material.button.MaterialButton
import java.math.BigDecimal

class AccountManagementActivity : AppCompatActivity() {

    private lateinit var containerAccounts: LinearLayout
    private var currentFilter: AccountType? = null
    private lateinit var filterButtons: List<MaterialButton>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_account_management)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        containerAccounts = findViewById(R.id.containerAccounts)
        findViewById<MaterialButton>(R.id.btnBack).setOnClickListener { finish() }

        val btnFilterAll = findViewById<MaterialButton>(R.id.btnFilterAll)
        val btnFilterChecking = findViewById<MaterialButton>(R.id.btnFilterChecking)
        val btnFilterSaving = findViewById<MaterialButton>(R.id.btnFilterSaving)
        val btnFilterMortgage = findViewById<MaterialButton>(R.id.btnFilterMortgage)
        filterButtons = listOf(btnFilterAll, btnFilterChecking, btnFilterSaving, btnFilterMortgage)

        btnFilterAll.setOnClickListener {
            currentFilter = null
            UiFilterHelper.highlightSelectedFilter(this, btnFilterAll, filterButtons, R.color.bank_primary)
            renderAccounts()
        }
        btnFilterChecking.setOnClickListener {
            currentFilter = AccountType.CHECKING
            UiFilterHelper.highlightSelectedFilter(this, btnFilterChecking, filterButtons, R.color.bank_primary)
            renderAccounts()
        }
        btnFilterSaving.setOnClickListener {
            currentFilter = AccountType.SAVING
            UiFilterHelper.highlightSelectedFilter(this, btnFilterSaving, filterButtons, R.color.bank_primary)
            renderAccounts()
        }
        btnFilterMortgage.setOnClickListener {
            currentFilter = AccountType.MORTGAGE
            UiFilterHelper.highlightSelectedFilter(this, btnFilterMortgage, filterButtons, R.color.bank_primary)
            renderAccounts()
        }

        UiFilterHelper.highlightSelectedFilter(this, btnFilterAll, filterButtons, R.color.bank_primary)
        renderAccounts()
    }

    override fun onResume() {
        super.onResume()
        renderAccounts()
    }

    private fun renderAccounts() {
        containerAccounts.removeAllViews()
        val userId = DemoSessionProvider.activeCustomerId()
        val allAccounts = DemoSessionProvider.accountService.getAccountsByUserId(userId)
        val filtered = if (currentFilter == null) {
            allAccounts
        } else {
            allAccounts.filter { it.accountType == currentFilter }
        }

        if (filtered.isEmpty()) {
            val emptyTv = TextView(this).apply {
                text = "Không có tài khoản nào thuộc mục này."
                setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.bank_text_secondary))
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(16, 48, 16, 48)
            }
            containerAccounts.addView(emptyTv)
            return
        }

        filtered.forEach { acc ->
            when (acc.accountType) {
                AccountType.CHECKING -> containerAccounts.addView(buildCheckingCard(acc))
                AccountType.SAVING -> containerAccounts.addView(buildSavingCard(acc))
                AccountType.MORTGAGE -> containerAccounts.addView(buildMortgageCard(acc))
            }
        }
    }

    private fun buildVisualBankCard(
        acc: BankAccount,
        typeTitle: String,
        balanceLabel: String,
        balanceValue: BigDecimal,
        cardBgRes: Int
    ): LinearLayout {
        val dp = resources.displayMetrics.density
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(cardBgRes)
            elevation = 4f * dp
            val pad = (18 * dp).toInt()
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // Top row: Card type + Status pill
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleTv = TextView(this).apply {
            text = typeTitle.uppercase()
            setTextColor(Color.parseColor("#FFF3C4"))
            textSize = 11f
            letterSpacing = 0.08f
            setTypeface(null, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val statusTv = TextView(this).apply {
            text = when (acc.status) {
                AccountStatus.ACTIVE -> "Hoạt động"
                AccountStatus.FROZEN -> "Tạm khóa"
                AccountStatus.CLOSED -> "Đã đóng"
            }
            textSize = 11f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding((9 * dp).toInt(), (4 * dp).toInt(), (9 * dp).toInt(), (4 * dp).toInt())
            if (acc.status == AccountStatus.ACTIVE) {
                setBackgroundResource(R.drawable.bg_badge_success)
                setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.status_success_text))
            } else {
                setBackgroundResource(R.drawable.bg_badge_error)
                setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.status_error_text))
            }
        }
        headerRow.addView(titleTv)
        headerRow.addView(statusTv)
        card.addView(headerRow)

        // Chip + Account Number Row
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (14 * dp).toInt(), 0, (10 * dp).toInt())
        }
        val chipIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_card_chip)
            layoutParams = LinearLayout.LayoutParams((32 * dp).toInt(), (24 * dp).toInt()).apply {
                marginEnd = (12 * dp).toInt()
            }
        }
        val accNumTv = TextView(this).apply {
            text = acc.accountNumber.chunked(4).joinToString("  ")
            setTextColor(Color.WHITE)
            textSize = 16f
            letterSpacing = 0.08f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        chipRow.addView(chipIcon)
        chipRow.addView(accNumTv)
        card.addView(chipRow)

        val labelTv = TextView(this).apply {
            text = balanceLabel
            setTextColor(Color.parseColor("#FFF3D6"))
            textSize = 11f
        }
        val balanceTv = TextView(this).apply {
            text = FormatAndSecurityUtils.formatVnd(balanceValue)
            setTextColor(Color.WHITE)
            textSize = 22f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, (2 * dp).toInt(), 0, (2 * dp).toInt())
        }
        card.addView(labelTv)
        card.addView(balanceTv)

        return card
    }

    private fun buildActionTile(iconRes: Int, label: String, onClick: () -> Unit): LinearLayout {
        val dp = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_card_rounded)
            val padV = (12 * dp).toInt()
            val padH = (8 * dp).toInt()
            setPadding(padH, padV, padH, padV)
            isClickable = true
            isFocusable = true
            val outValue = android.util.TypedValue()
            context.theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
            setBackgroundResource(R.drawable.bg_card_rounded)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (6 * dp).toInt()
            }
            val iconView = ImageView(context).apply {
                setImageResource(iconRes)
                setColorFilter(ContextCompat.getColor(context, R.color.bank_primary))
                layoutParams = LinearLayout.LayoutParams((22 * dp).toInt(), (22 * dp).toInt())
            }
            val textView = TextView(context).apply {
                text = label
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(context, R.color.bank_text_primary))
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, (6 * dp).toInt(), 0, 0)
            }
            addView(iconView)
            addView(textView)
            setOnClickListener { onClick() }
        }
    }

    private fun wrapWithSectionMargin(): LinearLayout {
        val dp = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (20 * dp).toInt()
            }
        }
    }

    private fun buildCheckingCard(acc: BankAccount): LinearLayout {
        val dp = resources.displayMetrics.density
        val wrapper = wrapWithSectionMargin()

        val visualCard = buildVisualBankCard(
            acc = acc,
            typeTitle = "Tài khoản Thanh toán",
            balanceLabel = "Số dư khả dụng",
            balanceValue = acc.balance,
            cardBgRes = R.drawable.bg_card_checking_metallic
        )
        val openDateTv = TextView(this).apply {
            text = "Chủ thẻ: ${acc.ownerName} • Mở ngày ${FormatAndSecurityUtils.formatTimestamp(acc.createdAt).substringBefore(" ")}"
            setTextColor(Color.parseColor("#FFF3D6"))
            textSize = 11f
            setPadding(0, (8 * dp).toInt(), 0, 0)
        }
        visualCard.addView(openDateTv)
        wrapper.addView(visualCard)

        // 3 Icon Action Tiles under card (MB Card screen style)
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (10 * dp).toInt(), 0, 0)
        }
        actionRow.addView(buildActionTile(R.drawable.ic_swap_horiz, "Chuyển tiền") {
            startActivity(Intent(this, TransferActivity::class.java))
        })
        actionRow.addView(buildActionTile(R.drawable.ic_deposit, "Nạp / Rút") {
            startActivity(Intent(this, DepositWithdrawActivity::class.java))
        })
        actionRow.addView(buildActionTile(R.drawable.ic_history, "Lịch sử") {
            startActivity(Intent(this, TransactionHistoryActivity::class.java))
        }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
        })
        wrapper.addView(actionRow)
        return wrapper
    }

    private fun buildSavingCard(acc: BankAccount): LinearLayout {
        val dp = resources.displayMetrics.density
        val wrapper = wrapWithSectionMargin()
        val accountService = DemoSessionProvider.accountService
        val savingDetail = accountService.getSavingDetail(acc.accountId)
        val rate = savingDetail?.let { accountService.getSavingRateById(it.rateId) }

        val visualCard = buildVisualBankCard(
            acc = acc,
            typeTitle = "Sổ Tiết kiệm trực tuyến",
            balanceLabel = "Số tiền gửi gốc",
            balanceValue = acc.balance,
            cardBgRes = R.drawable.bg_card_saving_emerald
        )
        if (savingDetail != null && rate != null) {
            val rateRow = TextView(this).apply {
                text = "Kỳ hạn ${rate.termMonths} tháng • Lãi suất ${rate.interestRate}%/năm • +${FormatAndSecurityUtils.formatVnd(savingDetail.monthlyProfit)}/tháng"
                setTextColor(Color.parseColor("#CCFBF1"))
                textSize = 11f
                setPadding(0, (8 * dp).toInt(), 0, 0)
            }
            visualCard.addView(rateRow)
        }
        wrapper.addView(visualCard)

        // Detail white card + action tiles
        if (savingDetail != null && rate != null) {
            val infoCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card_rounded)
                val pad = (14 * dp).toInt()
                setPadding(pad, pad, pad, pad)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = (10 * dp).toInt()
                }
            }
            infoCard.addView(TextView(this).apply {
                text = "Đáo hạn: ${FormatAndSecurityUtils.formatTimestamp(savingDetail.maturityDate)} • Tự động tái tục: ${if (savingDetail.autoRenew) "Bật" else "Tắt"}"
                setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.bank_text_secondary))
                textSize = 12f
            })
            wrapper.addView(infoCard)
        }

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (10 * dp).toInt(), 0, 0)
        }
        actionRow.addView(buildActionTile(R.drawable.ic_deposit, "Gửi thêm tiền") {
            startActivity(Intent(this, DepositWithdrawActivity::class.java))
        })
        actionRow.addView(buildActionTile(R.drawable.ic_history, "Lịch sử gửi") {
            startActivity(Intent(this, TransactionHistoryActivity::class.java))
        }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
        })
        wrapper.addView(actionRow)
        return wrapper
    }

    private fun buildMortgageCard(acc: BankAccount): LinearLayout {
        val dp = resources.displayMetrics.density
        val wrapper = wrapWithSectionMargin()
        val detail = DemoSessionProvider.accountService.getMortgageDetail(acc.accountId)

        val visualCard = buildVisualBankCard(
            acc = acc,
            typeTitle = "Khoản vay thế chấp",
            balanceLabel = "Dư nợ còn lại",
            balanceValue = detail?.remainingDebt ?: acc.balance,
            cardBgRes = R.drawable.bg_card_mortgage_obsidian
        )
        if (detail != null) {
            val unit = if (detail.paymentFrequency == PaymentFrequency.MONTHLY) "tháng" else "2 tuần"
            val subTv = TextView(this).apply {
                text = "Kỳ hạn ${detail.termMonths} tháng • Lãi suất ${detail.interestRate}%/năm • Trả ${FormatAndSecurityUtils.formatVnd(detail.paymentAmount)}/$unit"
                setTextColor(Color.parseColor("#CBD5E1"))
                textSize = 11f
                setPadding(0, (8 * dp).toInt(), 0, 0)
            }
            visualCard.addView(subTv)
        }
        wrapper.addView(visualCard)

        if (detail == null) return wrapper

        // Clean schedule summary card
        val detailCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card_rounded)
            val pad = (14 * dp).toInt()
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (10 * dp).toInt()
            }
        }
        val freqLabel = if (detail.paymentFrequency == PaymentFrequency.MONTHLY) "Hàng tháng" else "Mỗi 2 tuần"
        detailCard.addView(TextView(this).apply {
            text = "Khoản vay gốc: ${FormatAndSecurityUtils.formatVnd(detail.totalLoan)}\n" +
                "Lịch trả góp: $freqLabel • Đến hạn: ${FormatAndSecurityUtils.formatTimestamp(detail.nextDueDate).substringBefore(" ")}"
            setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.bank_text_secondary))
            textSize = 12f
            setLineSpacing(3f * dp, 1f)
        })

        val payAmt = detail.paymentAmount.min(detail.remainingDebt)
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (10 * dp).toInt(), 0, 0)
        }
        val btnToggleFreq = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            val targetFreq = if (detail.paymentFrequency == PaymentFrequency.MONTHLY) {
                PaymentFrequency.BI_WEEKLY
            } else {
                PaymentFrequency.MONTHLY
            }
            text = if (targetFreq == PaymentFrequency.BI_WEEKLY) "Trả mỗi 2 tuần" else "Trả hàng tháng"
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.bank_primary))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (6 * dp).toInt()
            }
            setOnClickListener {
                DemoSessionProvider.accountService.updateMortgagePaymentFrequency(acc.accountId, targetFreq)
                val targetName = if (targetFreq == PaymentFrequency.MONTHLY) "Hàng tháng" else "Mỗi 2 tuần"
                Toast.makeText(
                    this@AccountManagementActivity,
                    "Đã đổi lịch trả góp sang $targetName",
                    Toast.LENGTH_SHORT
                ).show()
                renderAccounts()
            }
        }
        val btnPayInstallment = MaterialButton(this).apply {
            isEnabled = detail.remainingDebt.compareTo(BigDecimal.ZERO) > 0
            text = if (isEnabled) {
                "Đóng 1 kỳ (${FormatAndSecurityUtils.formatVnd(payAmt)})"
            } else {
                "Đã tất toán"
            }
            textSize = 12f
            setBackgroundResource(R.drawable.bg_btn_gold_primary)
            backgroundTintList = null
            setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.bank_text_on_gold))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                val userAccounts = DemoSessionProvider.accountService.getAccountsByUserId(acc.userId)
                val checkingAcc = userAccounts.firstOrNull {
                    it.accountType == AccountType.CHECKING && it.canTransact()
                }
                if (checkingAcc == null) {
                    Toast.makeText(
                        this@AccountManagementActivity,
                        "Không tìm thấy tài khoản thanh toán đang hoạt động",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setOnClickListener
                }
                AlertDialog.Builder(this@AccountManagementActivity)
                    .setTitle("Thanh toán kỳ hạn khoản vay")
                    .setMessage(
                        "Thanh toán ${FormatAndSecurityUtils.formatVnd(payAmt)} từ tài khoản thanh toán ${checkingAcc.accountNumber}?\n" +
                            "Số dư hiện tại: ${FormatAndSecurityUtils.formatVnd(checkingAcc.balance)}"
                    )
                    .setPositiveButton("Xác nhận") { _, _ ->
                        try {
                            val updated = DemoSessionProvider.accountService.payMortgageInstallment(
                                mortgageAccId = acc.accountId,
                                sourceAccId = checkingAcc.accountId
                            )
                            Toast.makeText(
                                this@AccountManagementActivity,
                                "Đã thanh toán 1 kỳ! Dư nợ còn lại: ${FormatAndSecurityUtils.formatVnd(updated.remainingDebt)}",
                                Toast.LENGTH_LONG
                            ).show()
                            renderAccounts()
                        } catch (e: IllegalArgumentException) {
                            Toast.makeText(this@AccountManagementActivity, "Lỗi: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                    .setNegativeButton("Hủy", null)
                    .show()
            }
        }
        btnRow.addView(btnToggleFreq)
        btnRow.addView(btnPayInstallment)
        detailCard.addView(btnRow)
        wrapper.addView(detailCard)
        return wrapper
    }
}
