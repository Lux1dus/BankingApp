package com.example.bankingapp.features.corebanking

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.bankingapp.R
import com.example.bankingapp.common.utils.AvatarStorageHelper
import com.example.bankingapp.common.utils.FormatAndSecurityUtils
import com.example.bankingapp.common.utils.ThemePreferenceManager
import com.example.bankingapp.features.security.AuditLogActivity
import com.example.bankingapp.features.security.EkycStatus
import com.example.bankingapp.features.security.OfficerEkycReviewActivity
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.example.bankingapp.features.transactions.TransactionHistoryActivity
import com.google.android.material.button.MaterialButton

class OfficerDashboardActivity : AppCompatActivity() {

    private lateinit var tvPendingEkycBadge: TextView
    private lateinit var tvKpiCustomers: TextView
    private lateinit var tvKpiPendingEkyc: TextView
    private lateinit var tvKpiRate12m: TextView
    private lateinit var tvKpiTxCount: TextView
    private lateinit var tvOfficerLogCountSubtitle: TextView
    private lateinit var tvOfficerAvatar: TextView
    private lateinit var ivOfficerAvatar: ImageView
    private lateinit var btnToggleTheme: ImageView

    private val captureAvatarLauncher = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap: Bitmap? ->
        val user = AuthService.currentUser ?: return@registerForActivityResult
        if (bitmap != null) {
            AvatarStorageHelper.saveAvatarBitmap(this, user.userId, bitmap)
            refreshOfficerStats()
            Toast.makeText(this, "Đã cập nhật ảnh đại diện từ máy ảnh", Toast.LENGTH_SHORT).show()
        }
    }

    private val uploadAvatarLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val user = AuthService.currentUser ?: return@registerForActivityResult
        if (uri != null) {
            val saved = AvatarStorageHelper.saveAvatarFromUri(this, user.userId, uri)
            if (saved != null) {
                refreshOfficerStats()
                Toast.makeText(this, "Đã tải ảnh đại diện thành công", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Không thể đọc ảnh đã chọn", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemePreferenceManager.applySavedTheme(this)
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
        findViewById<TextView>(R.id.tvOfficerRoleInfo).text = "BakaBank • Chuyên viên (${user.username})"

        tvOfficerAvatar = findViewById(R.id.tvOfficerAvatar)
        ivOfficerAvatar = findViewById(R.id.ivOfficerAvatar)
        tvPendingEkycBadge = findViewById(R.id.tvPendingEkycBadge)
        tvKpiCustomers = findViewById(R.id.tvKpiCustomers)
        tvKpiPendingEkyc = findViewById(R.id.tvKpiPendingEkyc)
        tvKpiRate12m = findViewById(R.id.tvKpiRate12m)
        tvKpiTxCount = findViewById(R.id.tvKpiTxCount)
        tvOfficerLogCountSubtitle = findViewById(R.id.tvOfficerLogCountSubtitle)
        btnToggleTheme = findViewById(R.id.btnToggleTheme)

        updateThemeIcon()
        btnToggleTheme.setOnClickListener {
            ThemePreferenceManager.toggleTheme(this)
            updateThemeIcon()
        }

        findViewById<FrameLayout>(R.id.containerOfficerAvatar).setOnClickListener {
            val options = arrayOf("Chụp ảnh trực tiếp", "Tải ảnh từ thư viện")
            AlertDialog.Builder(this)
                .setTitle("Ảnh đại diện BakaBank")
                .setItems(options) { _, which ->
                    when (which) {
                        0 -> try {
                            captureAvatarLauncher.launch(null)
                        } catch (_: Exception) {
                            Toast.makeText(this, "Thiết bị chưa sẵn sàng camera", Toast.LENGTH_SHORT).show()
                        }
                        1 -> uploadAvatarLauncher.launch("image/*")
                    }
                }
                .setNegativeButton("Đóng", null)
                .show()
        }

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

        findViewById<MaterialButton>(R.id.btnLogout).setOnClickListener {
            AuthService.logout()
            goToLogin()
        }

        refreshOfficerStats()
    }

    override fun onResume() {
        super.onResume()
        updateThemeIcon()
        refreshOfficerStats()
    }

    private fun updateThemeIcon() {
        val isDark = ThemePreferenceManager.isDarkMode(this)
        btnToggleTheme.setImageResource(if (isDark) R.drawable.ic_sun else R.drawable.ic_moon)
    }

    private fun refreshOfficerStats() {
        val user = AuthService.currentUser
        if (user != null) {
            val initials = FormatAndSecurityUtils.extractInitials(user.fullName, "CV")
            AvatarStorageHelper.bindAvatar(this, user.userId, ivOfficerAvatar, tvOfficerAvatar, initials)
        }

        val pendingCount = DemoSessionProvider.securityService
            .getAllEkycList()
            .count { it.status == EkycStatus.PENDING }
        val customerCount = AuthService.getAllCustomers().size
        val rate12 = DemoSessionProvider.accountService.getSavingRateById("RATE_12M")?.interestRate?.stripTrailingZeros()?.toPlainString() ?: "6.5"
        val txCount = DemoSessionProvider.transactionService.getAllTransactions().size
        val logCount = DemoSessionProvider.securityService.getAuditLogs().size

        tvKpiCustomers.text = customerCount.toString()
        tvKpiPendingEkyc.text = pendingCount.toString()
        tvKpiRate12m.text = "$rate12%"
        tvKpiTxCount.text = txCount.toString()
        tvOfficerLogCountSubtitle.text = "Theo dõi $logCount sự kiện bảo mật hệ thống"

        tvPendingEkycBadge.text = if (pendingCount > 0) "$pendingCount chờ duyệt" else "Đã duyệt hết"
        if (pendingCount > 0) {
            tvPendingEkycBadge.setBackgroundResource(R.drawable.bg_badge_warning)
            tvPendingEkycBadge.setTextColor(ContextCompat.getColor(this, R.color.status_warning_text))
        } else {
            tvPendingEkycBadge.setBackgroundResource(R.drawable.bg_badge_success)
            tvPendingEkycBadge.setTextColor(ContextCompat.getColor(this, R.color.status_success_text))
        }
    }

    private fun goToLogin() {
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }
}
