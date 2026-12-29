package com.cyplux.jadwalsholat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader

enum class WidgetTheme(
    val id: String,
    val title: String,
    val subtitle: String,
    val drawableRes: Int?,
    val isLightSurface: Boolean,
    val textPrimaryColor: Int,
    val textSecondaryColor: Int,
    val activeAccentColor: Int,
    val activePillColor: Int,
    val solidBgColor: Int,
    val solidBorderColor: Int
) {
    SENJA(
        id = "senja",
        title = "Senja Islami",
        subtitle = "Siluet masjid & senja hangat",
        drawableRes = R.drawable.bg_theme_senja,
        isLightSurface = false,
        textPrimaryColor = Color.WHITE,
        textSecondaryColor = Color.parseColor("#F5F5F4"),
        activeAccentColor = Color.parseColor("#FEF08A"),
        activePillColor = Color.parseColor("#40000000"),
        solidBgColor = Color.parseColor("#C27849"),
        solidBorderColor = Color.TRANSPARENT
    ),
    MALAM(
        id = "malam",
        title = "Malam Islami",
        subtitle = "Langit malam & bulan sabit",
        drawableRes = R.drawable.bg_theme_malam,
        isLightSurface = false,
        textPrimaryColor = Color.WHITE,
        textSecondaryColor = Color.parseColor("#CBD5E1"),
        activeAccentColor = Color.parseColor("#FDE68A"),
        activePillColor = Color.parseColor("#38FFFFFF"),
        solidBgColor = Color.parseColor("#111B33"),
        solidBorderColor = Color.TRANSPARENT
    ),
    ZAMRUD(
        id = "zamrud",
        title = "Zamrud Islami",
        subtitle = "Nuansa zamrud & kubah masjid",
        drawableRes = R.drawable.bg_theme_zamrud,
        isLightSurface = false,
        textPrimaryColor = Color.WHITE,
        textSecondaryColor = Color.parseColor("#E2F5EE"),
        activeAccentColor = Color.parseColor("#FEF08A"),
        activePillColor = Color.parseColor("#38000000"),
        solidBgColor = Color.parseColor("#1D4D45"),
        solidBorderColor = Color.TRANSPARENT
    ),
    DARK(
        id = "dark",
        title = "Minimalis Dark",
        subtitle = "Gelap bersih & elegan",
        drawableRes = null,
        isLightSurface = false,
        textPrimaryColor = Color.parseColor("#F8FAFC"),
        textSecondaryColor = Color.parseColor("#94A3B8"),
        activeAccentColor = Color.parseColor("#2DD4BF"),
        activePillColor = Color.parseColor("#262DD4BF"),
        solidBgColor = Color.parseColor("#131722"),
        solidBorderColor = Color.parseColor("#273043")
    ),
    LIGHT(
        id = "light",
        title = "Minimalis Light",
        subtitle = "Terang bersih & minimalis",
        drawableRes = null,
        isLightSurface = true,
        textPrimaryColor = Color.parseColor("#0F172A"),
        textSecondaryColor = Color.parseColor("#64748B"),
        activeAccentColor = Color.parseColor("#0F766E"),
        activePillColor = Color.parseColor("#1A0F766E"),
        solidBgColor = Color.parseColor("#FAFAFA"),
        solidBorderColor = Color.parseColor("#E2E8F0")
    );

    /**
     * Merender background kartu dengan sudut membulat sempurna (kompatibel Android 7-16)
     * plus scrim halus untuk tema bergambar agar teks jadwal selalu mudah dibaca.
     */
    fun renderRoundedBackground(
        context: Context,
        widthPx: Int = 960,
        heightPx: Int = 360,
        radiusPx: Float = 72f
    ): Bitmap {
        val out = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rectF = RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat())
        val clipPath = Path().apply {
            addRoundRect(rectF, radiusPx, radiusPx, Path.Direction.CW)
        }

        canvas.save()
        canvas.clipPath(clipPath)

        val resId = drawableRes
        if (resId != null) {
            val src = BitmapFactory.decodeResource(context.resources, resId)
            if (src != null) {
                // Center-crop ke ukuran target
                val srcRatio = src.width.toFloat() / src.height.toFloat()
                val dstRatio = widthPx.toFloat() / heightPx.toFloat()
                val srcRect = if (srcRatio > dstRatio) {
                    val newW = (src.height * dstRatio).toInt()
                    val left = (src.width - newW) / 2
                    Rect(left, 0, left + newW, src.height)
                } else {
                    val newH = (src.width / dstRatio).toInt()
                    val top = (src.height - newH) / 2
                    Rect(0, top, src.width, top + newH)
                }
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(src, srcRect, Rect(0, 0, widthPx, heightPx), paint)
                src.recycle()
            } else {
                canvas.drawColor(solidBgColor)
            }

            // Scrim halus di atas & bawah agar teks putih tetap tajam
            val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, heightPx.toFloat(),
                    intArrayOf(
                        Color.parseColor("#59000000"),
                        Color.parseColor("#14000000"),
                        Color.parseColor("#14000000"),
                        Color.parseColor("#59000000")
                    ),
                    floatArrayOf(0f, 0.42f, 0.68f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(rectF, scrimPaint)
        } else {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = solidBgColor
            }
            canvas.drawRoundRect(rectF, radiusPx, radiusPx, fillPaint)

            if (solidBorderColor != Color.TRANSPARENT) {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 3f
                    color = solidBorderColor
                }
                val inset = RectF(1.5f, 1.5f, widthPx - 1.5f, heightPx - 1.5f)
                canvas.drawRoundRect(inset, radiusPx, radiusPx, strokePaint)
            }
        }

        canvas.restore()
        return out
    }

    companion object {
        fun fromId(id: String?): WidgetTheme {
            return entries.firstOrNull { it.id == id } ?: SENJA
        }
    }
}
