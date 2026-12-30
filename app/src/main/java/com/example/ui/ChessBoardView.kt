package com.example.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.example.chess.ChessBoard
import com.example.chess.ChessConst
import com.example.chess.MovePack
import kotlin.math.min

/**
 * High-performance custom Canvas chessboard with:
 * - Warm ivory & natural walnut classic palette
 * - Soft amber selection, muted green legal moves, golden last-move tint, crimson check glow
 * - Smooth piece slide animation
 * - Both tap-to-select/tap-to-move AND optional drag-and-drop
 * - Full orientation flip support & optional algebraic coordinates
 */
class ChessBoardView(context: Context) : View(context) {

    interface Listener {
        fun onMoveRequested(from: Int, to: Int)
        fun onSquareSelected(square: Int)
    }

    var listener: Listener? = null
    var board: ChessBoard? = null
        set(value) {
            field = value
            clearSelection()
            invalidate()
        }

    var flipped: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var showCoordinates: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var highlightLegalMoves: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var animateMoves: Boolean = true

    /** Controls which color(s) the human may move. -1 = none (AI thinking), 0 = White, 1 = Black, 2 = both. */
    var interactiveColor: Int = 2

    private var selectedSquare: Int = -1
    private var legalTargets: IntArray = IntArray(0)
    private var legalTargetIsCapture: BooleanArray = BooleanArray(0)

    // Drag state
    private var draggingSquare: Int = -1
    private var dragX: Float = 0f
    private var dragY: Float = 0f
    private var dragStartedMoving: Boolean = false
    private var touchDownX: Float = 0f
    private var touchDownY: Float = 0f
    private var touchDownSquare: Int = -1

    // Piece slide animation state
    private var animPiece: Int = ChessConst.EMPTY
    private var animFromSq: Int = -1
    private var animToSq: Int = -1
    private var animProgress: Float = 1f
    private var animator: ValueAnimator? = null

    // Geometry
    private var frameRect = RectF()
    private var boardLeft = 0f
    private var boardTop = 0f
    private var boardSize = 0f
    private var sqSize = 0f
    private var framePadding = 0f

    // Reusable paints (synced dynamically to GlassTheme.current in onDraw)
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val frameBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val lightPaint = Paint()
    private val darkPaint = Paint()
    private val selectPaint = Paint()
    private val lastMovePaint = Paint()
    private val legalDotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val legalRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val coordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    init {
        contentDescription = "Chessboard"
        isClickable = true
        isFocusable = true
    }

    fun clearSelection() {
        selectedSquare = -1
        legalTargets = IntArray(0)
        legalTargetIsCapture = BooleanArray(0)
        draggingSquare = -1
        dragStartedMoving = false
        invalidate()
    }

