package com.example.bankingapp.features.corebanking

import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.bankingapp.R
import com.example.bankingapp.common.utils.FormatAndSecurityUtils
import com.example.bankingapp.features.transactions.DemoSessionProvider
import com.google.android.material.button.MaterialButton
import java.math.BigDecimal

class OfficerSavingRatesActivity : AppCompatActivity() {

    private lateinit var containerSavingRates: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_officer_saving_rates)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        containerSavingRates = findViewById(R.id.containerSavingRates)
        findViewById<MaterialButton>(R.id.btnBack).setOnClickListener { finish() }

        renderRates()
    }

    override fun onResume() {
        super.onResume()
        renderRates()
    }

    private fun renderRates() {
        containerSavingRates.removeAllViews()
        val accountService = DemoSessionProvider.accountService
        val rates = accountService.getAllSavingRates()
        val dp = resources.displayMetrics.density
        val sampleDeposit = BigDecimal("100000000")

        rates.forEach { rate ->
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

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val titleTv = TextView(this).apply {
                text = "Kỳ hạn ${rate.termMonths} tháng (${rate.rateId})"
                setTextColor(ContextCompat.getColor(this@OfficerSavingRatesActivity, R.color.bank_text_primary))
                textSize = 15f
                setTypeface(null, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val rateBadge = TextView(this).apply {
                text = "${rate.interestRate}% / năm"
                setBackgroundResource(R.drawable.bg_badge_success)
                setTextColor(ContextCompat.getColor(this@OfficerSavingRatesActivity, R.color.status_success_text))
                textSize = 13f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding((10 * dp).toInt(), (5 * dp).toInt(), (10 * dp).toInt(), (5 * dp).toInt())
            }
            topRow.addView(titleTv)
            topRow.addView(rateBadge)
            card.addView(topRow)

            val estProfit = accountService.calculateMonthlyProfit(sampleDeposit, rate.interestRate)
            val metaTv = TextView(this).apply {
                text = "• Ví dụ gửi 100,000,000 VNĐ → Lời ước tính: ${FormatAndSecurityUtils.formatVnd(estProfit)}/tháng\n" +
                    "• Cập nhật lần cuối bởi: ${rate.updatedByOfficerId}\n" +
                    "• Thời gian: ${FormatAndSecurityUtils.formatTimestamp(rate.updatedAt)}"
                setTextColor(ContextCompat.getColor(this@OfficerSavingRatesActivity, R.color.bank_text_secondary))
                textSize = 12f
                setLineSpacing(3f * dp, 1f)
                setPadding(0, (8 * dp).toInt(), 0, (10 * dp).toInt())
            }
            card.addView(metaTv)

            val btnUpdate = MaterialButton(this).apply {
                text = "Cập nhật lãi suất kỳ hạn ${rate.termMonths} tháng"
                textSize = 12f
                setBackgroundColor(ContextCompat.getColor(this@OfficerSavingRatesActivity, R.color.bank_officer_dark))
                setTextColor(ContextCompat.getColor(this@OfficerSavingRatesActivity, R.color.white))
                setOnClickListener { showUpdateRateDialog(rate) }
            }
            card.addView(btnUpdate)

            containerSavingRates.addView(card)
        }
    }

    private fun showUpdateRateDialog(rate: SavingRate) {
        val input = EditText(this).apply {
            hint = "Nhập lãi suất mới (%/năm), ví dụ: 7.2"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(rate.interestRate.toPlainString())
            setPadding(36, 24, 36, 24)
        }
        AlertDialog.Builder(this)
            .setTitle("Cập nhật lãi suất (${rate.termMonths} tháng)")
            .setMessage("Nhập lãi suất năm mới (%). Mọi sổ Tiết kiệm thuộc kỳ hạn này sẽ tự động cập nhật tiền lời hàng tháng:")
            .setView(input)
            .setPositiveButton("Lưu lãi suất mới") { _, _ ->
                val parsed = input.text.toString().trim().toBigDecimalOrNull()
                if (parsed == null) {
                    Toast.makeText(this, "Vui lòng nhập số lãi suất hợp lệ", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                try {
                    val updated = DemoSessionProvider.accountService.updateSavingRate(
                        rateId = rate.rateId,
                        newRate = parsed,
                        officerId = DemoSessionProvider.activeOfficerId()
                    )
                    Toast.makeText(
                        this,
                        "Đã cập nhật kỳ hạn ${updated.termMonths} tháng thành ${updated.interestRate}%/năm",
                        Toast.LENGTH_LONG
                    ).show()
                    renderRates()
                } catch (e: IllegalArgumentException) {
                    Toast.makeText(this, "Lỗi: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
}
