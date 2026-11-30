package com.example.bankingapp.common.utils

import android.content.Context
import android.content.res.ColorStateList
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import com.example.bankingapp.R
import com.google.android.material.button.MaterialButton

object UiFilterHelper {

    /**
     * Highlights the active pill button in retro gold (adaptable to Light & Dark modes)
     * and sets inactive buttons to frosted glass surfaces with warm gold hairline borders.
     */
    fun highlightSelectedFilter(
        context: Context,
        selectedBtn: MaterialButton,
        allButtons: List<MaterialButton>,
        @ColorRes activeColorRes: Int = R.color.bank_primary
    ) {
        val activeColor = ContextCompat.getColor(context, activeColorRes)
        val activeTextColor = ContextCompat.getColor(
            context,
            if (activeColorRes == R.color.bank_officer_dark) R.color.bank_header_text else R.color.bank_text_on_gold
        )
        val inactiveBgColor = ContextCompat.getColor(context, R.color.bank_surface_glass_strong)
        val inactiveTextColor = ContextCompat.getColor(context, R.color.bank_text_primary)
        val iconAccentColor = ContextCompat.getColor(context, R.color.bank_primary)
        val borderColor = ContextCompat.getColor(context, R.color.bank_glass_stroke)
        val strokePx = (1 * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)

        allButtons.forEach { btn ->
            if (btn == selectedBtn) {
                btn.backgroundTintList = ColorStateList.valueOf(activeColor)
                btn.setTextColor(activeTextColor)
                btn.iconTint = ColorStateList.valueOf(activeTextColor)
                btn.strokeWidth = 0
            } else {
                btn.backgroundTintList = ColorStateList.valueOf(inactiveBgColor)
                btn.setTextColor(inactiveTextColor)
                btn.iconTint = ColorStateList.valueOf(iconAccentColor)
                btn.strokeColor = ColorStateList.valueOf(borderColor)
                btn.strokeWidth = strokePx
            }
        }
    }
}
