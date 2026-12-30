package com.example.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import com.example.chess.ChessConst
import kotlin.math.min

/** Renders a single vector chess piece cleanly at any size. */
class PieceIconView(context: Context, private val piece: Int) : View(context) {
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = min(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom).toFloat()
        val left = paddingLeft + (width - paddingLeft - paddingRight - size) / 2f
        val top = paddingTop + (height - paddingTop - paddingBottom - size) / 2f
        ChessPieceRenderer.drawPiece(canvas, piece, left, top, size)
    }
}

/** Renders a compact horizontal strip of captured piece silhouettes and material lead. */
class CapturedPiecesView(context: Context) : View(context) {
    private var pieces: List<Int> = emptyList()
    private var capturerColor: Int = ChessConst.WHITE
    private var advantage: Int = 0

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = GlassTheme.current.accentPrimary
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    fun update(capturedTypes: List<Int>, capturerColor: Int, materialLead: Int) {
        this.pieces = capturedTypes
        this.capturerColor = capturerColor
        this.advantage = materialLead
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val h = height.toFloat()
        if (h <= 4f) return
        val iconSize = (h * 0.88f).coerceAtMost(width.toFloat() / 8f).coerceAtLeast(12f)
        val step = iconSize * 0.56f
        val enemyColor = ChessConst.opposite(capturerColor)
        var x = paddingLeft.toFloat()
        val y = (h - iconSize) * 0.5f

        val maxDraw = 14
        for (i in pieces.indices) {
            if (i >= maxDraw) break
            val p = ChessConst.makePiece(enemyColor, pieces[i])
            if (x + iconSize > width - (if (advantage > 0) iconSize * 1.4f else 0f)) break
            ChessPieceRenderer.drawPiece(canvas, p, x, y, iconSize, alpha = 235)
            x += step
        }

        if (advantage > 0) {
            textPaint.color = GlassTheme.current.accentPrimary
            textPaint.textSize = (h * 0.58f).coerceAtLeast(10f)
            val tx = if (pieces.isEmpty()) paddingLeft.toFloat() else x + iconSize * 0.45f
            val ty = h * 0.5f - (textPaint.descent() + textPaint.ascent()) * 0.5f
            canvas.drawText("+$advantage", tx, ty, textPaint)
        }
    }
}

/** Lightweight stroke-based UI icons rendered on Canvas (zero bundled icon assets). */
class UiIconView(context: Context, private val icon: IconType, color: Int = GlassTheme.current.textPrimary) : View(context) {
    enum class IconType {
        BACK, UNDO, RESTART, FLIP, SETTINGS, INFO, NEW_GAME, TWO_PLAYER, COMPUTER
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        this.color = color
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = color
    }
    private val path = Path()

