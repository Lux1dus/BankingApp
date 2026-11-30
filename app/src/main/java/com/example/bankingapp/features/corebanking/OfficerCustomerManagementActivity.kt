package com.example.bankingapp.features.corebanking

import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.Switch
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
import com.example.bankingapp.common.model.User
import com.example.bankingapp.common.model.UserStatus
import com.example.bankingapp.common.utils.FormatAndSecurityUtils
import com.example.bankingapp.common.utils.UiFilterHelper
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.google.android.material.button.MaterialButton
import java.math.BigDecimal

class OfficerCustomerManagementActivity : AppCompatActivity() {

    private lateinit var containerCustomers: LinearLayout
    private var currentFilter: UserStatus? = null
    private lateinit var filterButtons: List<MaterialButton>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_officer_customer_management)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        containerCustomers = findViewById(R.id.containerCustomers)
        findViewById<MaterialButton>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<MaterialButton>(R.id.btnCreateCustomer).setOnClickListener { showCreateCustomerDialog() }

        val btnFilterAll = findViewById<MaterialButton>(R.id.btnFilterAll)
        val btnFilterActive = findViewById<MaterialButton>(R.id.btnFilterActive)
        val btnFilterLocked = findViewById<MaterialButton>(R.id.btnFilterLocked)
        filterButtons = listOf(btnFilterAll, btnFilterActive, btnFilterLocked)

        btnFilterAll.setOnClickListener {
            currentFilter = null
            UiFilterHelper.highlightSelectedFilter(this, btnFilterAll, filterButtons, R.color.bank_officer_dark)
            renderCustomers()
        }
        btnFilterActive.setOnClickListener {
            currentFilter = UserStatus.ACTIVE
            UiFilterHelper.highlightSelectedFilter(this, btnFilterActive, filterButtons, R.color.bank_officer_dark)
            renderCustomers()
        }
        btnFilterLocked.setOnClickListener {
            currentFilter = UserStatus.LOCKED
            UiFilterHelper.highlightSelectedFilter(this, btnFilterLocked, filterButtons, R.color.bank_officer_dark)
            renderCustomers()
        }

        UiFilterHelper.highlightSelectedFilter(this, btnFilterAll, filterButtons, R.color.bank_officer_dark)
        renderCustomers()
    }

    override fun onResume() {
        super.onResume()
        renderCustomers()
    }

    private fun renderCustomers() {
        containerCustomers.removeAllViews()
        val allCustomers = AuthService.getAllCustomers()
        val filtered = if (currentFilter == null) {
            allCustomers
        } else {
            allCustomers.filter { it.status == currentFilter }
        }

        if (filtered.isEmpty()) {
            val emptyTv = TextView(this).apply {
                text = "Không có khách hàng nào phù hợp với bộ lọc."
                setTextColor(ContextCompat.getColor(this@OfficerCustomerManagementActivity, R.color.bank_text_secondary))
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(16, 48, 16, 48)
            }
            containerCustomers.addView(emptyTv)
            return
        }

        val dp = resources.displayMetrics.density
        filtered.forEach { customer ->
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
                text = "${customer.fullName} (@${customer.username})"
                setTextColor(ContextCompat.getColor(this@OfficerCustomerManagementActivity, R.color.bank_text_primary))
                textSize = 15f
                setTypeface(null, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val statusTv = TextView(this).apply {
                text = if (customer.status == UserStatus.ACTIVE) "Hoạt động" else "Tạm khóa"
                textSize = 11f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding((8 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt())
                if (customer.status == UserStatus.ACTIVE) {
                    setBackgroundResource(R.drawable.bg_badge_success)
                    setTextColor(ContextCompat.getColor(this@OfficerCustomerManagementActivity, R.color.status_success_text))
                } else {
                    setBackgroundResource(R.drawable.bg_badge_error)
                    setTextColor(ContextCompat.getColor(this@OfficerCustomerManagementActivity, R.color.status_error_text))
                }
            }
            headerRow.addView(titleTv)
            headerRow.addView(statusTv)
            card.addView(headerRow)

            val accounts = DemoSessionProvider.accountService.getAccountsByUserId(customer.userId)
            val ekyc = DemoSessionProvider.securityService.getLatestEkycForUser(customer.userId)
            val infoText = buildString {
                append("Email: ${customer.email} • SĐT: ${customer.phoneNumber}\n")
                append("Định danh: ${ekyc?.status?.name ?: "Chưa nộp"}\n")
                append("Tài khoản (${accounts.size}):")
                if (accounts.isEmpty()) {
                    append(" Chưa có tài khoản")
                } else {
                    accounts.forEach { acc ->
                        append("\n  • ${FormatAndSecurityUtils.accountTypeLabel(acc.accountType)} ${acc.accountNumber}: ${FormatAndSecurityUtils.formatVnd(acc.balance)} • ${FormatAndSecurityUtils.accountStatusLabel(acc.status)}")
                    }
                }
            }

            val infoTv = TextView(this).apply {
                text = infoText
                setTextColor(ContextCompat.getColor(this@OfficerCustomerManagementActivity, R.color.bank_text_secondary))
                textSize = 12f
                setLineSpacing(3f * dp, 1f)
                setPadding(0, (8 * dp).toInt(), 0, (10 * dp).toInt())
            }
            card.addView(infoTv)

            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            val btnEdit = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "Sửa"
                textSize = 11f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (4 * dp).toInt()
                }
                setOnClickListener { showEditCustomerDialog(customer) }
            }
            val btnOpenAcc = MaterialButton(this).apply {
                text = "+ Mở TK"
                textSize = 11f
                setBackgroundColor(ContextCompat.getColor(this@OfficerCustomerManagementActivity, R.color.bank_primary))
                setTextColor(ContextCompat.getColor(this@OfficerCustomerManagementActivity, R.color.white))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (4 * dp).toInt()
                    marginEnd = (4 * dp).toInt()
                }
                setOnClickListener { showOpenAccountDialog(customer) }
            }
            val btnAccountState = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "Khóa/Mở TK"
                textSize = 11f
                isEnabled = accounts.isNotEmpty()
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (4 * dp).toInt()
                }
                setOnClickListener { showToggleAccountStatusDialog(customer, accounts) }
            }
            btnRow.addView(btnEdit)
            btnRow.addView(btnOpenAcc)
            btnRow.addView(btnAccountState)
            card.addView(btnRow)

            containerCustomers.addView(card)
        }
    }

    private fun showCreateCustomerDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 12)
        }
        val etUsername = EditText(this).apply { hint = "Tên đăng nhập (vd: customer2)" }
        val etPassword = EditText(this).apply {
            hint = "Mật khẩu (mặc định: 123456)"
            setText("123456")
        }
        val etFullName = EditText(this).apply { hint = "Họ và tên đầy đủ" }
        val etEmail = EditText(this).apply { hint = "Email liên hệ" }
        val etPhone = EditText(this).apply {
            hint = "Số điện thoại (9-11 số)"
            inputType = android.text.InputType.TYPE_CLASS_PHONE
        }
        val etInitialBalance = EditText(this).apply {
            hint = "Số dư thanh toán khởi tạo (VNĐ)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText("10000000")
        }

        listOf(etUsername, etPassword, etFullName, etEmail, etPhone, etInitialBalance).forEach {
            layout.addView(it)
        }

        AlertDialog.Builder(this)
            .setTitle("Tạo Khách hàng mới")
            .setView(layout)
            .setPositiveButton("Tạo khách hàng") { _, _ ->
                try {
                    val user = AuthService.createCustomer(
                        username = etUsername.text.toString(),
                        rawPwd = etPassword.text.toString(),
                        fullName = etFullName.text.toString(),
                        email = etEmail.text.toString(),
                        phoneNumber = etPhone.text.toString()
                    )
                    val initBal = etInitialBalance.text.toString().trim().toBigDecimalOrNull() ?: BigDecimal.ZERO
                    val acc = DemoSessionProvider.accountService.createAccount(
                        userId = user.userId,
                        type = AccountType.CHECKING,
                        initialBalance = initBal,
                        officerId = DemoSessionProvider.activeOfficerId()
                    )
                    DemoSessionProvider.securityService.logEvent(
                        actorId = DemoSessionProvider.activeOfficerId(),
                        action = "OFFICER_CREATE_CUSTOMER",
                        entity = "users",
                        entityId = user.userId,
                        status = "CREATED",
                        details = "Bank Officer tạo khách hàng mới ${user.fullName} (@${user.username}) kèm TK ${acc.accountNumber}"
                    )
                    Toast.makeText(
                        this,
                        "Đã tạo ${user.fullName} (@${user.username}) & TK ${acc.accountNumber}",
                        Toast.LENGTH_LONG
                    ).show()
                    renderCustomers()
                } catch (e: IllegalArgumentException) {
                    Toast.makeText(this, "Lỗi: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showEditCustomerDialog(customer: User) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 12)
        }
        val etFullName = EditText(this).apply {
            hint = "Họ và tên"
            setText(customer.fullName)
        }
        val etEmail = EditText(this).apply {
            hint = "Email"
            setText(customer.email)
        }
        val etPhone = EditText(this).apply {
            hint = "Số điện thoại"
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setText(customer.phoneNumber)
        }
        val switchActive = Switch(this).apply {
            text = "Trạng thái tài khoản đang hoạt động"
            isChecked = customer.status == UserStatus.ACTIVE
            setPadding(0, 16, 0, 8)
        }
        layout.addView(etFullName)
        layout.addView(etEmail)
        layout.addView(etPhone)
        layout.addView(switchActive)

        AlertDialog.Builder(this)
            .setTitle("Chỉnh sửa: ${customer.fullName}")
            .setView(layout)
            .setPositiveButton("Lưu thay đổi") { _, _ ->
                try {
                    val updated = AuthService.updateCustomerProfile(
                        userId = customer.userId,
                        fullName = etFullName.text.toString(),
                        email = etEmail.text.toString(),
                        phoneNumber = etPhone.text.toString()
                    )
                    val nextStatus = if (switchActive.isChecked) UserStatus.ACTIVE else UserStatus.LOCKED
                    AuthService.updateUserStatus(customer.userId, nextStatus)
                    DemoSessionProvider.securityService.logEvent(
                        actorId = DemoSessionProvider.activeOfficerId(),
                        action = "OFFICER_UPDATE_CUSTOMER",
                        entity = "users",
                        entityId = customer.userId,
                        status = nextStatus.name,
                        details = "Bank Officer cập nhật thông tin cho ${updated.fullName} (Trạng thái: ${nextStatus.name})"
                    )
                    Toast.makeText(this, "Đã cập nhật khách hàng ${updated.fullName}", Toast.LENGTH_SHORT).show()
                    renderCustomers()
                } catch (e: IllegalArgumentException) {
                    Toast.makeText(this, "Lỗi: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showOpenAccountDialog(customer: User) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 12)
        }
        val types = AccountType.values()
        val spinnerType = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@OfficerCustomerManagementActivity,
                android.R.layout.simple_spinner_dropdown_item,
                types.map { it.name }
            )
        }
        val rates = DemoSessionProvider.accountService.getAllSavingRates()
        val tvRateLabel = TextView(this).apply {
            text = "Kỳ hạn & Lãi suất Tiết kiệm:"
            setPadding(0, 12, 0, 4)
            visibility = android.view.View.GONE
        }
        val spinnerRate = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@OfficerCustomerManagementActivity,
                android.R.layout.simple_spinner_dropdown_item,
                rates.map { "${it.termMonths} tháng — ${it.interestRate}%/năm" }
            )
            val defaultIdx = rates.indexOfFirst { it.rateId == "RATE_12M" }.coerceAtLeast(0)
            setSelection(defaultIdx)
            visibility = android.view.View.GONE
        }
        spinnerType.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, pos: Int, id: Long) {
                val isSaving = types[pos] == AccountType.SAVING
                val vis = if (isSaving) android.view.View.VISIBLE else android.view.View.GONE
                tvRateLabel.visibility = vis
                spinnerRate.visibility = vis
            }

            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }

        val etAmount = EditText(this).apply {
            hint = "Số dư ban đầu / Tổng khoản vay (VNĐ)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText("20000000")
        }
        layout.addView(TextView(this).apply { text = "Loại tài khoản cần mở:" })
        layout.addView(spinnerType)
        layout.addView(tvRateLabel)
        layout.addView(spinnerRate)
        layout.addView(TextView(this).apply {
            text = "Số tiền khởi tạo (VNĐ):"
            setPadding(0, 16, 0, 4)
        })
        layout.addView(etAmount)

        AlertDialog.Builder(this)
            .setTitle("Mở tài khoản cho ${customer.fullName}")
            .setView(layout)
            .setPositiveButton("Mở tài khoản") { _, _ ->
                val selectedType = types[spinnerType.selectedItemPosition]
                val selectedRateId = rates.getOrNull(spinnerRate.selectedItemPosition)?.rateId ?: "RATE_12M"
                val amt = etAmount.text.toString().trim().toBigDecimalOrNull() ?: BigDecimal.ZERO
                try {
                    val created = DemoSessionProvider.accountService.createAccount(
                        userId = customer.userId,
                        type = selectedType,
                        initialBalance = amt,
                        rateId = selectedRateId,
                        officerId = DemoSessionProvider.activeOfficerId()
                    )
                    Toast.makeText(
                        this,
                        "Đã mở tài khoản ${created.accountType.name} (${created.accountNumber})",
                        Toast.LENGTH_LONG
                    ).show()
                    renderCustomers()
                } catch (e: IllegalArgumentException) {
                    Toast.makeText(this, "Lỗi: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showToggleAccountStatusDialog(customer: User, accounts: List<BankAccount>) {
        val labels = accounts.map { acc ->
            val nextAction = if (acc.status == AccountStatus.ACTIVE) "Tạm khóa" else "Mở lại"
            "${FormatAndSecurityUtils.accountTypeLabel(acc.accountType)} (${acc.accountNumber}) • Đang ${FormatAndSecurityUtils.accountStatusLabel(acc.status).lowercase()} → $nextAction"
        }.toTypedArray()
        var selectedIdx = 0

        AlertDialog.Builder(this)
            .setTitle("Khóa / Mở tài khoản của ${customer.fullName}")
            .setSingleChoiceItems(labels, 0) { _, which ->
                selectedIdx = which
            }
            .setPositiveButton("Xác nhận đổi trạng thái") { _, _ ->
                val targetAcc = accounts.getOrNull(selectedIdx) ?: return@setPositiveButton
                val nextStatus = if (targetAcc.status == AccountStatus.ACTIVE) {
                    AccountStatus.FROZEN
                } else {
                    AccountStatus.ACTIVE
                }
                val updated = DemoSessionProvider.accountService.updateAccountStatus(
                    accountId = targetAcc.accountId,
                    status = nextStatus,
                    officerId = DemoSessionProvider.activeOfficerId()
                )
                if (updated != null) {
                    Toast.makeText(
                        this,
                        "Đã đổi trạng thái ${updated.accountNumber} thành ${updated.status.name}",
                        Toast.LENGTH_SHORT
                    ).show()
                    renderCustomers()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
}
