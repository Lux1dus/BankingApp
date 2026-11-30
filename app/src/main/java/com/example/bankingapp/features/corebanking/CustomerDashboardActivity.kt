package com.example.bankingapp.features.corebanking

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.View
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
import com.example.bankingapp.common.model.AccountType
import com.example.bankingapp.common.utils.AvatarStorageHelper
import com.example.bankingapp.common.utils.FormatAndSecurityUtils
import com.example.bankingapp.common.utils.ThemePreferenceManager
import com.example.bankingapp.features.chatbot.ChatbotActivity
import com.example.bankingapp.features.navigation.BranchMapActivity
import com.example.bankingapp.features.security.EkycActivity
import com.example.bankingapp.features.security.EkycStatus
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.example.bankingapp.features.transactions.DepositWithdrawActivity
import com.example.bankingapp.features.transactions.TransactionHistoryActivity
import com.example.bankingapp.features.transactions.TransferActivity
import com.example.bankingapp.features.utilities.UtilitiesActivity
import com.example.bankingapp.features.utilities.UtilityServiceType
import com.google.android.material.button.MaterialButton
import java.math.BigDecimal

class CustomerDashboardActivity : AppCompatActivity() {

    private lateinit var txtWelcome: TextView
    private lateinit var tvAvatarInitials: TextView
    private lateinit var ivUserAvatar: ImageView
    private lateinit var tvEkycBadge: TextView
    private lateinit var tvTotalBalance: TextView
    private lateinit var tvCheckingCompact: TextView
    private lateinit var tvSavingCompact: TextView
    private lateinit var tvBannerSavingSubtitle: TextView
    private lateinit var cardMortgageStrip: LinearLayout
    private lateinit var tvMortgageSummary: TextView
    private lateinit var btnToggleBalance: ImageView
    private lateinit var btnToggleTheme: ImageView

    private var isBalanceHidden = false

