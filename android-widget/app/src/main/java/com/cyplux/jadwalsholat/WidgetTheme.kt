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
    val drawableRes: Int?,
    val isTransparent: Boolean,
    val isLightSurface: Boolean,
    val textPrimaryColor: Int,
    val textSecondaryColor: Int,
    val activeAccentColor: Int,
    val solidBgColor: Int,
    val solidBorderColor: Int
) {
    SENJA(
        id = "senja",
        title = "Senja Islami",
        drawableRes = R.drawable.bg_theme_senja,
        isTransparent = false,
        isLightSurface = false,
        textPrimaryColor = Color.WHITE,
        textSecondaryColor = Color.parseColor("#F5F5F4"),
        activeAccentColor = Color.parseColor("#FEF08A"),
        solidBgColor = Color.parseColor("#C27849"),
        solidBorderColor = Color.TRANSPARENT
    ),
    MALAM(
        id = "malam",
        title = "Malam Islami",
        drawableRes = R.drawable.bg_theme_malam,
        isTransparent = false,
        isLightSurface = false,
        textPrimaryColor = Color.WHITE,
        textSecondaryColor = Color.parseColor("#CBD5E1"),
        activeAccentColor = Color.parseColor("#FDE68A"),
        solidBgColor = Color.parseColor("#111B33"),
        solidBorderColor = Color.TRANSPARENT
    ),
    ZAMRUD(
        id = "zamrud",
        title = "Zamrud Islami",
        drawableRes = R.drawable.bg_theme_zamrud,
        isTransparent = false,
        isLightSurface = false,
        textPrimaryColor = Color.WHITE,
        textSecondaryColor = Color.parseColor("#E2F5EE"),
        activeAccentColor = Color.parseColor("#FEF08A"),
        solidBgColor = Color.parseColor("#1D4D45"),
        solidBorderColor = Color.TRANSPARENT
    ),
    TRANSPARAN(
        id = "transparan",
        title = "Transparan",
        drawableRes = null,
        isTransparent = true,
        isLightSurface = false,
        textPrimaryColor = Color.WHITE,
        textSecondaryColor = Color.parseColor("#E2E8F0"),
        activeAccentColor = Color.parseColor("#FEF08A"),
        solidBgColor = Color.TRANSPARENT,
        solidBorderColor = Color.TRANSPARENT
    ),
    KACA_GELAP(
        id = "kaca_gelap",
        title = "Kaca Gelap",
        drawableRes = null,
        isTransparent = false,
        isLightSurface = false,
        textPrimaryColor = Color.WHITE,
        textSecondaryColor = Color.parseColor("#CBD5E1"),
        activeAccentColor = Color.parseColor("#2DD4BF"),
        solidBgColor = Color.parseColor("#730F172A"),
        solidBorderColor = Color.parseColor("#38FFFFFF")
    ),
    TRANSPARAN_TERANG(
        id = "transparan_terang",
        title = "Bening Gelap",
        drawableRes = null,
        isTransparent = true,
        isLightSurface = true,
        textPrimaryColor = Color.parseColor("#0F172A"),
        textSecondaryColor = Color.parseColor("#334155"),
        activeAccentColor = Color.parseColor("#0F766E"),
        solidBgColor = Color.TRANSPARENT,
        solidBorderColor = Color.TRANSPARENT
    ),
    DARK(
        id = "dark",
        title = "Minimalis Dark",
        drawableRes = null,
        isTransparent = false,
        isLightSurface = false,
        textPrimaryColor = Color.parseColor("#F8FAFC"),
        textSecondaryColor = Color.parseColor("#94A3B8"),
        activeAccentColor = Color.parseColor("#2DD4BF"),
        solidBgColor = Color.parseColor("#131722"),
        solidBorderColor = Color.parseColor("#273043")
    ),
    LIGHT(
        id = "light",
        title = "Minimalis Light",
        drawableRes = null,
        isTransparent = false,
        isLightSurface = true,
        textPrimaryColor = Color.parseColor("#0F172A"),
        textSecondaryColor = Color.parseColor("#64748B"),
        activeAccentColor = Color.parseColor("#0F766E"),
        solidBgColor = Color.parseColor("#FAFAFA"),
        solidBorderColor = Color.parseColor("#E2E8F0")
    );

    /**
     * Merender background kartu dengan rasio proporsional persis sesuai ukuran widget
     * (tidak pernah stretch) + sudut membulat seragam.
     * Mengembalikan null untuk tema 100% transparan.
     */
    fun renderRoundedBackground(
        context: Context,
        widthPx: Int,
        heightPx: Int,
        radiusPx: Float
    ): Bitmap? {
        if (isTransparent) return null

        val safeW = widthPx.coerceIn(120, 1080)
        val safeH = heightPx.coerceIn(60, 720)
        val safeRadius = radiusPx.coerceAtMost(minOf(safeW, safeH) * 0.35f)

        val out = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rectF = RectF(0f, 0f, safeW.toFloat(), safeH.toFloat())
        val clipPath = Path().apply {
            addRoundRect(rectF, safeRadius, safeRadius, Path.Direction.CW)
        }

        canvas.save()
        canvas.clipPath(clipPath)

        val resId = drawableRes
        if (resId != null) {
            val src = BitmapFactory.decodeResource(context.resources, resId)
            if (src != null) {
                // Center-crop proporsional sesuai aspek rasio widget aktual
                val srcRatio = src.width.toFloat() / src.height.toFloat()
                val dstRatio = safeW.toFloat() / safeH.toFloat()
                val srcRect = if (srcRatio > dstRatio) {
                    val newW = (src.height * dstRatio).toInt().coerceAtMost(src.width)
                    val left = (src.width - newW) / 2
                    Rect(left, 0, left + newW, src.height)
                } else {
                    val newH = (src.width / dstRatio).toInt().coerceAtMost(src.height)
                    // Sedikit condong ke bawah (0.62) agar siluet masjid/cakrawala tetap tampak saat widget 1 baris
                    val top = ((src.height - newH) * 0.62f).toInt().coerceIn(0, src.height - newH)
                    Rect(0, top, src.width, top + newH)
                }
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(src, srcRect, Rect(0, 0, safeW, safeH), paint)
                src.recycle()
            } else {
                canvas.drawColor(solidBgColor)
            }

            // Scrim halus atas & bawah agar teks jadwal selalu tajam terbaca
            val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, safeH.toFloat(),
                    intArrayOf(
                        Color.parseColor("#66000000"),
                        Color.parseColor("#1A000000"),
                        Color.parseColor("#59000000")
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(rectF, scrimPaint)
        } else {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = solidBgColor
            }
            canvas.drawRoundRect(rectF, safeRadius, safeRadius, fillPaint)

            if (solidBorderColor != Color.TRANSPARENT) {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2.5f
                    color = solidBorderColor
                }
                val inset = RectF(1.25f, 1.25f, safeW - 1.25f, safeH - 1.25f)
                canvas.drawRoundRect(inset, safeRadius, safeRadius, strokePaint)
            }
        }

        canvas.restore()
        return out
    }

    /** Thumbnail untuk pemilih tema di MainActivity (termasuk pola kotak-kotak untuk tema transparan). */
    fun renderPreviewThumb(context: Context, widthPx: Int = 320, heightPx: Int = 140, radiusPx: Float = 26f): Bitmap {
        if (!isTransparent) {
            return renderRoundedBackground(context, widthPx, heightPx, radiusPx)
                ?: Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        }
        val out = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rectF = RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat())
        val clipPath = Path().apply { addRoundRect(rectF, radiusPx, radiusPx, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)

        // Pola checkerboard halus untuk menandakan background transparan
        val cell = 20
        val c1 = if (isLightSurface) Color.parseColor("#E2E8F0") else Color.parseColor("#1E293B")
        val c2 = if (isLightSurface) Color.parseColor("#F8FAFC") else Color.parseColor("#334155")
        val p = Paint()
        var y = 0
        var row = 0
        while (y < heightPx) {
            var x = 0
            var col = 0
            while (x < widthPx) {
                p.color = if ((row + col) % 2 == 0) c1 else c2
                canvas.drawRect(x.toFloat(), y.toFloat(), (x + cell).toFloat(), (y + cell).toFloat(), p)
                x += cell
                col++
            }
            y += cell
            row++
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