    fun triggerMoveAnimation(piece: Int, fromSq: Int, toSq: Int) {
        animator?.cancel()
        if (!animateMoves || piece == ChessConst.EMPTY || fromSq == toSq) {
            animPiece = ChessConst.EMPTY
            animProgress = 1f
            invalidate()
            return
        }
        animPiece = piece
        animFromSq = fromSq
        animToSq = toSq
        animProgress = 0f
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 175L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                animProgress = it.animatedValue as Float
                if (animProgress >= 1f) animPiece = ChessConst.EMPTY
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val availW = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        val availH = MeasureSpec.getSize(heightMeasureSpec) - paddingTop - paddingBottom
        val wMode = MeasureSpec.getMode(widthMeasureSpec)
        val hMode = MeasureSpec.getMode(heightMeasureSpec)

        val side = when {
            wMode == MeasureSpec.UNSPECIFIED && hMode == MeasureSpec.UNSPECIFIED -> 640
            wMode == MeasureSpec.UNSPECIFIED -> availH
            hMode == MeasureSpec.UNSPECIFIED -> availW
            else -> min(availW, availH)
        }.coerceAtLeast(160)

        setMeasuredDimension(
            side + paddingLeft + paddingRight,
            side + paddingTop + paddingBottom
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val usableW = (w - paddingLeft - paddingRight).toFloat()
        val usableH = (h - paddingTop - paddingBottom).toFloat()
        val outerSize = min(usableW, usableH)
        framePadding = (outerSize * 0.022f).coerceAtLeast(4f)
        boardSize = (outerSize - framePadding * 2f).coerceAtLeast(64f)
        sqSize = boardSize / 8f

        val outerLeft = paddingLeft + (usableW - outerSize) / 2f
        val outerTop = paddingTop + (usableH - outerSize) / 2f
        frameRect.set(outerLeft, outerTop, outerLeft + outerSize, outerTop + outerSize)
        boardLeft = outerLeft + framePadding
        boardTop = outerTop + framePadding

        frameBorderPaint.strokeWidth = (outerSize * 0.004f).coerceAtLeast(1.5f)
        legalRingPaint.strokeWidth = sqSize * 0.085f
        coordPaint.textSize = (sqSize * 0.19f).coerceAtLeast(10f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val b = board ?: return
        val p = GlassTheme.current
        framePaint.color = p.boardFrameOuter
        frameBorderPaint.color = p.boardFrameInner
        lightPaint.color = p.sqLight
        darkPaint.color = p.sqDark
        selectPaint.color = p.sqSelected
        lastMovePaint.color = p.sqLastMove
        val corner = framePadding * 1.15f

        // Outer frame
        canvas.drawRoundRect(frameRect, corner, corner, framePaint)
        canvas.drawRoundRect(frameRect, corner, corner, frameBorderPaint)

        val lastMove = b.lastMove()
        val lastFrom = if (lastMove != MovePack.NULL_MOVE) MovePack.from(lastMove) else -1
        val lastTo = if (lastMove != MovePack.NULL_MOVE) MovePack.to(lastMove) else -1
        val checkSq = if (b.isInCheck(b.sideToMove)) b.kingSquare[b.sideToMove] else -1

        // 1. Draw 64 squares & highlights
        for (row in 0..7) {
            for (col in 0..7) {
                val file = if (flipped) 7 - col else col
                val rank = if (flipped) row else 7 - row
                val sq = ChessConst.square(file, rank)
                val x = boardLeft + col * sqSize
                val y = boardTop + row * sqSize
                val isLight = ((file + rank) and 1) == 1

                canvas.drawRect(x, y, x + sqSize, y + sqSize, if (isLight) lightPaint else darkPaint)

                if (sq == lastFrom || sq == lastTo) {
                    canvas.drawRect(x, y, x + sqSize, y + sqSize, lastMovePaint)
                }
                if (sq == selectedSquare) {
                    canvas.drawRect(x, y, x + sqSize, y + sqSize, selectPaint)
                    frameBorderPaint.color = p.checkBorder
                    canvas.drawRect(
                        x + sqSize * 0.04f,
                        y + sqSize * 0.04f,
                        x + sqSize * 0.96f,
                        y + sqSize * 0.96f,
                        frameBorderPaint
                    )
                    frameBorderPaint.color = p.boardFrameInner
                }
                if (sq == checkSq) {
                    val cx = x + sqSize * 0.5f
                    val cy = y + sqSize * 0.5f
                    checkPaint.shader = RadialGradient(
                        cx, cy, sqSize * 0.56f,
                        intArrayOf(p.checkGlow, (p.checkGlow and 0x00FFFFFF) or 0x80000000.toInt(), p.checkFade),
                        floatArrayOf(0f, 0.58f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(x, y, x + sqSize, y + sqSize, checkPaint)
                    frameBorderPaint.color = p.checkBorder
                    canvas.drawRect(
                        x + sqSize * 0.05f,
                        y + sqSize * 0.05f,
                        x + sqSize * 0.95f,
                        y + sqSize * 0.95f,
                        frameBorderPaint
                    )
                    frameBorderPaint.color = p.boardFrameInner
                }

                // Coordinates along outer edge
                if (showCoordinates) {
                    coordPaint.color = if (isLight) p.sqDark else p.sqLight
                    if (col == 0) {
                        val rankLabel = ('1' + rank).toString()
                        coordPaint.textAlign = Paint.Align.LEFT
                        canvas.drawText(rankLabel, x + sqSize * 0.08f, y + sqSize * 0.24f, coordPaint)
                    }
                    if (row == 7) {
                        val fileLabel = ('a' + file).toString()
                        coordPaint.textAlign = Paint.Align.RIGHT
                        canvas.drawText(fileLabel, x + sqSize * 0.92f, y + sqSize * 0.91f, coordPaint)
                    }
                }
            }
        }

        // 2. Draw high-contrast legal move indicators (dots & capture rings)
        if (highlightLegalMoves && legalTargets.isNotEmpty()) {
            for (i in legalTargets.indices) {
                val targetSq = legalTargets[i]
                val (cx, cy) = squareCenter(targetSq)
                if (legalTargetIsCapture[i]) {
                    legalRingPaint.color = p.legalDotRing
                    canvas.drawCircle(cx, cy, sqSize * 0.45f, legalRingPaint)
                    legalRingPaint.color = p.legalDot
                    canvas.drawCircle(cx, cy, sqSize * 0.41f, legalRingPaint)
                } else {
                    legalDotPaint.color = p.legalDotRing
                    canvas.drawCircle(cx, cy, sqSize * 0.175f, legalDotPaint)
                    legalDotPaint.color = p.legalDot
                    canvas.drawCircle(cx, cy, sqSize * 0.13f, legalDotPaint)
                }
            }
        }

        // 3. Draw static pieces
        for (sq in 0..63) {
            val piece = b.squares[sq]
            if (piece == ChessConst.EMPTY) continue
            if (dragStartedMoving && sq == draggingSquare) continue
            if (animPiece != ChessConst.EMPTY && sq == animToSq && animProgress < 1f) continue
            val (left, top) = squareTopLeft(sq)
            ChessPieceRenderer.drawPiece(canvas, piece, left, top, sqSize)
        }

        // 4. Draw sliding animated piece
        if (animPiece != ChessConst.EMPTY && animProgress < 1f) {
            val (fx, fy) = squareTopLeft(animFromSq)
            val (tx, ty) = squareTopLeft(animToSq)
            val x = fx + (tx - fx) * animProgress
            val y = fy + (ty - fy) * animProgress
            ChessPieceRenderer.drawPiece(canvas, animPiece, x, y, sqSize)
        }

        // 5. Draw dragged piece lifted under finger
        if (dragStartedMoving && draggingSquare in 0..63) {
            val piece = b.squares[draggingSquare]
            if (piece != ChessConst.EMPTY) {
                val liftSize = sqSize * 1.18f
                ChessPieceRenderer.drawPiece(
                    canvas,
                    piece,
                    dragX - liftSize * 0.5f,
                    dragY - liftSize * 0.62f,
                    liftSize,
                    alpha = 242
                )
            }
        }
    }

    private fun canHumanControlPiece(piece: Int): Boolean {
        val b = board ?: return false
        if (interactiveColor == -1) return false
        if (piece == ChessConst.EMPTY) return false
        val pColor = ChessConst.pieceColor(piece)
        if (pColor != b.sideToMove) return false
        return interactiveColor == 2 || interactiveColor == pColor
    }

    private fun selectSquare(sq: Int) {
        val b = board ?: return
        val moves = b.getLegalMovesFrom(sq)
        selectedSquare = sq
        // Deduplicate promotion targets so each destination square draws once
        val seen = BooleanArray(64)
        val targets = ArrayList<Int>(moves.size)
        val caps = ArrayList<Boolean>(moves.size)
        for (m in moves) {
            val to = MovePack.to(m)
            if (!seen[to]) {
                seen[to] = true
                targets.add(to)
                caps.add(MovePack.isCapture(m))
            }
        }
        legalTargets = targets.toIntArray()
        legalTargetIsCapture = caps.toBooleanArray()
        listener?.onSquareSelected(sq)
        invalidate()
    }

    private fun isLegalDestination(toSq: Int): Boolean {
        for (t in legalTargets) if (t == toSq) return true
        return false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val b = board ?: return false
        if (interactiveColor == -1) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownX = event.x
                touchDownY = event.y
                val sq = pointToSquare(event.x, event.y)
                touchDownSquare = sq
                if (sq < 0) return false

                // If player taps a legal target for an already-selected piece, move on UP/DOWN immediately
                if (selectedSquare >= 0 && sq != selectedSquare && isLegalDestination(sq)) {
                    val from = selectedSquare
                    clearSelection()
                    listener?.onMoveRequested(from, sq)
                    return true
                }

                val piece = b.squares[sq]
                if (canHumanControlPiece(piece)) {
                    selectSquare(sq)
                    draggingSquare = sq
                    dragX = event.x
                    dragY = event.y
                    dragStartedMoving = false
                } else {
                    clearSelection()
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (draggingSquare >= 0) {
                    val dx = event.x - touchDownX
                    val dy = event.y - touchDownY
                    if (!dragStartedMoving && dx * dx + dy * dy > sqSize * sqSize * 0.04f) {
                        dragStartedMoving = true
                    }
                    dragX = event.x
                    dragY = event.y
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (dragStartedMoving && draggingSquare >= 0) {
                    val from = draggingSquare
                    val dropSq = pointToSquare(event.x, event.y)
                    draggingSquare = -1
                    dragStartedMoving = false
                    if (dropSq >= 0 && dropSq != from && isLegalDestination(dropSq)) {
                        clearSelection()
                        listener?.onMoveRequested(from, dropSq)
                    } else {
                        invalidate()
                    }
                } else {
                    draggingSquare = -1
                    dragStartedMoving = false
                    invalidate()
                }
                performClick()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                draggingSquare = -1
                dragStartedMoving = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        return super.performClick()
    }

    private fun pointToSquare(x: Float, y: Float): Int {
        if (x < boardLeft || x >= boardLeft + boardSize || y < boardTop || y >= boardTop + boardSize) {
            return -1
        }
        val col = ((x - boardLeft) / sqSize).toInt().coerceIn(0, 7)
        val row = ((y - boardTop) / sqSize).toInt().coerceIn(0, 7)
        val file = if (flipped) 7 - col else col
        val rank = if (flipped) row else 7 - row
        return ChessConst.square(file, rank)
    }

    private fun squareTopLeft(sq: Int): Pair<Float, Float> {
        val file = ChessConst.fileOf(sq)
        val rank = ChessConst.rankOf(sq)
        val col = if (flipped) 7 - file else file
        val row = if (flipped) rank else 7 - rank
        return Pair(boardLeft + col * sqSize, boardTop + row * sqSize)
    }

    private fun squareCenter(sq: Int): Pair<Float, Float> {
        val (left, top) = squareTopLeft(sq)
        return Pair(left + sqSize * 0.5f, top + sqSize * 0.5f)
    }
}