    private val captureAvatarLauncher = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap: Bitmap? ->
        val user = AuthService.currentUser ?: return@registerForActivityResult
        if (bitmap != null) {
            AvatarStorageHelper.saveAvatarBitmap(this, user.userId, bitmap)
            refreshAvatar(user.userId, user.fullName)
            Toast.makeText(this, "Đã cập nhật ảnh đại diện từ máy ảnh", Toast.LENGTH_SHORT).show()
        }
    }

    private val pickAvatarLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val user = AuthService.currentUser ?: return@registerForActivityResult
        if (uri != null) {
            val saved = AvatarStorageHelper.saveAvatarFromUri(this, user.userId, uri)
            if (saved != null) {
                refreshAvatar(user.userId, user.fullName)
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
        tvAvatarInitials = findViewById(R.id.tvAvatarInitials)
        ivUserAvatar = findViewById(R.id.ivUserAvatar)
        tvEkycBadge = findViewById(R.id.tvCustomerEkycBadge)
        tvTotalBalance = findViewById(R.id.tvTotalBalance)
        tvCheckingCompact = findViewById(R.id.tvCheckingCompact)
        tvSavingCompact = findViewById(R.id.tvSavingCompact)
        tvBannerSavingSubtitle = findViewById(R.id.tvBannerSavingSubtitle)
        cardMortgageStrip = findViewById(R.id.cardMortgageStrip)
        tvMortgageSummary = findViewById(R.id.tvMortgageSummary)
        btnToggleBalance = findViewById(R.id.btnToggleBalance)
        btnToggleTheme = findViewById(R.id.btnToggleTheme)

        updateThemeIcon()
        btnToggleTheme.setOnClickListener {
            ThemePreferenceManager.toggleTheme(this)
            updateThemeIcon()
        }

        btnToggleBalance.setOnClickListener {
            isBalanceHidden = !isBalanceHidden
            refreshDashboardData()
        }

        val openAccounts = { startActivity(Intent(this, AccountManagementActivity::class.java)) }
        val openTransfer = { startActivity(Intent(this, TransferActivity::class.java)) }
        val openUtilities = { type: UtilityServiceType? ->
            val intent = Intent(this, UtilitiesActivity::class.java)
            if (type != null) {
                intent.putExtra(UtilitiesActivity.EXTRA_PRESELECT_TYPE, type.name)
            }
            startActivity(intent)
        }
        val openProfile = { startActivity(Intent(this, CustomerProfileActivity::class.java)) }
        val openChatbot = { startActivity(Intent(this, ChatbotActivity::class.java)) }
        val openHistory = { startActivity(Intent(this, TransactionHistoryActivity::class.java)) }
        val openMap = { startActivity(Intent(this, BranchMapActivity::class.java)) }
        val openEkyc = { startActivity(Intent(this, EkycActivity::class.java)) }

        findViewById<LinearLayout>(R.id.containerAvatarPicker).setOnClickListener {
            showAvatarActionSheet()
        }

        findViewById<ImageView>(R.id.btnTopChatbot).setOnClickListener { openChatbot() }
        findViewById<ImageView>(R.id.btnTopHistory).setOnClickListener { openHistory() }
        findViewById<ImageView>(R.id.btnTopProfile).setOnClickListener { openProfile() }
        findViewById<LinearLayout>(R.id.cardBalanceSummary).setOnClickListener { openAccounts() }
        tvEkycBadge.setOnClickListener { openEkyc() }

        // 4 Primary Quick Actions
        findViewById<LinearLayout>(R.id.cardTransfer).setOnClickListener { openTransfer() }
        findViewById<LinearLayout>(R.id.cardDepositWithdraw).setOnClickListener {
            startActivity(Intent(this, DepositWithdrawActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardQuickTopup).setOnClickListener {
            openUtilities(UtilityServiceType.PHONE_TOPUP)
        }
        findViewById<LinearLayout>(R.id.cardAccountManagement).setOnClickListener { openAccounts() }

        // Horizontal Banners
        findViewById<LinearLayout>(R.id.bannerSaving).setOnClickListener { openAccounts() }
        findViewById<LinearLayout>(R.id.bannerChatbot).setOnClickListener { openChatbot() }
        findViewById<LinearLayout>(R.id.bannerMap).setOnClickListener { openMap() }

        // 4x2 Services Grid
        findViewById<LinearLayout>(R.id.tileElec).setOnClickListener { openUtilities(UtilityServiceType.ELECTRICITY) }
        findViewById<LinearLayout>(R.id.tileWater).setOnClickListener { openUtilities(UtilityServiceType.WATER) }
        findViewById<LinearLayout>(R.id.tileFlight).setOnClickListener { openUtilities(UtilityServiceType.FLIGHT) }
        findViewById<LinearLayout>(R.id.tileMovie).setOnClickListener { openUtilities(UtilityServiceType.MOVIE) }
        findViewById<LinearLayout>(R.id.tileHotel).setOnClickListener { openUtilities(UtilityServiceType.HOTEL) }
        findViewById<LinearLayout>(R.id.tileShop).setOnClickListener { openUtilities(UtilityServiceType.ECOMMERCE) }
        findViewById<LinearLayout>(R.id.cardBranchMap).setOnClickListener { openMap() }
        findViewById<LinearLayout>(R.id.cardCustomerEkyc).setOnClickListener { openEkyc() }

        // Management & Support Row
        findViewById<LinearLayout>(R.id.cardHistory).setOnClickListener { openHistory() }
        findViewById<LinearLayout>(R.id.cardUtilities).setOnClickListener { openUtilities(null) }
        findViewById<LinearLayout>(R.id.cardChatbot).setOnClickListener { openChatbot() }
        findViewById<LinearLayout>(R.id.cardCustomerProfile).setOnClickListener { openProfile() }
        cardMortgageStrip.setOnClickListener { openAccounts() }

        // Floating Bottom Nav
        findViewById<LinearLayout>(R.id.navAccounts).setOnClickListener { openAccounts() }
        findViewById<LinearLayout>(R.id.navTransfer).setOnClickListener { openTransfer() }
        findViewById<LinearLayout>(R.id.navUtilities).setOnClickListener { openUtilities(null) }
        findViewById<LinearLayout>(R.id.navProfile).setOnClickListener { openProfile() }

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

        findViewById<MaterialButton>(R.id.btnLogout).setOnClickListener {
            AuthService.logout()
            goToLogin()
        }

        refreshDashboardData()
    }

    override fun onResume() {
        super.onResume()
        updateThemeIcon()
        refreshDashboardData()
    }

    private fun updateThemeIcon() {
        val isDark = ThemePreferenceManager.isDarkMode(this)
        btnToggleTheme.setImageResource(if (isDark) R.drawable.ic_sun else R.drawable.ic_moon)
    }

    private fun showAvatarActionSheet() {
        val options = arrayOf("Chụp ảnh trực tiếp", "Tải ảnh từ thư viện", "Mở hồ sơ cá nhân")
        AlertDialog.Builder(this)
            .setTitle("Ảnh đại diện BakaBank")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> try {
                        captureAvatarLauncher.launch(null)
                    } catch (_: Exception) {
                        Toast.makeText(this, "Thiết bị chưa sẵn sàng camera", Toast.LENGTH_SHORT).show()
                    }
                    1 -> pickAvatarLauncher.launch("image/*")
                    2 -> startActivity(Intent(this, CustomerProfileActivity::class.java))
                }
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun refreshAvatar(userId: String, fullName: String) {
        val initials = FormatAndSecurityUtils.extractInitials(fullName, "KH")
        AvatarStorageHelper.bindAvatar(this, userId, ivUserAvatar, tvAvatarInitials, initials)
    }

    private fun refreshDashboardData() {
        val user = AuthService.currentUser ?: return
        txtWelcome.text = "Xin chào, ${user.fullName}"
        refreshAvatar(user.userId, user.fullName)

        val accountService = DemoSessionProvider.accountService
        val userAccounts = accountService.getAccountsByUserId(user.userId)
        val checkingTotal = userAccounts
            .filter { it.accountType == AccountType.CHECKING }
            .fold(BigDecimal.ZERO) { acc, item -> acc + item.balance }
        val savingTotal = userAccounts
            .filter { it.accountType == AccountType.SAVING }
            .fold(BigDecimal.ZERO) { acc, item -> acc + item.balance }
        val combinedTotal = checkingTotal + savingTotal

        if (isBalanceHidden) {
            btnToggleBalance.setImageResource(R.drawable.ic_eye_off)
            tvTotalBalance.text = "*** *** VNĐ"
            tvCheckingCompact.text = "Thanh toán: ***"
            tvSavingCompact.text = "Tiết kiệm: ***"
        } else {
            btnToggleBalance.setImageResource(R.drawable.ic_eye_open)
            tvTotalBalance.text = FormatAndSecurityUtils.formatVnd(combinedTotal)
            tvCheckingCompact.text = "Thanh toán: ${FormatAndSecurityUtils.formatVnd(checkingTotal)}"
            tvSavingCompact.text = "Tiết kiệm: ${FormatAndSecurityUtils.formatVnd(savingTotal)}"
        }

        val rate12 = accountService.getSavingRateById("RATE_12M")?.interestRate ?: BigDecimal("6.5")
        tvBannerSavingSubtitle.text = "Lãi suất đến ${rate12.stripTrailingZeros().toPlainString()}%/năm"

        val mortgage = userAccounts.firstOrNull { it.accountType == AccountType.MORTGAGE }
        if (mortgage != null) {
            val detail = accountService.getMortgageDetail(mortgage.accountId)
            cardMortgageStrip.visibility = View.VISIBLE
            tvMortgageSummary.text = if (detail != null) {
                val unit = if (detail.paymentFrequency == PaymentFrequency.MONTHLY) "tháng" else "2 tuần"
                "Khoản vay còn ${FormatAndSecurityUtils.formatVnd(detail.remainingDebt)} • Kỳ trả ${FormatAndSecurityUtils.formatVnd(detail.paymentAmount)}/$unit"
            } else {
                "Khoản vay hiện tại: ${FormatAndSecurityUtils.formatVnd(mortgage.balance)}"
            }
        } else {
            cardMortgageStrip.visibility = View.GONE
        }

        val latestEkyc = DemoSessionProvider.securityService.getLatestEkycForUser(DemoSessionProvider.activeCustomerId())
        when (latestEkyc?.status) {
            EkycStatus.APPROVED -> {
                tvEkycBadge.text = "Đã định danh"
                tvEkycBadge.setBackgroundResource(R.drawable.bg_badge_success)
                tvEkycBadge.setTextColor(ContextCompat.getColor(this, R.color.status_success_text))
            }
            EkycStatus.REJECTED -> {
                tvEkycBadge.text = "Cần bổ sung"
                tvEkycBadge.setBackgroundResource(R.drawable.bg_badge_error)
                tvEkycBadge.setTextColor(ContextCompat.getColor(this, R.color.status_error_text))
            }
            EkycStatus.PENDING -> {
                tvEkycBadge.text = "Chờ duyệt"
                tvEkycBadge.setBackgroundResource(R.drawable.bg_badge_warning)
                tvEkycBadge.setTextColor(ContextCompat.getColor(this, R.color.status_warning_text))
            }
            null -> {
                tvEkycBadge.text = "Chưa định danh"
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
