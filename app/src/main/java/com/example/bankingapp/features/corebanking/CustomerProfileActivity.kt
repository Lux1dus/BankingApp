package com.example.bankingapp.features.corebanking

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.bankingapp.R
import com.example.bankingapp.common.model.UserStatus
import com.example.bankingapp.common.utils.AvatarStorageHelper
import com.example.bankingapp.common.utils.FormatAndSecurityUtils
import com.example.bankingapp.common.utils.ThemePreferenceManager
import com.example.bankingapp.features.security.EkycStatus
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.google.android.material.button.MaterialButton

class CustomerProfileActivity : AppCompatActivity() {

    private lateinit var tvProfileAvatar: TextView
    private lateinit var ivProfileAvatar: ImageView
    private lateinit var tvProfileDisplayName: TextView
    private lateinit var tvProfileMeta: TextView
    private lateinit var tvProfileUserStatus: TextView
    private lateinit var tvProfileEkycStatus: TextView
    private lateinit var etProfileFullName: EditText
    private lateinit var etProfileEmail: EditText
    private lateinit var etProfilePhone: EditText
    private lateinit var tvProfileError: TextView
    private lateinit var etCurrentPassword: EditText
    private lateinit var etNewPassword: EditText
    private lateinit var etConfirmPassword: EditText
    private lateinit var tvPasswordMessage: TextView
    private lateinit var btnToggleTheme: ImageView

