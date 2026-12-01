package com.example.bankingapp.features.corebanking

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.bankingapp.R
import com.example.bankingapp.common.model.UserRole
import com.example.bankingapp.common.utils.ThemePreferenceManager
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.google.android.material.button.MaterialButton

class LoginActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemePreferenceManager.applySavedTheme(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)
        val mainView = findViewById<android.view.View>(R.id.main)
        val initLeft = mainView.paddingLeft
        val initTop = mainView.paddingTop
        val initRight = mainView.paddingRight
        val initBottom = mainView.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(mainView) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(
                initLeft + systemBars.left,
                initTop + systemBars.top,
                initRight + systemBars.right,
                initBottom + systemBars.bottom
            )
            insets
        }

        val btnToggleTheme = findViewById<ImageView>(R.id.btnToggleTheme)
        updateThemeIcon(btnToggleTheme)
        btnToggleTheme.setOnClickListener {
            ThemePreferenceManager.toggleTheme(this)
            updateThemeIcon(btnToggleTheme)
        }

        val edtUsername = findViewById<EditText>(R.id.edtUsername)
        val edtPassword = findViewById<EditText>(R.id.edtPassword)
        val btnLogin = findViewById<Button>(R.id.btnLogin)

        val fillCustomer1 = {
            edtUsername.setText("customer")
            edtPassword.setText("123456")
        }
        val fillOfficer = {
            edtUsername.setText("officer")
            edtPassword.setText("123456")
        }
        val fillCustomer2 = {
            edtUsername.setText("tranthibinh")
            edtPassword.setText("123456")
        }

        findViewById<MaterialButton>(R.id.btnQuickCustomer).setOnClickListener { fillCustomer1() }
        findViewById<MaterialButton>(R.id.btnQuickOfficer).setOnClickListener { fillOfficer() }
        findViewById<LinearLayout>(R.id.shortcutQuickCustomer).setOnClickListener { fillCustomer1() }
        findViewById<LinearLayout>(R.id.shortcutQuickOfficer).setOnClickListener { fillOfficer() }
        findViewById<LinearLayout>(R.id.shortcutQuickCustomer2).setOnClickListener { fillCustomer2() }
        findViewById<ImageView>(R.id.btnBiometricVisual).setOnClickListener {
            Toast.makeText(this, "Vui lòng đăng nhập mật khẩu trước để kích hoạt phiên", Toast.LENGTH_SHORT).show()
        }

        btnLogin.setOnClickListener {
            val username = edtUsername.text.toString().trim()
            val password = edtPassword.text.toString()

            if (username.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Vui lòng nhập đầy đủ tên đăng nhập và mật khẩu", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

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

            val nextScreen = when (user.role) {
                UserRole.CUSTOMER -> CustomerDashboardActivity::class.java
                UserRole.BANK_OFFICER -> OfficerDashboardActivity::class.java
            }
            startActivity(Intent(this, nextScreen))
            finish()
        }
    }

    private fun updateThemeIcon(iconView: ImageView) {
        val isDark = ThemePreferenceManager.isDarkMode(this)
        iconView.setImageResource(if (isDark) R.drawable.ic_sun else R.drawable.ic_moon)
    }
}
