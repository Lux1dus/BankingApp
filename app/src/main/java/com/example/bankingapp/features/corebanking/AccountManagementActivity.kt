package com.example.bankingapp.features.corebanking

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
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
                text = "Không có tài khoản nào thuộc loại này."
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

    private fun buildBaseCard(acc: BankAccount, typeTitle: String, titleColorRes: Int): LinearLayout {
        val dp = resources.displayMetrics.density
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card_rounded)
            val pad = (14 * dp).toInt()
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (12 * dp).toInt()
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleTv = TextView(this).apply {
            text = "$typeTitle • ${acc.accountNumber}"
            setTextColor(ContextCompat.getColor(this@AccountManagementActivity, titleColorRes))
            textSize = 15f
            setTypeface(null, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val statusTv = TextView(this).apply {
            text = acc.status.name
            textSize = 11f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding((8 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt())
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
        return card
    }

    private fun buildCheckingCard(acc: BankAccount): LinearLayout {
        val dp = resources.displayMetrics.density
        val card = buildBaseCard(acc, "Tài khoản Thanh toán (CHECKING)", R.color.bank_primary)

        val balanceTv = TextView(this).apply {
            text = "Số dư khả dụng: ${FormatAndSecurityUtils.formatVnd(acc.balance)}"
            setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.bank_text_primary))
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, (8 * dp).toInt(), 0, (4 * dp).toInt())
        }
        val metaTv = TextView(this).apply {
            text = "Mã TK: ${acc.accountId} | Tiền tệ: ${acc.currency}\n" +
                "Ngày mở: ${FormatAndSecurityUtils.formatTimestamp(acc.createdAt)}"
            setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.bank_text_secondary))
            textSize = 12f
        }
        card.addView(balanceTv)
        card.addView(metaTv)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (10 * dp).toInt(), 0, 0)
        }
        val btnDeposit = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Nạp / Rút"
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (4 * dp).toInt()
            }
            setOnClickListener { startActivity(Intent(this@AccountManagementActivity, DepositWithdrawActivity::class.java)) }
        }
        val btnTransfer = MaterialButton(this).apply {
            text = "Chuyển tiền"
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (4 * dp).toInt()
                marginEnd = (4 * dp).toInt()
            }
            setOnClickListener { startActivity(Intent(this@AccountManagementActivity, TransferActivity::class.java)) }
        }
        val btnHistory = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Lịch sử"
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (4 * dp).toInt()
            }
            setOnClickListener { startActivity(Intent(this@AccountManagementActivity, TransactionHistoryActivity::class.java)) }
        }
        btnRow.addView(btnDeposit)
        btnRow.addView(btnTransfer)
        btnRow.addView(btnHistory)
        card.addView(btnRow)
        return card
    }

    private fun buildSavingCard(acc: BankAccount): LinearLayout {
        val dp = resources.displayMetrics.density
        val card = buildBaseCard(acc, "Tài khoản Tiết kiệm (SAVING)", R.color.bank_teal)

        val accountService = DemoSessionProvider.accountService
        val savingDetail = accountService.getSavingDetail(acc.accountId)
        val rate = savingDetail?.let { accountService.getSavingRateById(it.rateId) }

        val balanceTv = TextView(this).apply {
            text = "Số dư gốc: ${FormatAndSecurityUtils.formatVnd(acc.balance)}"
            setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.bank_teal))
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, (8 * dp).toInt(), 0, (4 * dp).toInt())
        }

        val infoStr = if (savingDetail != null && rate != null) {
            "• Kỳ hạn gửi: ${rate.termMonths} tháng (${rate.rateId})\n" +
                "• Lãi suất hiện tại: ${rate.interestRate}%/năm\n" +
                "• Lợi nhuận ước tính/tháng: ${FormatAndSecurityUtils.formatVnd(savingDetail.monthlyProfit)}\n" +
                "• Ngày đáo hạn: ${FormatAndSecurityUtils.formatTimestamp(savingDetail.maturityDate)}\n" +
                "• Tự động tái tục: ${if (savingDetail.autoRenew) "Bật" else "Tắt"}"
        } else {
            "• Lãi suất áp dụng: Theo biểu lãi suất ngân hàng\n• Tiền tệ: ${acc.currency}"
        }

        val detailTv = TextView(this).apply {
            text = infoStr
            setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.bank_text_secondary))
            textSize = 12f
            setLineSpacing(3f * dp, 1f)
        }
        card.addView(balanceTv)
        card.addView(detailTv)

        if (savingDetail != null) {
            val profitBadge = TextView(this).apply {
                text = "Lợi nhuận hàng tháng: +${FormatAndSecurityUtils.formatVnd(savingDetail.monthlyProfit)}/tháng"
                setBackgroundResource(R.drawable.bg_badge_success)
                setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.status_success_text))
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding((10 * dp).toInt(), (7 * dp).toInt(), (10 * dp).toInt(), (7 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = (8 * dp).toInt()
                }
            }
            card.addView(profitBadge)
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (10 * dp).toInt(), 0, 0)
        }
        val btnDeposit = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Nạp thêm tiền"
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (4 * dp).toInt()
            }
            setOnClickListener { startActivity(Intent(this@AccountManagementActivity, DepositWithdrawActivity::class.java)) }
        }
        val btnHistory = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Xem lịch sử"
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (4 * dp).toInt()
            }
            setOnClickListener { startActivity(Intent(this@AccountManagementActivity, TransactionHistoryActivity::class.java)) }
        }
        btnRow.addView(btnDeposit)
        btnRow.addView(btnHistory)
        card.addView(btnRow)
        return card
    }

    private fun buildMortgageCard(acc: BankAccount): LinearLayout {
        val dp = resources.displayMetrics.density
        val card = buildBaseCard(acc, "Tài khoản Vay thế chấp (MORTGAGE)", R.color.bank_accent)

        val detail = DemoSessionProvider.accountService.getMortgageDetail(acc.accountId)
        if (detail == null) {
            val tv = TextView(this).apply {
                text = "Dư nợ còn lại: ${FormatAndSecurityUtils.formatVnd(acc.balance)}"
                textSize = 14f
            }
            card.addView(tv)
            return card
        }

        val debtTv = TextView(this).apply {
            text = "Dư nợ còn lại: ${FormatAndSecurityUtils.formatVnd(detail.remainingDebt)}"
            setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.bank_accent))
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, (8 * dp).toInt(), 0, (4 * dp).toInt())
        }

        val monthlyAmt = detail.monthlyPayment()
        val biWeeklyAmt = detail.biWeeklyPayment()
        val freqLabel = if (detail.paymentFrequency == PaymentFrequency.MONTHLY) "Theo Tháng (Monthly)" else "Mỗi 2 Tuần (Bi-Weekly)"

        val infoTv = TextView(this).apply {
            text = "• Tổng khoản vay ban đầu: ${FormatAndSecurityUtils.formatVnd(detail.totalLoan)}\n" +
                "• Kỳ hạn vay: ${detail.termMonths} tháng | Lãi suất: ${detail.interestRate}%/năm\n" +
                "• Kỳ trả đang chọn: $freqLabel\n" +
                "• Số tiền trả theo Tháng: ${FormatAndSecurityUtils.formatVnd(monthlyAmt)}/tháng\n" +
                "• Số tiền trả mỗi 2 Tuần: ${FormatAndSecurityUtils.formatVnd(biWeeklyAmt)}/2 tuần\n" +
                "• Ngày đến hạn kế tiếp: ${FormatAndSecurityUtils.formatTimestamp(detail.nextDueDate)}"
            setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.bank_text_secondary))
            textSize = 12f
            setLineSpacing(3f * dp, 1f)
        }
        card.addView(debtTv)
        card.addView(infoTv)

        val activePaymentBadge = TextView(this).apply {
            val unit = if (detail.paymentFrequency == PaymentFrequency.MONTHLY) "tháng" else "2 tuần"
            text = "Kỳ thanh toán hiện hành: ${FormatAndSecurityUtils.formatVnd(detail.paymentAmount)} / $unit"
            setBackgroundResource(R.drawable.bg_badge_purple)
            setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.status_purple_text))
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding((10 * dp).toInt(), (7 * dp).toInt(), (10 * dp).toInt(), (7 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (8 * dp).toInt()
            }
        }
        card.addView(activePaymentBadge)

        val btnToggleFreq = MaterialButton(this).apply {
            val targetFreq = if (detail.paymentFrequency == PaymentFrequency.MONTHLY) {
                PaymentFrequency.BI_WEEKLY
            } else {
                PaymentFrequency.MONTHLY
            }
            text = if (targetFreq == PaymentFrequency.BI_WEEKLY) {
                "Đổi sang lịch trả Mỗi 2 Tuần (Bi-Weekly)"
            } else {
                "Đổi sang lịch trả Hàng Tháng (Monthly)"
            }
            textSize = 12f
            setBackgroundColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.bank_accent))
            setTextColor(ContextCompat.getColor(this@AccountManagementActivity, R.color.white))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (8 * dp).toInt()
            }
            setOnClickListener {
                DemoSessionProvider.accountService.updateMortgagePaymentFrequency(acc.accountId, targetFreq)
                Toast.makeText(
                    this@AccountManagementActivity,
                    "Đã đổi lịch trả góp sang ${targetFreq.name}",
                    Toast.LENGTH_SHORT
                ).show()
                renderAccounts()
            }
        }
        card.addView(btnToggleFreq)

        val btnPayInstallment = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            val payAmt = detail.paymentAmount.min(detail.remainingDebt)
            isEnabled = detail.remainingDebt.compareTo(BigDecimal.ZERO) > 0
            text = if (isEnabled) {
                "Thanh toán 1 kỳ (${FormatAndSecurityUtils.formatVnd(payAmt)}) từ TK Checking"
            } else {
                "Đã tất toán hoàn toàn khoản vay"
            }
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (6 * dp).toInt()
            }
            setOnClickListener {
                val userAccounts = DemoSessionProvider.accountService.getAccountsByUserId(acc.userId)
                val checkingAcc = userAccounts.firstOrNull {
                    it.accountType == AccountType.CHECKING && it.canTransact()
                }
                if (checkingAcc == null) {
                    Toast.makeText(
                        this@AccountManagementActivity,
                        "Không tìm thấy tài khoản Checking đang hoạt động để thanh toán",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setOnClickListener
                }
                AlertDialog.Builder(this@AccountManagementActivity)
                    .setTitle("Thanh toán 1 kỳ Mortgage")
                    .setMessage(
                        "Thanh toán ${FormatAndSecurityUtils.formatVnd(payAmt)} từ Checking (${checkingAcc.accountNumber})?\n" +
                            "Số dư Checking hiện tại: ${FormatAndSecurityUtils.formatVnd(checkingAcc.balance)}"
                    )
                    .setPositiveButton("Xác nhận thanh toán") { _, _ ->
                        try {
                            val updated = DemoSessionProvider.accountService.payMortgageInstallment(
                                mortgageAccId = acc.accountId,
                                sourceAccId = checkingAcc.accountId
                            )
                            Toast.makeText(
                                this@AccountManagementActivity,
                                "Đã trả 1 kỳ! Dư nợ còn lại: ${FormatAndSecurityUtils.formatVnd(updated.remainingDebt)}",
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
        card.addView(btnPayInstallment)
        return card
    }
}
