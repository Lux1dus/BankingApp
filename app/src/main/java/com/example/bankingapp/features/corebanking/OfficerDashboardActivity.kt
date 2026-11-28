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
import com.example.bankingapp.features.security.AuditLogActivity
import com.example.bankingapp.features.security.EkycStatus
import com.example.bankingapp.features.security.OfficerEkycReviewActivity
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.example.bankingapp.features.transactions.TransactionHistoryActivity
import com.google.android.material.button.MaterialButton

class OfficerDashboardActivity : AppCompatActivity() {

    private lateinit var tvPendingEkycBadge: TextView
    private lateinit var tvOfficerStats: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_officer_dashboard)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val user = AuthService.currentUser
        if (user == null || !user.isOfficer()) {
            goToLogin()
            return
        }

        findViewById<TextView>(R.id.txtWelcome).text = "Xin chào, ${user.fullName}"
        findViewById<TextView>(R.id.tvOfficerRoleInfo).text =
            "Vai trò: Bank Officer • ID: ${user.userId}"

        tvPendingEkycBadge = findViewById(R.id.tvPendingEkycBadge)
        tvOfficerStats = findViewById(R.id.tvOfficerStats)

        findViewById<LinearLayout>(R.id.cardOfficerCustomerManagement).setOnClickListener {
            startActivity(Intent(this, OfficerCustomerManagementActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardOfficerSavingRates).setOnClickListener {
            startActivity(Intent(this, OfficerSavingRatesActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardOfficerEkycReview).setOnClickListener {
            startActivity(Intent(this, OfficerEkycReviewActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardOfficerAuditLogs).setOnClickListener {
            startActivity(Intent(this, AuditLogActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardOfficerTxHistory).setOnClickListener {
            startActivity(Intent(this, TransactionHistoryActivity::class.java))
        }

        findViewById<MaterialButton>(R.id.btnResetDemo).setOnClickListener {
            DemoSessionProvider.resetDemoData()
            refreshOfficerStats()
            Toast.makeText(this, "Đã khôi phục dữ liệu mẫu ban đầu", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnLogout).setOnClickListener {
            AuthService.logout()
            goToLogin()
        }

        refreshOfficerStats()
    }

    override fun onResume() {
        super.onResume()
        refreshOfficerStats()
    }

    private fun refreshOfficerStats() {
        val pendingCount = DemoSessionProvider.securityService
            .getAllEkycList()
            .count { it.status == EkycStatus.PENDING }
        val customerCount = AuthService.getAllCustomers().size
        val rate12 = DemoSessionProvider.accountService.getSavingRateById("RATE_12M")?.interestRate ?: "6.5"
        val txCount = DemoSessionProvider.transactionService.getAllTransactions().size
        val logCount = DemoSessionProvider.securityService.getAuditLogs().size

        tvPendingEkycBadge.text = "eKYC chờ duyệt: $pendingCount"
        if (pendingCount > 0) {
            tvPendingEkycBadge.setBackgroundResource(R.drawable.bg_badge_warning)
            tvPendingEkycBadge.setTextColor(ContextCompat.getColor(this, R.color.status_warning_text))
        } else {
            tvPendingEkycBadge.setBackgroundResource(R.drawable.bg_badge_success)
            tvPendingEkycBadge.setTextColor(ContextCompat.getColor(this, R.color.status_success_text))
        }
        tvOfficerStats.text =
            "Khách hàng: $customerCount • Lãi suất 12T: $rate12%/năm\n" +
            "Giao dịch: $txCount • Nhật ký bảo mật: $logCount\n" +
            DemoSessionProvider.getDbSummaryText()
    }

    private fun goToLogin() {
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }
}
