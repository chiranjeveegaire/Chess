package com.example.chess

import com.example.chess.ChessConst.BISHOP
import com.example.chess.ChessConst.BLACK
import com.example.chess.ChessConst.EMPTY
import com.example.chess.ChessConst.KING
import com.example.chess.ChessConst.KNIGHT
import com.example.chess.ChessConst.PAWN
import com.example.chess.ChessConst.QUEEN
import com.example.chess.ChessConst.ROOK
import com.example.chess.ChessConst.WHITE
import com.example.chess.ChessConst.fileOf
import com.example.chess.ChessConst.pieceColor
import com.example.chess.ChessConst.pieceType
import com.example.chess.ChessConst.rankOf
import java.util.Random

/**
 * Compact, self-contained offline chess AI using:
 * - Negamax with Alpha-Beta Pruning
 * - Iterative Deepening with time budget & cancellation
 * - Quiescence search for tactical stability
 * - Compact Transposition Table (primitive arrays, zero GC)
 * - Killer move heuristic + MVV-LVA move ordering
 * - Tapered midgame/endgame PeSTO-style piece-square evaluation
 */
class ChessAi {

    @Volatile
    var cancelled: Boolean = false

    private var deadlineMs: Long = 0L
    private var nodesSearched: Long = 0L
    private val rng = Random()

    // Compact Transposition Table (65,536 entries)
    private val ttSize = 1 shl 16
    private val ttMask = ttSize - 1
    private val ttKeys = LongArray(ttSize)
    private val ttMoves = IntArray(ttSize)
    private val ttScores = IntArray(ttSize)
    private val ttDepths = ByteArray(ttSize)
    private val ttFlags = ByteArray(ttSize) // 0=empty, 1=exact, 2=lower(beta), 3=upper(alpha)

    private val killerMoves = Array(64) { IntArray(2) }

    fun clearTable() {
        ttKeys.fill(0L)
        ttMoves.fill(0)
        ttScores.fill(0)
        ttDepths.fill(0)
        ttFlags.fill(0)
        for (i in killerMoves.indices) {
            killerMoves[i][0] = 0
            killerMoves[i][1] = 0
        }
    }

    /**
     * Computes the best legal move for the current side to move.
     * Guaranteed to return a legal move (or [MovePack.NULL_MOVE] if game is already over).
     */
    fun findBestMove(sourceBoard: ChessBoard, difficulty: Difficulty): Int {
        cancelled = false
        nodesSearched = 0L
        val board = sourceBoard.copyForSearch()
        val legalRoot = IntArray(220)
        val rootCount = board.generateLegalMoves(legalRoot, false)
        if (rootCount == 0) return MovePack.NULL_MOVE
        if (rootCount == 1) return legalRoot[0]

        val startMs = System.currentTimeMillis()
        deadlineMs = startMs + difficulty.timeLimitMs

        // Clear killer moves between searches
        for (i in 0 until 64) {
            killerMoves[i][0] = 0
            killerMoves[i][1] = 0
        }

        var bestMove = legalRoot[0]
        var lastScores = IntArray(rootCount)

        // Iterative deepening
        for (depth in 1..difficulty.maxDepth) {
            if (cancelled) break
            val iterScores = IntArray(rootCount)
            var alpha = -INF
            val beta = INF
            var iterBest = bestMove
            var completed = true

            // Order root moves: previous best first, then captures/promotions
            orderMoves(board, legalRoot, rootCount, bestMove, 0)

            for (i in 0 until rootCount) {
                if (isTimeUp(depth)) {
                    completed = false
                    break
                }
                val m = legalRoot[i]
                board.makeMoveRaw(m)
                val score = -negamax(board, depth - 1, -beta, -alpha, 1)
                board.undoMoveRaw()

                if (isTimeUp(depth)) {
                    completed = false
                    break
                }

                iterScores[i] = score
                if (score > alpha) {
                    alpha = score
                    iterBest = m
                }
            }

            if (completed) {
                bestMove = iterBest
                lastScores = iterScores
                // Stop early if forced mate found
                if (alpha > MATE_THRESHOLD) break
            } else {
                break
            }
        }

        // For Easy / Medium, allow slight natural variation among close candidate moves
        if (difficulty.jitter > 0 && !cancelled) {
            var maxScore = Int.MIN_VALUE
            for (s in lastScores) if (s > maxScore) maxScore = s
            val band = difficulty.jitter
            var bestJittered = bestMove
            var bestJitterScore = Int.MIN_VALUE
            for (i in 0 until rootCount) {
                if (lastScores[i] >= maxScore - band) {
                    val jScore = lastScores[i] + rng.nextInt(band + 1)
                    if (jScore > bestJitterScore) {
                        bestJitterScore = jScore
                        bestJittered = legalRoot[i]
                    }
                }
            }
            bestMove = bestJittered
        }

        // Final safety check: ensure returned move is strictly in root legal moves
        for (i in 0 until rootCount) {
            if (legalRoot[i] == bestMove) return bestMove
        }
        return legalRoot[0]
    }

