package com.example.bankingapp.features.corebanking

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.bankingapp.R
import com.example.bankingapp.common.model.UserRole
import com.example.bankingapp.features.transactions.DemoSessionProvider

class LoginActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        val edtUsername = findViewById<EditText>(R.id.edtUsername)
        val edtPassword = findViewById<EditText>(R.id.edtPassword)
        val btnLogin = findViewById<Button>(R.id.btnLogin)

        btnLogin.setOnClickListener {
            val username = edtUsername.text.toString().trim()
            val password = edtPassword.text.toString()

            // Kiểm tra đã nhập đủ chưa
            if (username.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Vui lòng nhập đầy đủ tên đăng nhập và mật khẩu", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Nhờ AuthService kiểm tra
            val user = AuthService.login(username, password)
            if (user == null) {
                DemoSessionProvider.securityService.logEvent(
                    actorId = username,
                    action = "LOGIN_FAILED",
                    entity = "users",
                    entityId = username,
                    status = "REJECTED",
                    details = "Đăng nhập thất bại cho tài khoản @$username"
                )
                Toast.makeText(this, "Sai tên đăng nhập hoặc mật khẩu", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            DemoSessionProvider.securityService.logEvent(
                actorId = user.userId,
                action = "LOGIN_SUCCESS",
                entity = "users",
                entityId = user.userId,
                status = "ACTIVE",
                details = "Đăng nhập thành công vai trò ${user.role.name} (@${user.username})"
            )

            // Chọn Dashboard theo vai trò
            val nextScreen = when (user.role) {
                UserRole.CUSTOMER -> CustomerDashboardActivity::class.java
                UserRole.BANK_OFFICER -> OfficerDashboardActivity::class.java
            }
            startActivity(Intent(this, nextScreen))
            finish()
        }
    }
}