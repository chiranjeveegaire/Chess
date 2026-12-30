package com.example.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import com.example.chess.ChessConst

/**
 * Resolution-independent classic Staunton-inspired vector chess piece renderer.
 * Zero bundled images or fonts — scales crisply from small phones to large tablets.
 */
object ChessPieceRenderer {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x38000000
    }
    private val tempPath = Path()

    // Cached unit-space (0..100) vector paths per piece type
    private val pawnPath = buildPawnPath()
    private val rookPath = buildRookPath()
    private val knightPath = buildKnightPath()
    private val bishopPath = buildBishopPath()
    private val queenPath = buildQueenPath()
    private val kingPath = buildKingPath()

    fun drawPiece(
        canvas: Canvas,
        piece: Int,
        left: Float,
        top: Float,
        size: Float,
        alpha: Int = 255
    ) {
        if (piece == ChessConst.EMPTY || size <= 2f) return
        val color = ChessConst.pieceColor(piece)
        val type = ChessConst.pieceType(piece)
        val isWhite = color == ChessConst.WHITE
        val scale = size / 100f

        canvas.save()
        canvas.translate(left, top)
        canvas.scale(scale, scale)

        val p = GlassTheme.current
        // Subtle grounded contact shadow beneath base
        shadowPaint.alpha = (0x30 * (alpha / 255f)).toInt()
        canvas.drawOval(19f, 84f, 81f, 94.5f, shadowPaint)

        // Theme-aware gradient fill
        val topColor = if (isWhite) p.whitePieceTop else p.blackPieceTop
        val botColor = if (isWhite) p.whitePieceBot else p.blackPieceBot
        fillPaint.shader = LinearGradient(0f, 10f, 0f, 92f, topColor, botColor, Shader.TileMode.CLAMP)
        fillPaint.alpha = alpha

        strokePaint.color = if (isWhite) p.whitePieceStroke else p.blackPieceStroke
        strokePaint.strokeWidth = if (isWhite) 3.1f else 2.8f
        strokePaint.alpha = alpha

        detailPaint.color = if (isWhite) p.whitePieceDetail else p.blackPieceDetail
        detailPaint.strokeWidth = if (isWhite) 2.1f else 1.9f
        detailPaint.alpha = if (isWhite) (alpha * 0.76f).toInt() else (alpha * 0.80f).toInt()

        val bodyPath = when (type) {
            ChessConst.PAWN -> pawnPath
            ChessConst.ROOK -> rookPath
            ChessConst.KNIGHT -> knightPath
            ChessConst.BISHOP -> bishopPath
            ChessConst.QUEEN -> queenPath
            ChessConst.KING -> kingPath
            else -> pawnPath
        }

        // Draw primary filled silhouette + crisp outline
        canvas.drawPath(bodyPath, fillPaint)
        canvas.drawPath(bodyPath, strokePaint)

        // Piece-specific classical accent details
        when (type) {
            ChessConst.PAWN -> drawPawnDetails(canvas)
            ChessConst.ROOK -> drawRookDetails(canvas)
            ChessConst.KNIGHT -> drawKnightDetails(canvas, isWhite, alpha)
            ChessConst.BISHOP -> drawBishopDetails(canvas)
            ChessConst.QUEEN -> drawQueenDetails(canvas, fillPaint, strokePaint)
            ChessConst.KING -> drawKingDetails(canvas)
        }

        // Base plinth band
        canvas.drawLine(25f, 81f, 75f, 81f, detailPaint)
        canvas.restore()
    }

    private fun drawPawnDetails(canvas: Canvas) {
        canvas.drawLine(37f, 44f, 63f, 44f, detailPaint)
    }

    private fun drawRookDetails(canvas: Canvas) {
        canvas.drawLine(28f, 35f, 72f, 35f, detailPaint)
        canvas.drawLine(31f, 71f, 69f, 71f, detailPaint)
        // Subtle vertical masonry groove
        canvas.drawLine(50f, 41f, 50f, 64f, detailPaint)
    }

    private fun drawKnightDetails(canvas: Canvas, isWhite: Boolean, alpha: Int) {
        // Mane arc
        tempPath.reset()
        tempPath.moveTo(57f, 20f)
        tempPath.quadTo(71f, 34f, 70f, 58f)
        canvas.drawPath(tempPath, detailPaint)

        // Eye & nostril
        val dotColor = if (isWhite) GlassTheme.current.whitePieceStroke else GlassTheme.current.blackPieceDetail
        val oldShader = fillPaint.shader
        fillPaint.shader = null
        fillPaint.color = dotColor
        fillPaint.alpha = alpha
        canvas.drawCircle(42.5f, 33.5f, 2.5f, fillPaint)
        canvas.drawCircle(27.5f, 48.5f, 1.8f, fillPaint)
        fillPaint.shader = oldShader

        // Cheek/jaw accent
        tempPath.reset()
        tempPath.moveTo(31f, 52f)
        tempPath.quadTo(41f, 50f, 48f, 44f)
        canvas.drawPath(tempPath, detailPaint)
    }

    private fun drawBishopDetails(canvas: Canvas) {
        // Mitre diagonal slit
        canvas.drawLine(45f, 33f, 56f, 44f, detailPaint)
        // Subtle cross highlight inside mitre
        canvas.drawLine(42f, 56f, 58f, 56f, detailPaint)
        canvas.drawLine(33f, 71f, 67f, 71f, detailPaint)
    }

    private fun drawQueenDetails(canvas: Canvas, fill: Paint, stroke: Paint) {
        // Five small crown pearls on top of queen spikes
        val pearls = arrayOf(
            18f to 31f,
            34f to 22f,
            50f to 16f,
            66f to 22f,
            82f to 31f
        )
        for ((cx, cy) in pearls) {
            canvas.drawCircle(cx, cy, 4.1f, fill)
            canvas.drawCircle(cx, cy, 4.1f, stroke)
        }
        // Double crown sash bands
        canvas.drawLine(31f, 61f, 69f, 61f, detailPaint)
        canvas.drawLine(28f, 71f, 72f, 71f, detailPaint)
    }

    private fun drawKingDetails(canvas: Canvas) {
        // Top royal cross
        canvas.drawLine(50f, 9f, 50f, 24f, strokePaint)
        canvas.drawLine(42.5f, 15.5f, 57.5f, 15.5f, strokePaint)
        // Center lobe seam
        tempPath.reset()
        tempPath.moveTo(50f, 31f)
        tempPath.lineTo(50f, 58f)
        canvas.drawPath(tempPath, detailPaint)
        // Sash bands
        canvas.drawLine(32f, 60f, 68f, 60f, detailPaint)
        canvas.drawLine(29f, 71f, 71f, 71f, detailPaint)
    }

    private fun buildPawnPath(): Path = Path().apply {
        // Base plinth
        moveTo(22f, 88f)
        lineTo(78f, 88f)
        quadTo(79f, 78f, 70f, 74f)
        // Tapered skirt
        cubicTo(62f, 68f, 59f, 55f, 58f, 45f)
        // Collar ring
        quadTo(66f, 42f, 64f, 38f)
        lineTo(58f, 37f)
        // Spherical head
        cubicTo(68f, 29f, 64f, 17f, 50f, 17f)
        cubicTo(36f, 17f, 32f, 29f, 42f, 37f)
        // Left collar ring
        lineTo(36f, 38f)
        quadTo(34f, 42f, 42f, 45f)
        // Left skirt
        cubicTo(41f, 55f, 38f, 68f, 30f, 74f)
        quadTo(21f, 78f, 22f, 88f)
        close()
    }

    private fun buildRookPath(): Path = Path().apply {
        // Wide base
        moveTo(19f, 88f)
        lineTo(81f, 88f)
        lineTo(81f, 80f)
        lineTo(73f, 74f)
        // Tower right wall
        lineTo(67f, 68f)
        lineTo(65f, 39f)
        lineTo(75f, 33f)
        lineTo(75f, 17f)
        // Right battlement
        lineTo(64f, 17f)
        lineTo(64f, 24f)
        lineTo(56f, 24f)
        // Center battlement
        lineTo(56f, 17f)
        lineTo(44f, 17f)
        lineTo(44f, 24f)
        lineTo(36f, 24f)
        // Left battlement
        lineTo(36f, 17f)
        lineTo(25f, 17f)
        lineTo(25f, 33f)
        // Tower left wall
        lineTo(35f, 39f)
        lineTo(33f, 68f)
        lineTo(27f, 74f)
        lineTo(19f, 80f)
        close()
    }

    private fun buildKnightPath(): Path = Path().apply {
        moveTo(20f, 88f)
        lineTo(80f, 88f)
        quadTo(81f, 77f, 72f, 73f)
        // Strong arched back / mane
        cubicTo(78f, 54f, 76f, 27f, 57f, 19f)
        // Ear
        lineTo(54f, 11f)
        lineTo(45f, 18f)
        // Forehead to snout
        cubicTo(35f, 21f, 29f, 30f, 24f, 40f)
        cubicTo(19f, 49f, 21f, 57f, 30f, 57f)
        // Mouth / lower jaw
        lineTo(39f, 53f)
        quadTo(44f, 50f, 46f, 49f)
        // Chest curve down to base
        cubicTo(39f, 57f, 33f, 66f, 28f, 73f)
        quadTo(19f, 77f, 20f, 88f)
        close()
    }

    private fun buildBishopPath(): Path = Path().apply {
        moveTo(20f, 88f)
        lineTo(80f, 88f)
        quadTo(80f, 77f, 70f, 73f)
        // Flared skirt
        cubicTo(65f, 65f, 62f, 58f, 60f, 53f)
        // Collar
        quadTo(67f, 49f, 64f, 45f)
        // Mitre right curve
        cubicTo(69f, 34f, 62f, 23f, 53f, 18f)
        // Finial orb
        cubicTo(57f, 15f, 55f, 9f, 50f, 9f)
        cubicTo(45f, 9f, 43f, 15f, 47f, 18f)
        // Mitre left curve
        cubicTo(38f, 23f, 31f, 34f, 36f, 45f)
        quadTo(33f, 49f, 40f, 53f)
        // Left skirt
        cubicTo(38f, 58f, 35f, 65f, 30f, 73f)
        quadTo(20f, 77f, 20f, 88f)
        close()
    }

    private fun buildQueenPath(): Path = Path().apply {
        moveTo(20f, 88f)
        lineTo(80f, 88f)
        quadTo(80f, 76f, 71f, 72f)
        // Right royal crown flare
        lineTo(75f, 59f)
        lineTo(81f, 35f)
        lineTo(63f, 51f)
        lineTo(65f, 26f)
        lineTo(55f, 48f)
        lineTo(50f, 20f)
        lineTo(45f, 48f)
        lineTo(35f, 26f)
        lineTo(37f, 51f)
        lineTo(19f, 35f)
        lineTo(25f, 59f)
        lineTo(29f, 72f)
        quadTo(20f, 76f, 20f, 88f)
        close()
    }

    private fun buildKingPath(): Path = Path().apply {
        moveTo(20f, 88f)
        lineTo(80f, 88f)
        quadTo(80f, 76f, 71f, 72f)
        lineTo(74f, 58f)
        // Right royal crown lobe
        cubicTo(86f, 46f, 84f, 28f, 67f, 27f)
        cubicTo(59f, 26f, 54f, 30f, 50f, 33f)
        // Left royal crown lobe
        cubicTo(46f, 30f, 41f, 26f, 33f, 27f)
        cubicTo(16f, 28f, 14f, 46f, 26f, 58f)
        lineTo(29f, 72f)
        quadTo(20f, 76f, 20f, 88f)
        close()
    }
}
