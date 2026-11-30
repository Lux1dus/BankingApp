package com.example.bankingapp.common.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import java.io.File
import java.io.FileOutputStream

/**
 * Persists user-captured or gallery-uploaded profile photos inside app-private storage
 * and renders crisp circular avatars with a subtle retro-gold rim.
 */
object AvatarStorageHelper {

    private const val AVATAR_DIR = "avatars"
    private const val AVATAR_SIZE_PX = 360

    private fun avatarFile(context: Context, userId: String): File {
        val dir = File(context.filesDir, AVATAR_DIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val safeId = userId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(dir, "$safeId.jpg")
    }

    fun saveAvatarBitmap(context: Context, userId: String, bitmap: Bitmap): Bitmap {
        val squared = centerCropAndScale(bitmap, AVATAR_SIZE_PX)
        val file = avatarFile(context, userId)
        FileOutputStream(file).use { out ->
            squared.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        return toCircularGoldBitmap(squared)
    }

    fun saveAvatarFromUri(context: Context, userId: String, uri: Uri): Bitmap? {
        return try {
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return null
            saveAvatarBitmap(context, userId, decoded)
        } catch (_: Exception) {
            null
        }
    }

    fun loadCircularAvatar(context: Context, userId: String): Bitmap? {
        val file = avatarFile(context, userId)
        if (!file.exists()) return null
        return try {
            val raw = BitmapFactory.decodeFile(file.absolutePath) ?: return null
            toCircularGoldBitmap(raw)
        } catch (_: Exception) {
            null
        }
    }

    fun bindAvatar(context: Context, userId: String, imageView: ImageView, initialsView: TextView, initialsText: String) {
        initialsView.text = initialsText
        val avatar = loadCircularAvatar(context, userId)
        if (avatar != null) {
            imageView.setImageBitmap(avatar)
            imageView.visibility = View.VISIBLE
            initialsView.visibility = View.INVISIBLE
        } else {
            imageView.setImageDrawable(null)
            imageView.visibility = View.GONE
            initialsView.visibility = View.VISIBLE
        }
    }

    fun deleteAvatar(context: Context, userId: String) {
        val file = avatarFile(context, userId)
        if (file.exists()) {
            file.delete()
        }
    }

    private fun centerCropAndScale(source: Bitmap, targetSize: Int): Bitmap {
        val size = minOf(source.width, source.height).coerceAtLeast(1)
        val x = ((source.width - size) / 2).coerceAtLeast(0)
        val y = ((source.height - size) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(source, x, y, size, size)
        return if (cropped.width != targetSize || cropped.height != targetSize) {
            Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true)
        } else {
            cropped
        }
    }

    private fun toCircularGoldBitmap(square: Bitmap): Bitmap {
        val size = square.width.coerceAtLeast(1)
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val radius = size / 2f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(radius, radius, radius - 3f, fillPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.035f).coerceAtLeast(3f)
            color = Color.parseColor("#F4BC3A")
        }
        canvas.drawCircle(radius, radius, radius - ringPaint.strokeWidth / 2f, ringPaint)
        return output
    }
}
