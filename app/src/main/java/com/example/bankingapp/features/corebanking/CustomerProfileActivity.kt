package com.example.bankingapp.features.corebanking

import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.bankingapp.R
import com.example.bankingapp.common.model.UserStatus
import com.example.bankingapp.common.utils.FormatAndSecurityUtils
import com.example.bankingapp.features.security.EkycStatus
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.google.android.material.button.MaterialButton

class CustomerProfileActivity : AppCompatActivity() {

    private lateinit var tvProfileMeta: TextView
    private lateinit var tvProfileUserStatus: TextView
    private lateinit var tvProfileEkycStatus: TextView
    private lateinit var etProfileFullName: EditText
    private lateinit var etProfileEmail: EditText
    private lateinit var etProfilePhone: EditText
    private lateinit var tvProfileError: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_customer_profile)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        tvProfileMeta = findViewById(R.id.tvProfileMeta)
        tvProfileUserStatus = findViewById(R.id.tvProfileUserStatus)
        tvProfileEkycStatus = findViewById(R.id.tvProfileEkycStatus)
        etProfileFullName = findViewById(R.id.etProfileFullName)
        etProfileEmail = findViewById(R.id.etProfileEmail)
        etProfilePhone = findViewById(R.id.etProfilePhone)
        tvProfileError = findViewById(R.id.tvProfileError)

        findViewById<MaterialButton>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<MaterialButton>(R.id.btnSaveProfile).setOnClickListener { saveProfile() }

        bindProfileData()
    }

    override fun onResume() {
        super.onResume()
        bindProfileData()
    }

    private fun bindProfileData() {
        val userId = DemoSessionProvider.activeCustomerId()
        val user = AuthService.getUserById(userId)
        if (user == null) {
            Toast.makeText(this, "Không tìm thấy thông tin khách hàng", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        tvProfileMeta.text = buildString {
            append("User ID: ${user.userId}\n")
            append("Tên đăng nhập: ${user.username}\n")
            append("Vai trò: ${user.role.name}\n")
            append("Ngày tạo: ${FormatAndSecurityUtils.formatTimestamp(user.createdAt)}")
        }

        tvProfileUserStatus.text = user.status.name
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
                tvProfileEkycStatus.text = "eKYC: APPROVED"
                tvProfileEkycStatus.setBackgroundResource(R.drawable.bg_badge_success)
                tvProfileEkycStatus.setTextColor(ContextCompat.getColor(this, R.color.status_success_text))
            }
            EkycStatus.REJECTED -> {
                tvProfileEkycStatus.text = "eKYC: REJECTED"
                tvProfileEkycStatus.setBackgroundResource(R.drawable.bg_badge_error)
                tvProfileEkycStatus.setTextColor(ContextCompat.getColor(this, R.color.status_error_text))
            }
            EkycStatus.PENDING -> {
                tvProfileEkycStatus.text = "eKYC: PENDING"
                tvProfileEkycStatus.setBackgroundResource(R.drawable.bg_badge_warning)
                tvProfileEkycStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warning_text))
            }
            null -> {
                tvProfileEkycStatus.text = "eKYC: CHƯA NỘP"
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
}