    private fun isTimeUp(currentDepth: Int): Boolean {
        if (cancelled) return true
        // Always complete depth 1 so we have a tactical baseline
        if (currentDepth <= 1) return false
        if ((nodesSearched and 1023L) == 0L) {
            if (System.currentTimeMillis() >= deadlineMs) {
                cancelled = true
                return true
            }
        }
        return false
    }

    private fun negamax(board: ChessBoard, depth: Int, alphaInit: Int, beta: Int, ply: Int): Int {
        nodesSearched++
        if (cancelled) return 0
        if ((nodesSearched and 1023L) == 0L && System.currentTimeMillis() >= deadlineMs) {
            cancelled = true
            return 0
        }

        // Draw detection during search
        if (ply > 0) {
            if (board.halfMoveClock >= 100 || board.repetitionCount() >= 2) return 0
            if (board.isInsufficientMaterial()) return 0
        }

        val alphaOrig = alphaInit
        var alpha = alphaInit

        // Probe TT
        val hash = board.zobristHash
        val ttIdx = (hash and ttMask.toLong()).toInt()
        var ttMove = 0
        if (ttKeys[ttIdx] == hash && ttFlags[ttIdx].toInt() != 0) {
            ttMove = ttMoves[ttIdx]
            if (ttDepths[ttIdx].toInt() >= depth && ply > 0) {
                var ttScore = ttScores[ttIdx]
                if (ttScore > MATE_THRESHOLD) ttScore -= ply
                else if (ttScore < -MATE_THRESHOLD) ttScore += ply
                when (ttFlags[ttIdx].toInt()) {
                    1 -> return ttScore
                    2 -> if (ttScore >= beta) return ttScore
                    3 -> if (ttScore <= alpha) return ttScore
                }
            }
        }

        if (depth <= 0) {
            return quiescence(board, alpha, beta, ply)
        }

        val moves = IntArray(220)
        val count = board.generateLegalMoves(moves, false)
        if (count == 0) {
            return if (board.isInCheck(board.sideToMove)) {
                -MATE_SCORE + ply
            } else {
                0
            }
        }

        orderMoves(board, moves, count, ttMove, ply)

        var bestScore = -INF
        var bestMove = moves[0]

        for (i in 0 until count) {
            val m = moves[i]
            board.makeMoveRaw(m)
            val score = -negamax(board, depth - 1, -beta, -alpha, ply + 1)
            board.undoMoveRaw()

            if (cancelled) return 0

            if (score > bestScore) {
                bestScore = score
                bestMove = m
            }
            if (score > alpha) {
                alpha = score
            }
            if (alpha >= beta) {
                // Store killer move for quiet cutoffs
                if (!MovePack.isCapture(m) && !MovePack.isPromotion(m) && ply < 64) {
                    if (killerMoves[ply][0] != m) {
                        killerMoves[ply][1] = killerMoves[ply][0]
                        killerMoves[ply][0] = m
                    }
                }
                break
            }
        }

        // Store in TT
        if (!cancelled) {
            var stored = bestScore
            if (stored > MATE_THRESHOLD) stored += ply
            else if (stored < -MATE_THRESHOLD) stored -= ply
            ttKeys[ttIdx] = hash
            ttMoves[ttIdx] = bestMove
            ttScores[ttIdx] = stored
            ttDepths[ttIdx] = depth.toByte()
            ttFlags[ttIdx] = when {
                bestScore <= alphaOrig -> 3
                bestScore >= beta -> 2
                else -> 1
            }.toByte()
        }

        return bestScore
    }

