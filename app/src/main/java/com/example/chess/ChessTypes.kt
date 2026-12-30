package com.example.chess

/**
 * Compact integer-based chess constants and lightweight value types.
 * Zero reflection, minimal allocation for ultra-small APK and fast AI search.
 */
object ChessConst {
    const val INITIAL_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    const val WHITE = 0
    const val BLACK = 1

    const val EMPTY = 0

    // Piece types (bits 0..2)
    const val PAWN = 1
    const val KNIGHT = 2
    const val BISHOP = 3
    const val ROOK = 4
    const val QUEEN = 5
    const val KING = 6

    // Colored piece codes (color bit = 3)
    const val WP = 1
    const val WN = 2
    const val WB = 3
    const val WR = 4
    const val WQ = 5
    const val WK = 6

    const val BP = 9
    const val BN = 10
    const val BB = 11
    const val BR = 12
    const val BQ = 13
    const val BK = 14

    // Castling rights bitmask
    const val CASTLE_WK = 1
    const val CASTLE_WQ = 2
    const val CASTLE_BK = 4
    const val CASTLE_BQ = 8
    const val CASTLE_ALL = 15

    // Move flags
    const val FLAG_NONE = 0
    const val FLAG_CAPTURE = 1
    const val FLAG_EN_PASSANT = 2
    const val FLAG_CASTLE_KS = 4
    const val FLAG_CASTLE_QS = 8
    const val FLAG_DOUBLE_PAWN = 16

    fun pieceType(piece: Int): Int = piece and 7
    fun pieceColor(piece: Int): Int = (piece ushr 3) and 1
    fun makePiece(color: Int, type: Int): Int = if (type == 0) 0 else (color shl 3) or type
    fun opposite(color: Int): Int = color xor 1

    fun square(file: Int, rank: Int): Int = (rank shl 3) or file
    fun fileOf(sq: Int): Int = sq and 7
    fun rankOf(sq: Int): Int = sq ushr 3

    fun squareName(sq: Int): String {
        if (sq < 0 || sq > 63) return "-"
        val f = ('a' + fileOf(sq))
        val r = ('1' + rankOf(sq))
        return "$f$r"
    }

    fun parseSquare(name: String): Int {
        if (name.length != 2) return -1
        val f = name[0] - 'a'
        val r = name[1] - '1'
        if (f !in 0..7 || r !in 0..7) return -1
        return square(f, r)
    }

    fun pieceLetter(type: Int): Char = when (type) {
        KNIGHT -> 'N'
        BISHOP -> 'B'
        ROOK -> 'R'
        QUEEN -> 'Q'
        KING -> 'K'
        else -> 'P'
    }

    fun pieceFromFenChar(c: Char): Int = when (c) {
        'P' -> WP
        'N' -> WN
        'B' -> WB
        'R' -> WR
        'Q' -> WQ
        'K' -> WK
        'p' -> BP
        'n' -> BN
        'b' -> BB
        'r' -> BR
        'q' -> BQ
        'k' -> BK
        else -> EMPTY
    }

    fun fenCharFromPiece(p: Int): Char = when (p) {
        WP -> 'P'
        WN -> 'N'
        WB -> 'B'
        WR -> 'R'
        WQ -> 'Q'
        WK -> 'K'
        BP -> 'p'
        BN -> 'n'
        BB -> 'b'
        BR -> 'r'
        BQ -> 'q'
        BK -> 'k'
        else -> ' '
    }

    fun pieceMaterialValue(type: Int): Int = when (type) {
        PAWN -> 1
        KNIGHT, BISHOP -> 3
        ROOK -> 5
        QUEEN -> 9
        else -> 0
    }
}

/**
 * Compact move encoding packed into a single Int to avoid object churn during search:
 * bits 0..5:   from (0..63)
 * bits 6..11:  to (0..63)
 * bits 12..14: promotion piece type (0 or 2..5)
 * bits 15..19: flags (FLAG_*)
 * bits 20..23: captured piece (type only, 0..6) for fast display/ordering
 */
object MovePack {
    const val NULL_MOVE = 0

    fun pack(from: Int, to: Int, promotion: Int = 0, flags: Int = 0, capturedType: Int = 0): Int {
        return (from and 0x3F) or
            ((to and 0x3F) shl 6) or
            ((promotion and 0x7) shl 12) or
            ((flags and 0x1F) shl 15) or
            ((capturedType and 0x7) shl 20)
    }

