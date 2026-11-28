package com.example.bankingapp.features.corebanking

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.bankingapp.R
import com.example.bankingapp.common.model.AccountType
import com.example.bankingapp.common.utils.FormatAndSecurityUtils
import com.example.bankingapp.features.chatbot.ChatbotActivity
import com.example.bankingapp.features.navigation.BranchMapActivity
import com.example.bankingapp.features.security.EkycActivity
import com.example.bankingapp.features.security.EkycStatus
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.example.bankingapp.features.transactions.DepositWithdrawActivity
import com.example.bankingapp.features.transactions.TransactionHistoryActivity
import com.example.bankingapp.features.transactions.TransferActivity
import com.example.bankingapp.features.utilities.UtilitiesActivity
import com.google.android.material.button.MaterialButton

class CustomerDashboardActivity : AppCompatActivity() {

    private lateinit var txtWelcome: TextView
    private lateinit var tvCustomerRoleInfo: TextView
    private lateinit var tvEkycBadge: TextView
    private lateinit var tvCheckingBalance: TextView
    private lateinit var tvSavingBalance: TextView
    private lateinit var tvMortgageSummary: TextView
    private lateinit var tvReceiverBalance: TextView
    private lateinit var tvCustomerDbStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_customer_dashboard)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val user = AuthService.currentUser
        if (user == null || user.isOfficer()) {
            goToLogin()
            return
        }

        txtWelcome = findViewById(R.id.txtWelcome)
        tvCustomerRoleInfo = findViewById(R.id.tvCustomerRoleInfo)
        tvEkycBadge = findViewById(R.id.tvCustomerEkycBadge)
        tvCheckingBalance = findViewById(R.id.tvCheckingBalance)
        tvSavingBalance = findViewById(R.id.tvSavingBalance)
        tvMortgageSummary = findViewById(R.id.tvMortgageSummary)
        tvReceiverBalance = findViewById(R.id.tvReceiverBalance)
        tvCustomerDbStatus = findViewById(R.id.tvCustomerDbStatus)

        findViewById<LinearLayout>(R.id.cardAccountManagement).setOnClickListener {
            startActivity(Intent(this, AccountManagementActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardCustomerProfile).setOnClickListener {
            startActivity(Intent(this, CustomerProfileActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardDepositWithdraw).setOnClickListener {
            startActivity(Intent(this, DepositWithdrawActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardTransfer).setOnClickListener {
            startActivity(Intent(this, TransferActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardHistory).setOnClickListener {
            startActivity(Intent(this, TransactionHistoryActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardCustomerEkyc).setOnClickListener {
            startActivity(Intent(this, EkycActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardUtilities).setOnClickListener {
            startActivity(Intent(this, UtilitiesActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardBranchMap).setOnClickListener {
            startActivity(Intent(this, BranchMapActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardChatbot).setOnClickListener {
            startActivity(Intent(this, ChatbotActivity::class.java))
        }

        findViewById<MaterialButton>(R.id.btnResetDemo).setOnClickListener {
            DemoSessionProvider.resetDemoData()
            if (AuthService.currentUser == null) {
                Toast.makeText(this, "Đã khôi phục dữ liệu mẫu — vui lòng đăng nhập lại", Toast.LENGTH_SHORT).show()
                goToLogin()
                return@setOnClickListener
            }
            refreshDashboardData()
            Toast.makeText(this, "Đã khôi phục dữ liệu mẫu ban đầu", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnLogout).setOnClickListener {
            AuthService.logout()
            goToLogin()
        }

        refreshDashboardData()
    }

    override fun onResume() {
        super.onResume()
        refreshDashboardData()
    }

    private fun refreshDashboardData() {
        val user = AuthService.currentUser ?: return
        txtWelcome.text = "Xin chào, ${user.fullName}"
        tvCustomerRoleInfo.text =
            "Vai trò: Khách hàng • ID: ${user.userId} • Ngưỡng Biometric: 10,000,000 VNĐ"

        val accountService = DemoSessionProvider.accountService
        val userAccounts = accountService.getAccountsByUserId(user.userId)
        val checking = userAccounts.firstOrNull { it.accountType == AccountType.CHECKING }
        val saving = userAccounts.firstOrNull { it.accountType == AccountType.SAVING }
        val mortgage = userAccounts.firstOrNull { it.accountType == AccountType.MORTGAGE }
        val sampleReceiverId = if (user.userId == "user_cust_02") "acc_checking_01" else "acc_checking_02"
        val receiver = accountService.getAccountById(sampleReceiverId)

        tvCheckingBalance.text = if (checking != null) {
            val statusSuffix = if (!checking.canTransact()) " [${checking.status.name}]" else ""
            "• Checking (${checking.accountNumber}): ${FormatAndSecurityUtils.formatVnd(checking.balance)}$statusSuffix"
        } else {
            "• Checking: Chưa có tài khoản"
        }

        if (saving != null) {
            val savingDetail = accountService.getSavingDetail(saving.accountId)
            val rate = savingDetail?.let { accountService.getSavingRateById(it.rateId) }
            val extra = if (savingDetail != null && rate != null) {
                " (${rate.interestRate}%/năm | +${FormatAndSecurityUtils.formatVnd(savingDetail.monthlyProfit)}/tháng)"
            } else {
                ""
            }
            tvSavingBalance.text = "• Saving (${saving.accountNumber}): ${FormatAndSecurityUtils.formatVnd(saving.balance)}$extra"
        } else {
            tvSavingBalance.text = "• Saving: Chưa có sổ tiết kiệm"
        }

        if (mortgage != null) {
            val detail = accountService.getMortgageDetail(mortgage.accountId)
            tvMortgageSummary.text = if (detail != null) {
                val unit = if (detail.paymentFrequency == PaymentFrequency.MONTHLY) "tháng" else "2 tuần"
                "• Mortgage (${mortgage.accountNumber}): Dư nợ ${FormatAndSecurityUtils.formatVnd(detail.remainingDebt)} | Trả ${FormatAndSecurityUtils.formatVnd(detail.paymentAmount)}/$unit"
            } else {
                "• Mortgage (${mortgage.accountNumber}): ${FormatAndSecurityUtils.formatVnd(mortgage.balance)}"
            }
        } else {
            tvMortgageSummary.text = "• Mortgage: Không có khoản vay"
        }

        if (receiver != null) {
            tvReceiverBalance.text = "• TK Nhận Mẫu - ${receiver.ownerName} (${receiver.accountNumber}): ${FormatAndSecurityUtils.formatVnd(receiver.balance)}"
        }

        tvCustomerDbStatus.text = DemoSessionProvider.getDbSummaryText()

        val latestEkyc = DemoSessionProvider.securityService.getLatestEkycForUser(DemoSessionProvider.activeCustomerId())
        when (latestEkyc?.status) {
            EkycStatus.APPROVED -> {
                tvEkycBadge.text = "eKYC: APPROVED"
                tvEkycBadge.setBackgroundResource(R.drawable.bg_badge_success)
                tvEkycBadge.setTextColor(ContextCompat.getColor(this, R.color.status_success_text))
            }
            EkycStatus.REJECTED -> {
                tvEkycBadge.text = "eKYC: REJECTED"
                tvEkycBadge.setBackgroundResource(R.drawable.bg_badge_error)
                tvEkycBadge.setTextColor(ContextCompat.getColor(this, R.color.status_error_text))
            }
            EkycStatus.PENDING -> {
                tvEkycBadge.text = "eKYC: PENDING"
                tvEkycBadge.setBackgroundResource(R.drawable.bg_badge_warning)
                tvEkycBadge.setTextColor(ContextCompat.getColor(this, R.color.status_warning_text))
            }
            null -> {
                tvEkycBadge.text = "eKYC: CHƯA NỘP"
                tvEkycBadge.setBackgroundResource(R.drawable.bg_badge_info)
                tvEkycBadge.setTextColor(ContextCompat.getColor(this, R.color.status_info_text))
            }
        }
    }

    private fun goToLogin() {
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }
}