    private fun quiescence(board: ChessBoard, alphaInit: Int, beta: Int, ply: Int): Int {
        nodesSearched++
        if (cancelled) return 0
        if (ply >= 32) return evaluate(board)

        val standPat = evaluate(board)
        if (standPat >= beta) return beta
        var alpha = if (standPat > alphaInit) standPat else alphaInit

        val moves = IntArray(128)
        val count = board.generateLegalMoves(moves, true)
        if (count == 0) return standPat

        orderMoves(board, moves, count, 0, ply)

        for (i in 0 until count) {
            val m = moves[i]
            board.makeMoveRaw(m)
            val score = -quiescence(board, -beta, -alpha, ply + 1)
            board.undoMoveRaw()
            if (cancelled) return 0
            if (score >= beta) return beta
            if (score > alpha) alpha = score
        }
        return alpha
    }

    private fun orderMoves(board: ChessBoard, moves: IntArray, count: Int, ttMove: Int, ply: Int) {
        val scores = IntArray(count)
        val k0 = if (ply < 64) killerMoves[ply][0] else 0
        val k1 = if (ply < 64) killerMoves[ply][1] else 0

        for (i in 0 until count) {
            val m = moves[i]
            scores[i] = when {
                m == ttMove -> 1_000_000
                MovePack.isCapture(m) -> {
                    val attacker = pieceType(board.squares[MovePack.from(m)])
                    val victim = MovePack.capturedType(m)
                    500_000 + victim * 100 - attacker
                }
                MovePack.isPromotion(m) -> 400_000 + MovePack.promotion(m) * 100
                m == k0 -> 300_000
                m == k1 -> 290_000
                MovePack.isCastle(m) -> 100_000
                else -> 0
            }
        }

        // Insertion sort (very fast for typical move counts <= 45)
        for (i in 1 until count) {
            val keyMove = moves[i]
            val keyScore = scores[i]
            var j = i - 1
            while (j >= 0 && scores[j] < keyScore) {
                moves[j + 1] = moves[j]
                scores[j + 1] = scores[j]
                j--
            }
            moves[j + 1] = keyMove
            scores[j + 1] = keyScore
        }
    }

    /** Tapered midgame/endgame evaluation from the side-to-move's perspective (centipawns). */
    fun evaluate(board: ChessBoard): Int {
        var mgWhite = 0
        var mgBlack = 0
        var egWhite = 0
        var egBlack = 0
        var phase = 0
        var whiteBishops = 0
        var blackBishops = 0

        val sqs = board.squares
        for (sq in 0..63) {
            val p = sqs[sq]
            if (p == EMPTY) continue
            val color = pieceColor(p)
            val type = pieceType(p)
            // Tables are oriented from White's viewpoint (index 0 = a8 .. 63 = h1)
            val tblIdx = if (color == WHITE) {
                ((7 - rankOf(sq)) shl 3) or fileOf(sq)
            } else {
                (rankOf(sq) shl 3) or fileOf(sq)
            }

            val mgVal = MG_VALUE[type] + MG_PST[type][tblIdx]
            val egVal = EG_VALUE[type] + EG_PST[type][tblIdx]
            phase += PHASE_INC[type]

            if (color == WHITE) {
                mgWhite += mgVal
                egWhite += egVal
                if (type == BISHOP) whiteBishops++
            } else {
                mgBlack += mgVal
                egBlack += egVal
                if (type == BISHOP) blackBishops++
            }
        }

        // Bishop pair bonus
        if (whiteBishops >= 2) {
            mgWhite += 30
            egWhite += 45
        }
        if (blackBishops >= 2) {
            mgBlack += 30
            egBlack += 45
        }

        val mgScore = mgWhite - mgBlack
        val egScore = egWhite - egBlack
        val mgPhase = if (phase > 24) 24 else phase
        val egPhase = 24 - mgPhase
        val whitePerspective = (mgScore * mgPhase + egScore * egPhase) / 24

        return if (board.sideToMove == WHITE) whitePerspective else -whitePerspective
    }