    fun from(m: Int): Int = m and 0x3F
    fun to(m: Int): Int = (m ushr 6) and 0x3F
    fun promotion(m: Int): Int = (m ushr 12) and 0x7
    fun flags(m: Int): Int = (m ushr 15) and 0x1F
    fun capturedType(m: Int): Int = (m ushr 20) and 0x7

    fun isCapture(m: Int): Boolean = (flags(m) and ChessConst.FLAG_CAPTURE) != 0
    fun isEnPassant(m: Int): Boolean = (flags(m) and ChessConst.FLAG_EN_PASSANT) != 0
    fun isCastleKS(m: Int): Boolean = (flags(m) and ChessConst.FLAG_CASTLE_KS) != 0
    fun isCastleQS(m: Int): Boolean = (flags(m) and ChessConst.FLAG_CASTLE_QS) != 0
    fun isCastle(m: Int): Boolean = (flags(m) and (ChessConst.FLAG_CASTLE_KS or ChessConst.FLAG_CASTLE_QS)) != 0
    fun isDoublePawn(m: Int): Boolean = (flags(m) and ChessConst.FLAG_DOUBLE_PAWN) != 0
    fun isPromotion(m: Int): Boolean = promotion(m) != 0

    fun toUci(m: Int): String {
        val sb = StringBuilder(5)
        sb.append(ChessConst.squareName(from(m)))
        sb.append(ChessConst.squareName(to(m)))
        val p = promotion(m)
        if (p != 0) sb.append(ChessConst.pieceLetter(p).lowercaseChar())
        return sb.toString()
    }
}

enum class GameMode {
    TWO_PLAYER,
    VS_COMPUTER
}

enum class Difficulty(val label: String, val maxDepth: Int, val timeLimitMs: Long, val jitter: Int) {
    EASY("Easy", 2, 180L, 48),
    MEDIUM("Medium", 4, 480L, 12),
    HARD("Hard", 6, 1150L, 0)
}

enum class GameOutcome {
    ONGOING,
    CHECK,
    WHITE_WINS_CHECKMATE,
    BLACK_WINS_CHECKMATE,
    DRAW_STALEMATE,
    DRAW_INSUFFICIENT_MATERIAL,
    DRAW_THREEFOLD_REPETITION,
    DRAW_FIFTY_MOVE_RULE;

    val isGameOver: Boolean
        get() = this != ONGOING && this != CHECK

    fun describe(sideToMove: Int): String = when (this) {
        ONGOING -> if (sideToMove == ChessConst.WHITE) "White to move" else "Black to move"
        CHECK -> if (sideToMove == ChessConst.WHITE) "White in check" else "Black in check"
        WHITE_WINS_CHECKMATE -> "Checkmate — White wins"
        BLACK_WINS_CHECKMATE -> "Checkmate — Black wins"
        DRAW_STALEMATE -> "Draw by stalemate"
        DRAW_INSUFFICIENT_MATERIAL -> "Draw by insufficient material"
        DRAW_THREEFOLD_REPETITION -> "Draw by threefold repetition"
        DRAW_FIFTY_MOVE_RULE -> "Draw by fifty-move rule"
    }
}

data class MoveRecord(
    val move: Int,
    val san: String,
    val color: Int,
    val fullMoveNumber: Int
)

/**
 * Deterministic Zobrist hashing keys for position repetition checks and transposition table.
 */
object Zobrist {
    val pieceKeys = Array(15) { LongArray(64) }
    val castleKeys = LongArray(16)
    val epFileKeys = LongArray(8)
    val sideKey: Long

    init {
        // SplitMix64 deterministic PRNG
        var state = 0x517cc1b727220a95L
        fun nextLong(): Long {
            state += -0x61c8864680b583ebL
            var z = state
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
            return z xor (z ushr 31)
        }
        for (p in 1..14) {
            if (p == 7 || p == 8) continue
            for (sq in 0..63) {
                pieceKeys[p][sq] = nextLong()
            }
        }
        for (c in 0..15) castleKeys[c] = nextLong()
        for (f in 0..7) epFileKeys[f] = nextLong()
        sideKey = nextLong()
    }
}