    private val captureAvatarLauncher = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap: Bitmap? ->
        val userId = DemoSessionProvider.activeCustomerId()
        if (bitmap != null) {
            AvatarStorageHelper.saveAvatarBitmap(this, userId, bitmap)
            bindProfileData()
            Toast.makeText(this, "Đã lưu ảnh đại diện mới từ máy ảnh", Toast.LENGTH_SHORT).show()
        }
    }

    private val uploadAvatarLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val userId = DemoSessionProvider.activeCustomerId()
        if (uri != null) {
            val saved = AvatarStorageHelper.saveAvatarFromUri(this, userId, uri)
            if (saved != null) {
                bindProfileData()
                Toast.makeText(this, "Đã tải ảnh đại diện lên thành công", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Không thể đọc tệp ảnh đã chọn", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemePreferenceManager.applySavedTheme(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_customer_profile)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        tvProfileAvatar = findViewById(R.id.tvProfileAvatar)
        ivProfileAvatar = findViewById(R.id.ivProfileAvatar)
        tvProfileDisplayName = findViewById(R.id.tvProfileDisplayName)
        tvProfileMeta = findViewById(R.id.tvProfileMeta)
        tvProfileUserStatus = findViewById(R.id.tvProfileUserStatus)
        tvProfileEkycStatus = findViewById(R.id.tvProfileEkycStatus)
        etProfileFullName = findViewById(R.id.etProfileFullName)
        etProfileEmail = findViewById(R.id.etProfileEmail)
        etProfilePhone = findViewById(R.id.etProfilePhone)
        tvProfileError = findViewById(R.id.tvProfileError)
        etCurrentPassword = findViewById(R.id.etCurrentPassword)
        etNewPassword = findViewById(R.id.etNewPassword)
        etConfirmPassword = findViewById(R.id.etConfirmPassword)
        tvPasswordMessage = findViewById(R.id.tvPasswordMessage)
        btnToggleTheme = findViewById(R.id.btnToggleTheme)

        updateThemeIcon()
        btnToggleTheme.setOnClickListener {
            ThemePreferenceManager.toggleTheme(this)
            updateThemeIcon()
        }

        findViewById<MaterialButton>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<MaterialButton>(R.id.btnCaptureAvatar).setOnClickListener { launchCameraCapture() }
        findViewById<FrameLayout>(R.id.avatarFrame).setOnClickListener { uploadAvatarLauncher.launch("image/*") }
        findViewById<MaterialButton>(R.id.btnUploadAvatar).setOnClickListener { uploadAvatarLauncher.launch("image/*") }
        findViewById<MaterialButton>(R.id.btnSaveProfile).setOnClickListener { saveProfile() }
        findViewById<MaterialButton>(R.id.btnChangePassword).setOnClickListener { changePassword() }

        bindProfileData()
    }

    override fun onResume() {
        super.onResume()
        updateThemeIcon()
        bindProfileData()
    }

    private fun updateThemeIcon() {
        val isDark = ThemePreferenceManager.isDarkMode(this)
        btnToggleTheme.setImageResource(if (isDark) R.drawable.ic_sun else R.drawable.ic_moon)
    }

    private fun launchCameraCapture() {
        try {
            captureAvatarLauncher.launch(null)
        } catch (_: Exception) {
            Toast.makeText(this, "Thiết bị chưa sẵn sàng camera", Toast.LENGTH_SHORT).show()
        }
    }

    private fun bindProfileData() {
        val userId = DemoSessionProvider.activeCustomerId()
        val user = AuthService.getUserById(userId)
        if (user == null) {
            Toast.makeText(this, "Không tìm thấy thông tin khách hàng", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val initials = FormatAndSecurityUtils.extractInitials(user.fullName, "KH")
        AvatarStorageHelper.bindAvatar(this, userId, ivProfileAvatar, tvProfileAvatar, initials)
        tvProfileDisplayName.text = user.fullName
        tvProfileMeta.text = "@${user.username} • Ngày tham gia: ${FormatAndSecurityUtils.formatTimestamp(user.createdAt).substringBefore(" ")}"

        tvProfileUserStatus.text = if (user.status == UserStatus.ACTIVE) "Hoạt động" else "Đã khóa"
        if (user.status == UserStatus.ACTIVE) {
            tvProfileUserStatus.setBackgroundResource(R.drawable.bg_badge_success)
            tvProfileUserStatus.setTextColor(ContextCompat.getColor(this, R.color.status_success_text))
        } else {
            tvProfileUserStatus.setBackgroundResource(R.drawable.bg_badge_error)
            tvProfileUserStatus.setTextColor(ContextCompat.getColor(this, R.color.status_error_text))
        }

        val latestEkyc = DemoSessionProvider.securityService.getLatestEkycForUser(userId)
        when (latestEkyc?.status) {
            EkycStatus.APPROVED -> {
                tvProfileEkycStatus.text = "Đã định danh"
                tvProfileEkycStatus.setBackgroundResource(R.drawable.bg_badge_success)
                tvProfileEkycStatus.setTextColor(ContextCompat.getColor(this, R.color.status_success_text))
            }
            EkycStatus.REJECTED -> {
                tvProfileEkycStatus.text = "Cần bổ sung"
                tvProfileEkycStatus.setBackgroundResource(R.drawable.bg_badge_error)
                tvProfileEkycStatus.setTextColor(ContextCompat.getColor(this, R.color.status_error_text))
            }
            EkycStatus.PENDING -> {
                tvProfileEkycStatus.text = "Chờ duyệt"
                tvProfileEkycStatus.setBackgroundResource(R.drawable.bg_badge_warning)
                tvProfileEkycStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warning_text))
            }
            null -> {
                tvProfileEkycStatus.text = "Chưa định danh"
                tvProfileEkycStatus.setBackgroundResource(R.drawable.bg_badge_info)
                tvProfileEkycStatus.setTextColor(ContextCompat.getColor(this, R.color.status_info_text))
            }
        }

        etProfileFullName.setText(user.fullName)
        etProfileEmail.setText(user.email)
        etProfilePhone.setText(user.phoneNumber)
    }

    private fun saveProfile() {
        tvProfileError.visibility = View.GONE
        val userId = DemoSessionProvider.activeCustomerId()
        val fullName = etProfileFullName.text.toString().trim()
        val email = etProfileEmail.text.toString().trim()
        val phone = etProfilePhone.text.toString().trim()

        try {
            val updated = AuthService.updateCustomerProfile(
                userId = userId,
                fullName = fullName,
                email = email,
                phoneNumber = phone
            )
            DemoSessionProvider.securityService.logEvent(
                actorId = userId,
                action = "CUSTOMER_PROFILE_UPDATED",
                entity = "users",
                entityId = userId,
                status = "UPDATED",
                details = "Khách hàng cập nhật hồ sơ cá nhân: ${updated.fullName} (${updated.email}, ${updated.phoneNumber})"
            )
            Toast.makeText(this, "Đã lưu hồ sơ cá nhân thành công!", Toast.LENGTH_SHORT).show()
            bindProfileData()
        } catch (e: IllegalArgumentException) {
            tvProfileError.text = e.message ?: "Thông tin hồ sơ không hợp lệ"
            tvProfileError.visibility = View.VISIBLE
        }
    }

    private fun changePassword() {
        tvPasswordMessage.visibility = View.GONE
        val userId = DemoSessionProvider.activeCustomerId()
        val currentPwd = etCurrentPassword.text.toString()
        val newPwd = etNewPassword.text.toString()
        val confirmPwd = etConfirmPassword.text.toString()

        if (currentPwd.isBlank() || newPwd.isBlank() || confirmPwd.isBlank()) {
            showPasswordMessage("Vui lòng nhập đầy đủ mật khẩu hiện tại, mật khẩu mới và xác nhận", isError = true)
            return
        }
        if (newPwd != confirmPwd) {
            showPasswordMessage("Xác nhận mật khẩu mới không trùng khớp", isError = true)
            return
        }

        try {
            AuthService.changePassword(userId, currentPwd, newPwd)
            DemoSessionProvider.securityService.logEvent(
                actorId = userId,
                action = "PASSWORD_CHANGED",
                entity = "users",
                entityId = userId,
                status = "UPDATED",
                details = "Khách hàng đổi mật khẩu đăng nhập thành công"
            )
            etCurrentPassword.setText("")
            etNewPassword.setText("")
            etConfirmPassword.setText("")
            showPasswordMessage("Đã cập nhật mật khẩu đăng nhập mới thành công!", isError = false)
            Toast.makeText(this, "Đổi mật khẩu thành công!", Toast.LENGTH_SHORT).show()
        } catch (e: IllegalArgumentException) {
            showPasswordMessage(e.message ?: "Không thể đổi mật khẩu", isError = true)
        }
    }

    private fun showPasswordMessage(msg: String, isError: Boolean) {
        tvPasswordMessage.text = msg
        tvPasswordMessage.visibility = View.VISIBLE
        if (isError) {
            tvPasswordMessage.setBackgroundResource(R.drawable.bg_badge_error)
            tvPasswordMessage.setTextColor(ContextCompat.getColor(this, R.color.status_error_text))
        } else {
            tvPasswordMessage.setBackgroundResource(R.drawable.bg_badge_success)
            tvPasswordMessage.setTextColor(ContextCompat.getColor(this, R.color.status_success_text))
        }
    }
}