    companion object {
        private const val INF = 1_000_000
        private const val MATE_SCORE = 900_000
        private const val MATE_THRESHOLD = 800_000

        private val PHASE_INC = intArrayOf(0, 0, 1, 1, 2, 4, 0)
        private val MG_VALUE = intArrayOf(0, 82, 337, 365, 477, 1025, 0)
        private val EG_VALUE = intArrayOf(0, 94, 281, 297, 512, 936, 0)

        // Compact PeSTO-style piece-square tables (index 0 = a8 .. 63 = h1 for White)
        private val MG_PST = arrayOf(
            IntArray(64),
            // Pawn
            intArrayOf(
                0, 0, 0, 0, 0, 0, 0, 0,
                98, 134, 61, 95, 68, 126, 34, -11,
                -6, 7, 26, 31, 65, 56, 25, -20,
                -14, 13, 6, 21, 23, 12, 17, -23,
                -27, -2, -5, 12, 17, 6, 10, -25,
                -26, -4, -4, -10, 3, 3, 33, -12,
                -35, -1, -20, -23, -15, 24, 38, -22,
                0, 0, 0, 0, 0, 0, 0, 0
            ),
            // Knight
            intArrayOf(
                -167, -89, -34, -49, 61, -97, -15, -107,
                -73, -41, 72, 36, 23, 62, 7, -17,
                -47, 60, 37, 65, 84, 129, 73, 44,
                -9, 17, 19, 53, 37, 69, 18, 22,
                -13, 4, 16, 13, 28, 19, 21, -8,
                -23, -9, 12, 10, 19, 17, 25, -16,
                -29, -53, -12, -3, -1, 18, -14, -19,
                -105, -21, -58, -33, -17, -28, -19, -23
            ),
            // Bishop
            intArrayOf(
                -29, 4, -82, -37, -25, -42, 7, -8,
                -26, 16, -18, -13, 30, 59, 18, -47,
                -16, 37, 43, 40, 35, 50, 37, -2,
                -4, 5, 19, 50, 37, 37, 7, -2,
                -6, 13, 13, 26, 34, 12, 10, 4,
                0, 15, 15, 15, 14, 27, 18, 10,
                4, 15, 16, 0, 7, 21, 33, 1,
                -33, -3, -14, -21, -13, -12, -39, -21
            ),
            // Rook
            intArrayOf(
                32, 42, 32, 51, 63, 9, 31, 43,
                27, 32, 58, 62, 80, 67, 26, 44,
                -5, 19, 26, 36, 17, 45, 61, 16,
                -24, -11, 7, 26, 24, 35, -8, -20,
                -36, -26, -12, -1, 9, -7, 6, -23,
                -45, -25, -16, -17, 3, 0, -5, -33,
                -44, -16, -20, -9, -1, 11, -6, -71,
                -19, -13, 1, 17, 16, 7, -37, -26
            ),
            // Queen
            intArrayOf(
                -28, 0, 29, 12, 59, 44, 43, 45,
                -24, -39, -5, 1, -16, 57, 28, 54,
                -13, -17, 7, 8, 29, 56, 47, 57,
                -27, -27, -16, -16, -1, 17, -2, 1,
                -9, -26, -9, -10, -2, -4, 3, -3,
                -14, 2, -11, -2, -5, 2, 14, 5,
                -35, -8, 11, 2, 8, 15, -3, 1,
                -1, -18, -9, 10, -15, -25, -31, -50
            ),
            // King
            intArrayOf(
                -65, 23, 16, -15, -56, -34, 2, 13,
                29, -1, -20, -7, -8, -4, -38, -29,
                -9, 24, 2, -16, -20, 6, 22, -22,
                -17, -20, -12, -27, -30, -25, -14, -36,
                -49, -1, -27, -39, -46, -44, -33, -51,
                -14, -14, -22, -46, -44, -30, -15, -27,
                1, 7, -8, -64, -43, -16, 9, 8,
                -15, 36, 12, -54, 8, -28, 24, 14
            )
        )

        private val EG_PST = arrayOf(
            IntArray(64),
            // Pawn
            intArrayOf(
                0, 0, 0, 0, 0, 0, 0, 0,
                178, 173, 158, 134, 147, 132, 165, 187,
                94, 100, 85, 67, 56, 53, 82, 84,
                32, 24, 13, 5, -2, 4, 17, 17,
                13, 9, -3, -7, -7, -8, 3, -1,
                4, 7, -6, 1, 0, -5, -1, -8,
                13, 8, 8, 10, 13, 0, 2, -7,
                0, 0, 0, 0, 0, 0, 0, 0
            ),
            // Knight
            intArrayOf(
                -58, -38, -13, -28, -31, -27, -63, -99,
                -25, -8, -25, -2, -9, -25, -24, -52,
                -24, -20, 10, 9, -1, -9, -19, -41,
                -17, 3, 22, 22, 22, 11, 8, -18,
                -18, -6, 16, 25, 16, 17, 4, -18,
                -23, -3, -1, 15, 10, -3, -20, -22,
                -42, -20, -10, -5, -2, -20, -23, -44,
                -29, -51, -23, -15, -22, -18, -50, -64
            ),
            // Bishop
            intArrayOf(
                -14, -21, -11, -8, -7, -9, -17, -24,
                -8, -4, 7, -12, -3, -13, -4, -14,
                2, -8, 0, -1, -2, 6, 0, 4,
                -3, 9, 12, 9, 14, 10, 3, 2,
                -6, 3, 13, 19, 7, 10, -3, -9,
                -12, -3, 8, 10, 13, 3, -7, -15,
                -14, -18, -7, -1, 4, -9, -15, -27,
                -23, -9, -23, -5, -9, -16, -5, -17
            ),
            // Rook
            intArrayOf(
                13, 10, 18, 15, 12, 12, 8, 5,
                11, 13, 13, 11, -3, 3, 8, 3,
                7, 7, 7, 5, 4, -3, -5, -3,
                4, 3, 13, 1, 2, 1, -1, 2,
                3, 5, 8, 4, -5, -6, -8, -11,
                -4, 0, -5, -1, -7, -12, -8, -16,
                -6, -6, 0, 2, -9, -9, -11, -3,
                -9, 2, 3, -1, -5, -13, 4, -20
            ),
            // Queen
            intArrayOf(
                -9, 22, 22, 27, 27, 19, 10, 20,
                -17, 20, 32, 41, 58, 25, 30, 0,
                -20, 6, 9, 49, 47, 35, 19, 9,
                3, 22, 24, 45, 57, 40, 57, 36,
                -18, 28, 19, 47, 31, 34, 39, 23,
                -16, -27, 15, 6, 9, 17, 10, 5,
                -22, -23, -30, -16, -16, -23, -36, -32,
                -33, -28, -22, -43, -5, -32, -20, -41
            ),
            // King
            intArrayOf(
                -74, -35, -18, -18, -11, 15, 4, -17,
                -12, 17, 14, 17, 17, 38, 23, 11,
                10, 17, 23, 15, 20, 45, 44, 13,
                -8, 22, 24, 27, 26, 33, 26, 3,
                -18, -4, 21, 24, 27, 23, 9, -11,
                -19, -3, 11, 21, 23, 16, 7, -9,
                -27, -11, 4, 13, 14, 4, -5, -17,
                -53, -34, -21, -11, -28, -14, -24, -43
            )
        )
    }
}