    fun setIconColor(color: Int) {
        paint.color = color
        fillPaint.color = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = min(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom).toFloat()
        if (s <= 4f) return
        val ox = paddingLeft + (width - paddingLeft - paddingRight - s) / 2f
        val oy = paddingTop + (height - paddingTop - paddingBottom - s) / 2f
        paint.strokeWidth = (s * 0.095f).coerceAtLeast(2f)

        canvas.save()
        canvas.translate(ox, oy)
        canvas.scale(s / 24f, s / 24f)
        paint.strokeWidth = 2.05f

        when (icon) {
            IconType.BACK -> {
                path.reset()
                path.moveTo(15f, 5f)
                path.lineTo(8f, 12f)
                path.lineTo(15f, 19f)
                canvas.drawPath(path, paint)
            }
            IconType.UNDO -> {
                path.reset()
                path.moveTo(9f, 7f)
                path.lineTo(4.5f, 11.5f)
                path.lineTo(9f, 16f)
                canvas.drawPath(path, paint)
                path.reset()
                path.moveTo(5f, 11.5f)
                path.lineTo(14.5f, 11.5f)
                path.cubicTo(18.5f, 11.5f, 20f, 14f, 20f, 17f)
                canvas.drawPath(path, paint)
            }
            IconType.RESTART -> {
                canvas.drawArc(4.5f, 4.5f, 19.5f, 19.5f, -55f, 290f, false, paint)
                path.reset()
                path.moveTo(14.5f, 2.5f)
                path.lineTo(19f, 6.2f)
                path.lineTo(14f, 8.8f)
                canvas.drawPath(path, paint)
            }
            IconType.FLIP -> {
                path.reset()
                path.moveTo(8f, 4f)
                path.lineTo(8f, 19f)
                path.moveTo(4.5f, 7.5f)
                path.lineTo(8f, 4f)
                path.lineTo(11.5f, 7.5f)
                path.moveTo(16f, 20f)
                path.lineTo(16f, 5f)
                path.moveTo(12.5f, 16.5f)
                path.lineTo(16f, 20f)
                path.lineTo(19.5f, 16.5f)
                canvas.drawPath(path, paint)
            }
            IconType.SETTINGS -> {
                canvas.drawCircle(12f, 12f, 3.2f, paint)
                canvas.drawCircle(12f, 12f, 7.2f, paint)
                for (i in 0 until 8) {
                    val ang = Math.toRadians(i * 45.0)
                    val x1 = (12f + Math.cos(ang) * 7.2f).toFloat()
                    val y1 = (12f + Math.sin(ang) * 7.2f).toFloat()
                    val x2 = (12f + Math.cos(ang) * 9.8f).toFloat()
                    val y2 = (12f + Math.sin(ang) * 9.8f).toFloat()
                    canvas.drawLine(x1, y1, x2, y2, paint)
                }
            }
            IconType.INFO -> {
                canvas.drawCircle(12f, 12f, 8.8f, paint)
                canvas.drawLine(12f, 11f, 12f, 16.5f, paint)
                canvas.drawCircle(12f, 7.7f, 1.0f, fillPaint)
            }
            IconType.NEW_GAME -> {
                canvas.drawLine(12f, 5f, 12f, 19f, paint)
                canvas.drawLine(5f, 12f, 19f, 12f, paint)
            }
            IconType.TWO_PLAYER -> {
                canvas.drawCircle(8.5f, 8.5f, 2.8f, paint)
                canvas.drawArc(3.5f, 13.5f, 13.5f, 22f, 180f, 180f, false, paint)
                canvas.drawCircle(16f, 9f, 2.4f, paint)
                canvas.drawArc(12.2f, 13.8f, 20.5f, 21.5f, 210f, 150f, false, paint)
            }
            IconType.COMPUTER -> {
                canvas.drawRoundRect(3.5f, 5f, 20.5f, 16.5f, 2f, 2f, paint)
                canvas.drawLine(12f, 16.5f, 12f, 19.5f, paint)
                canvas.drawLine(8f, 19.5f, 16f, 19.5f, paint)
            }
        }
        canvas.restore()
    }
}

/** Atmospheric classic dark walnut backdrop with subtle chessboard grid motif & golden glow. */
class HomeBackdropView(context: Context) : View(context) {
    private val gridPaint = Paint().apply {
        style = Paint.Style.FILL
        color = 0x0CFFFFFF
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val crestPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val p = GlassTheme.current
        val w = width.toFloat()
        val h = height.toFloat()

        // Subtle ambient light near top-center matched to current theme
        glowPaint.shader = RadialGradient(
            w * 0.5f, h * 0.22f, min(w, h) * 0.72f,
            intArrayOf(p.backdropGlowInner, p.backdropGlowMid, p.bgMid and 0x00FFFFFF),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, glowPaint)

        // Subtle tilted chessboard tile watermark along bottom corner
        gridPaint.color = p.backdropGrid
        val baseAlpha = (p.backdropGrid ushr 24) and 0xFF
        val tile = min(w, h) * 0.095f
        canvas.save()
        canvas.translate(w * 0.5f, h * 0.92f)
        canvas.rotate(-14f)
        for (r in -4..3) {
            for (c in -6..5) {
                if (((r + c) and 1) == 0) {
                    val alphaFade = (1f - (kotlin.math.abs(r).toFloat() / 6f)).coerceIn(0f, 1f)
                    gridPaint.alpha = (baseAlpha * alphaFade).toInt()
                    val x = c * tile
                    val y = r * tile
                    canvas.drawRect(x, y, x + tile, y + tile, gridPaint)
                }
            }
        }
        canvas.restore()

        // Faint oversized decorative silhouette of a Knight
        val pieceSize = min(w, h) * 0.46f
        crestPaint.alpha = 255
        ChessPieceRenderer.drawPiece(
            canvas,
            ChessConst.WK,
            w - pieceSize * 0.62f,
            h * 0.04f,
            pieceSize,
            alpha = 18
        )
    }
}
