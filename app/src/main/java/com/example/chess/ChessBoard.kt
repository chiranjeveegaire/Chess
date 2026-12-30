package com.example.chess

import com.example.chess.ChessConst.BISHOP
import com.example.chess.ChessConst.BLACK
import com.example.chess.ChessConst.CASTLE_BK
import com.example.chess.ChessConst.CASTLE_BQ
import com.example.chess.ChessConst.CASTLE_WK
import com.example.chess.ChessConst.CASTLE_WQ
import com.example.chess.ChessConst.EMPTY
import com.example.chess.ChessConst.FLAG_CAPTURE
import com.example.chess.ChessConst.FLAG_CASTLE_KS
import com.example.chess.ChessConst.FLAG_CASTLE_QS
import com.example.chess.ChessConst.FLAG_DOUBLE_PAWN
import com.example.chess.ChessConst.FLAG_EN_PASSANT
import com.example.chess.ChessConst.INITIAL_FEN
import com.example.chess.ChessConst.KING
import com.example.chess.ChessConst.KNIGHT
import com.example.chess.ChessConst.PAWN
import com.example.chess.ChessConst.QUEEN
import com.example.chess.ChessConst.ROOK
import com.example.chess.ChessConst.WHITE
import com.example.chess.ChessConst.fileOf
import com.example.chess.ChessConst.makePiece
import com.example.chess.ChessConst.opposite
import com.example.chess.ChessConst.pieceColor
import com.example.chess.ChessConst.pieceType
import com.example.chess.ChessConst.rankOf
import com.example.chess.ChessConst.square

/**
 * Full standard chess rules engine with exact legal move validation,
 * Zobrist repetition tracking, undo stack, SAN formatting, FEN I/O, and perft.
 * Designed for zero-GC speed during alpha-beta search.
 */
class ChessBoard {

    val squares = IntArray(64)
    var sideToMove: Int = WHITE
        private set
    var castlingRights: Int = ChessConst.CASTLE_ALL
        private set
    var enPassantSquare: Int = -1
        private set
    var halfMoveClock: Int = 0
        private set
    var fullMoveNumber: Int = 1
        private set
    var zobristHash: Long = 0L
        private set

    val kingSquare = IntArray(2) { -1 }

    // Internal fast undo stack (supports search & game undo)
    private data class UndoEntry(
        val move: Int,
        val capturedPiece: Int,
        val prevCastling: Int,
        val prevEnPassant: Int,
        val prevHalfMove: Int,
        val prevFullMove: Int,
        val prevHash: Long,
        val prevKingSq: Int
    )

    private val undoStack = ArrayList<UndoEntry>(256)
    private val hashHistory = ArrayList<Long>(256)
    val moveHistory = ArrayList<MoveRecord>(128)
    private val capturedByWhite = ArrayList<Int>(16)
    private val capturedByBlack = ArrayList<Int>(16)

    // Pre-allocated scratch buffers for attack/move checks
    private val knightOffsets = intArrayOf(-17, -15, -10, -6, 6, 10, 15, 17)
    private val kingOffsets = intArrayOf(-9, -8, -7, -1, 1, 7, 8, 9)

    init {
        reset()
    }

    fun reset() {
        loadFen(INITIAL_FEN)
    }

    fun copy(): ChessBoard {
        val c = ChessBoard()
        System.arraycopy(squares, 0, c.squares, 0, 64)
        c.sideToMove = sideToMove
        c.castlingRights = castlingRights
        c.enPassantSquare = enPassantSquare
        c.halfMoveClock = halfMoveClock
        c.fullMoveNumber = fullMoveNumber
        c.zobristHash = zobristHash
        c.kingSquare[0] = kingSquare[0]
        c.kingSquare[1] = kingSquare[1]
        c.undoStack.clear()
        c.undoStack.addAll(undoStack)
        c.hashHistory.clear()
        c.hashHistory.addAll(hashHistory)
        c.moveHistory.clear()
        c.moveHistory.addAll(moveHistory)
        c.capturedByWhite.clear()
        c.capturedByWhite.addAll(capturedByWhite)
        c.capturedByBlack.clear()
        c.capturedByBlack.addAll(capturedByBlack)
        return c
    }

    /** Copies only the search-relevant board state (no MoveRecord allocations). */
    fun copyForSearch(): ChessBoard {
        val c = ChessBoard()
        System.arraycopy(squares, 0, c.squares, 0, 64)
        c.sideToMove = sideToMove
        c.castlingRights = castlingRights
        c.enPassantSquare = enPassantSquare
        c.halfMoveClock = halfMoveClock
        c.fullMoveNumber = fullMoveNumber
        c.zobristHash = zobristHash
        c.kingSquare[0] = kingSquare[0]
        c.kingSquare[1] = kingSquare[1]
        c.undoStack.clear()
        c.hashHistory.clear()
        c.hashHistory.addAll(hashHistory)
        c.moveHistory.clear()
        c.capturedByWhite.clear()
        c.capturedByBlack.clear()
        return c
    }

    fun loadFen(fen: String): Boolean {
        val parts = fen.trim().split(Regex("\\s+"))
        if (parts.size < 4) return false

        val newSquares = IntArray(64)
        val rows = parts[0].split('/')
        if (rows.size != 8) return false

        var wk = -1
        var bk = -1
        for (r in 0..7) {
            val rank = 7 - r
            val rowStr = rows[r]
            var file = 0
            for (ch in rowStr) {
                if (ch in '1'..'8') {
                    file += (ch - '0')
                } else {
                    if (file > 7) return false
                    val piece = ChessConst.pieceFromFenChar(ch)
                    if (piece == EMPTY) return false
                    val sq = square(file, rank)
                    newSquares[sq] = piece
                    if (piece == ChessConst.WK) wk = sq
                    if (piece == ChessConst.BK) bk = sq
                    file++
                }
            }
            if (file != 8) return false
        }

        val stm = when (parts[1]) {
            "w" -> WHITE
            "b" -> BLACK
            else -> return false
        }

        var cr = 0
        val crStr = parts[2]
        if (crStr != "-") {
            for (ch in crStr) {
                when (ch) {
                    'K' -> cr = cr or CASTLE_WK
                    'Q' -> cr = cr or CASTLE_WQ
                    'k' -> cr = cr or CASTLE_BK
                    'q' -> cr = cr or CASTLE_BQ
                }
            }
        }

        val ep = if (parts[3] == "-") -1 else ChessConst.parseSquare(parts[3])
        val hmc = if (parts.size >= 5) parts[4].toIntOrNull() ?: 0 else 0
        val fmn = if (parts.size >= 6) parts[5].toIntOrNull() ?: 1 else 1

        System.arraycopy(newSquares, 0, squares, 0, 64)
        sideToMove = stm
        castlingRights = cr
        enPassantSquare = ep
        halfMoveClock = hmc.coerceAtLeast(0)
        fullMoveNumber = fmn.coerceAtLeast(1)
        kingSquare[WHITE] = wk
        kingSquare[BLACK] = bk

        undoStack.clear()
        moveHistory.clear()
        capturedByWhite.clear()
        capturedByBlack.clear()
        zobristHash = computeFullHash()
        hashHistory.clear()
        hashHistory.add(zobristHash)
        return true
    }

    fun toFen(): String {
        val sb = StringBuilder(72)
        for (rank in 7 downTo 0) {
            var emptyCount = 0
            for (file in 0..7) {
                val p = squares[square(file, rank)]
                if (p == EMPTY) {
                    emptyCount++
                } else {
                    if (emptyCount > 0) {
                        sb.append(emptyCount)
                        emptyCount = 0
                    }
                    sb.append(ChessConst.fenCharFromPiece(p))
                }
            }
            if (emptyCount > 0) sb.append(emptyCount)
            if (rank > 0) sb.append('/')
        }
        sb.append(if (sideToMove == WHITE) " w " else " b ")
        if (castlingRights == 0) {
            sb.append('-')
        } else {
            if ((castlingRights and CASTLE_WK) != 0) sb.append('K')
            if ((castlingRights and CASTLE_WQ) != 0) sb.append('Q')
            if ((castlingRights and CASTLE_BK) != 0) sb.append('k')
            if ((castlingRights and CASTLE_BQ) != 0) sb.append('q')
        }
        sb.append(' ')
        sb.append(if (enPassantSquare >= 0) ChessConst.squareName(enPassantSquare) else "-")
        sb.append(' ')
        sb.append(halfMoveClock)
        sb.append(' ')
        sb.append(fullMoveNumber)
        return sb.toString()
    }

    private fun hasEffectiveEnPassant(): Boolean {
        val ep = enPassantSquare
        if (ep < 0) return false
        val epFile = fileOf(ep)
        val epRank = rankOf(ep)
        // Side to move pawn must sit beside the pawn that just double-stepped
        val pawnRank = if (sideToMove == WHITE) epRank - 1 else epRank + 1
        if (pawnRank !in 0..7) return false
        val myPawn = makePiece(sideToMove, PAWN)
        if (epFile > 0 && squares[square(epFile - 1, pawnRank)] == myPawn) return true
        if (epFile < 7 && squares[square(epFile + 1, pawnRank)] == myPawn) return true
        return false
    }

    private fun computeFullHash(): Long {
        var h = 0L
        for (sq in 0..63) {
            val p = squares[sq]
            if (p != EMPTY) h = h xor Zobrist.pieceKeys[p][sq]
        }
        h = h xor Zobrist.castleKeys[castlingRights]
        if (sideToMove == BLACK) h = h xor Zobrist.sideKey
        if (enPassantSquare >= 0 && hasEffectiveEnPassant()) {
            h = h xor Zobrist.epFileKeys[fileOf(enPassantSquare)]
        }
        return h
    }

    fun isInCheck(color: Int): Boolean {
        val kSq = kingSquare[color]
        if (kSq < 0) return false
        return isSquareAttacked(kSq, opposite(color))
    }

    fun isSquareAttacked(sq: Int, byColor: Int): Boolean {
        val f = fileOf(sq)
        val r = rankOf(sq)

        // Pawn attacks
        val enemyPawn = makePiece(byColor, PAWN)
        val pawnSrcRank = if (byColor == WHITE) r - 1 else r + 1
        if (pawnSrcRank in 0..7) {
            if (f > 0 && squares[square(f - 1, pawnSrcRank)] == enemyPawn) return true
            if (f < 7 && squares[square(f + 1, pawnSrcRank)] == enemyPawn) return true
        }

        // Knight attacks
        val enemyKnight = makePiece(byColor, KNIGHT)
        for (off in knightOffsets) {
            val nSq = sq + off
            if (nSq in 0..63) {
                val df = fileOf(nSq) - f
                val dr = rankOf(nSq) - r
                if (df * df + dr * dr == 5 && squares[nSq] == enemyKnight) return true
            }
        }

        // King attacks
        val enemyKing = makePiece(byColor, KING)
        for (off in kingOffsets) {
            val kSq = sq + off
            if (kSq in 0..63) {
                val df = fileOf(kSq) - f
                val dr = rankOf(kSq) - r
                if (df in -1..1 && dr in -1..1 && squares[kSq] == enemyKing) return true
            }
        }

        // Diagonal sliders (Bishop / Queen)
        val enemyBishop = makePiece(byColor, BISHOP)
        val enemyQueen = makePiece(byColor, QUEEN)
        if (rayAttacked(f, r, 1, 1, enemyBishop, enemyQueen)) return true
        if (rayAttacked(f, r, 1, -1, enemyBishop, enemyQueen)) return true
        if (rayAttacked(f, r, -1, 1, enemyBishop, enemyQueen)) return true
        if (rayAttacked(f, r, -1, -1, enemyBishop, enemyQueen)) return true

        // Orthogonal sliders (Rook / Queen)
        val enemyRook = makePiece(byColor, ROOK)
        if (rayAttacked(f, r, 1, 0, enemyRook, enemyQueen)) return true
        if (rayAttacked(f, r, -1, 0, enemyRook, enemyQueen)) return true
        if (rayAttacked(f, r, 0, 1, enemyRook, enemyQueen)) return true
        if (rayAttacked(f, r, 0, -1, enemyRook, enemyQueen)) return true

        return false
    }

    private fun rayAttacked(f: Int, r: Int, df: Int, dr: Int, p1: Int, p2: Int): Boolean {
        var cf = f + df
        var cr = r + dr
        while (cf in 0..7 && cr in 0..7) {
            val p = squares[square(cf, cr)]
            if (p != EMPTY) return p == p1 || p == p2
            cf += df
            cr += dr
        }
        return false
    }

    /** Generates all legal moves into [out] (returns count added). */
    fun generateLegalMoves(out: IntArray, capturesOnly: Boolean = false): Int {
        val pseudo = IntArray(220)
        val pseudoCount = generatePseudoLegalMoves(pseudo, capturesOnly)
        var legalCount = 0
        val movingSide = sideToMove
        for (i in 0 until pseudoCount) {
            val m = pseudo[i]
            makeMoveRaw(m)
            if (!isInCheck(movingSide)) {
                out[legalCount++] = m
            }
            undoMoveRaw()
        }
        return legalCount
    }

    fun getLegalMoves(): IntArray {
        val buf = IntArray(220)
        val n = generateLegalMoves(buf, false)
        return buf.copyOf(n)
    }

    fun getLegalMovesFrom(fromSq: Int): IntArray {
        val all = IntArray(220)
        val n = generateLegalMoves(all, false)
        val filtered = IntArray(32)
        var count = 0
        for (i in 0 until n) {
            if (MovePack.from(all[i]) == fromSq) {
                filtered[count++] = all[i]
            }
        }
        return filtered.copyOf(count)
    }

    fun hasAnyLegalMove(): Boolean {
        val pseudo = IntArray(220)
        val count = generatePseudoLegalMoves(pseudo, false)
        val movingSide = sideToMove
        for (i in 0 until count) {
            makeMoveRaw(pseudo[i])
            val ok = !isInCheck(movingSide)
            undoMoveRaw()
            if (ok) return true
        }
        return false
    }

    /** Generates pseudo-legal moves (castling already verifies check/path safety). */
    fun generatePseudoLegalMoves(out: IntArray, capturesOnly: Boolean): Int {
        var count = 0
        val color = sideToMove
        val enemy = opposite(color)
        val pawnDir = if (color == WHITE) 1 else -1
        val startRank = if (color == WHITE) 1 else 6
        val promoRank = if (color == WHITE) 7 else 0

        for (sq in 0..63) {
            val piece = squares[sq]
            if (piece == EMPTY || pieceColor(piece) != color) continue
            val type = pieceType(piece)
            val f = fileOf(sq)
            val r = rankOf(sq)

            when (type) {
                PAWN -> {
                    val nr = r + pawnDir
                    if (nr in 0..7) {
                        // Captures
                        for (df in -1..1 step 2) {
                            val nf = f + df
                            if (nf in 0..7) {
                                val to = square(nf, nr)
                                val target = squares[to]
                                if (target != EMPTY && pieceColor(target) == enemy) {
                                    val capType = pieceType(target)
                                    if (nr == promoRank) {
                                        out[count++] = MovePack.pack(sq, to, QUEEN, FLAG_CAPTURE, capType)
                                        out[count++] = MovePack.pack(sq, to, ROOK, FLAG_CAPTURE, capType)
                                        out[count++] = MovePack.pack(sq, to, BISHOP, FLAG_CAPTURE, capType)
                                        out[count++] = MovePack.pack(sq, to, KNIGHT, FLAG_CAPTURE, capType)
                                    } else {
                                        out[count++] = MovePack.pack(sq, to, 0, FLAG_CAPTURE, capType)
                                    }
                                } else if (to == enPassantSquare) {
                                    out[count++] = MovePack.pack(sq, to, 0, FLAG_CAPTURE or FLAG_EN_PASSANT, PAWN)
                                }
                            }
                        }
                        // Quiet push & promotion
                        val fwd = square(f, nr)
                        if (squares[fwd] == EMPTY) {
                            if (nr == promoRank) {
                                out[count++] = MovePack.pack(sq, fwd, QUEEN, 0, 0)
                                out[count++] = MovePack.pack(sq, fwd, ROOK, 0, 0)
                                out[count++] = MovePack.pack(sq, fwd, BISHOP, 0, 0)
                                out[count++] = MovePack.pack(sq, fwd, KNIGHT, 0, 0)
                            } else if (!capturesOnly) {
                                out[count++] = MovePack.pack(sq, fwd, 0, 0, 0)
                                if (r == startRank) {
                                    val fwd2 = square(f, r + pawnDir * 2)
                                    if (squares[fwd2] == EMPTY) {
                                        out[count++] = MovePack.pack(sq, fwd2, 0, FLAG_DOUBLE_PAWN, 0)
                                    }
                                }
                            }
                        }
                    }
                }

                KNIGHT -> {
                    for (off in knightOffsets) {
                        val to = sq + off
                        if (to in 0..63) {
                            val df = fileOf(to) - f
                            val dr = rankOf(to) - r
                            if (df * df + dr * dr == 5) {
                                val t = squares[to]
                                if (t == EMPTY) {
                                    if (!capturesOnly) out[count++] = MovePack.pack(sq, to)
                                } else if (pieceColor(t) == enemy) {
                                    out[count++] = MovePack.pack(sq, to, 0, FLAG_CAPTURE, pieceType(t))
                                }
                            }
                        }
                    }
                }

                BISHOP -> {
                    count = addSliderMoves(out, count, sq, f, r, 1, 1, enemy, capturesOnly)
                    count = addSliderMoves(out, count, sq, f, r, 1, -1, enemy, capturesOnly)
                    count = addSliderMoves(out, count, sq, f, r, -1, 1, enemy, capturesOnly)
                    count = addSliderMoves(out, count, sq, f, r, -1, -1, enemy, capturesOnly)
                }

                ROOK -> {
                    count = addSliderMoves(out, count, sq, f, r, 1, 0, enemy, capturesOnly)
                    count = addSliderMoves(out, count, sq, f, r, -1, 0, enemy, capturesOnly)
                    count = addSliderMoves(out, count, sq, f, r, 0, 1, enemy, capturesOnly)
                    count = addSliderMoves(out, count, sq, f, r, 0, -1, enemy, capturesOnly)
                }

                QUEEN -> {
                    count = addSliderMoves(out, count, sq, f, r, 1, 1, enemy, capturesOnly)
                    count = addSliderMoves(out, count, sq, f, r, 1, -1, enemy, capturesOnly)
                    count = addSliderMoves(out, count, sq, f, r, -1, 1, enemy, capturesOnly)
                    count = addSliderMoves(out, count, sq, f, r, -1, -1, enemy, capturesOnly)
                    count = addSliderMoves(out, count, sq, f, r, 1, 0, enemy, capturesOnly)
                    count = addSliderMoves(out, count, sq, f, r, -1, 0, enemy, capturesOnly)
                    count = addSliderMoves(out, count, sq, f, r, 0, 1, enemy, capturesOnly)
                    count = addSliderMoves(out, count, sq, f, r, 0, -1, enemy, capturesOnly)
                }

                KING -> {
                    for (off in kingOffsets) {
                        val to = sq + off
                        if (to in 0..63) {
                            val df = fileOf(to) - f
                            val dr = rankOf(to) - r
                            if (df in -1..1 && dr in -1..1) {
                                val t = squares[to]
                                if (t == EMPTY) {
                                    if (!capturesOnly) out[count++] = MovePack.pack(sq, to)
                                } else if (pieceColor(t) == enemy) {
                                    out[count++] = MovePack.pack(sq, to, 0, FLAG_CAPTURE, pieceType(t))
                                }
                            }
                        }
                    }

                    // Castling (only when not capturesOnly)
                    if (!capturesOnly) {
                        if (color == WHITE && sq == 4) {
                            if ((castlingRights and CASTLE_WK) != 0 &&
                                squares[5] == EMPTY && squares[6] == EMPTY &&
                                squares[7] == ChessConst.WR &&
                                !isSquareAttacked(4, BLACK) &&
                                !isSquareAttacked(5, BLACK) &&
                                !isSquareAttacked(6, BLACK)
                            ) {
                                out[count++] = MovePack.pack(4, 6, 0, FLAG_CASTLE_KS, 0)
                            }
                            if ((castlingRights and CASTLE_WQ) != 0 &&
                                squares[3] == EMPTY && squares[2] == EMPTY && squares[1] == EMPTY &&
                                squares[0] == ChessConst.WR &&
                                !isSquareAttacked(4, BLACK) &&
                                !isSquareAttacked(3, BLACK) &&
                                !isSquareAttacked(2, BLACK)
                            ) {
                                out[count++] = MovePack.pack(4, 2, 0, FLAG_CASTLE_QS, 0)
                            }
                        } else if (color == BLACK && sq == 60) {
                            if ((castlingRights and CASTLE_BK) != 0 &&
                                squares[61] == EMPTY && squares[62] == EMPTY &&
                                squares[63] == ChessConst.BR &&
                                !isSquareAttacked(60, WHITE) &&
                                !isSquareAttacked(61, WHITE) &&
                                !isSquareAttacked(62, WHITE)
                            ) {
                                out[count++] = MovePack.pack(60, 62, 0, FLAG_CASTLE_KS, 0)
                            }
                            if ((castlingRights and CASTLE_BQ) != 0 &&
                                squares[59] == EMPTY && squares[58] == EMPTY && squares[57] == EMPTY &&
                                squares[56] == ChessConst.BR &&
                                !isSquareAttacked(60, WHITE) &&
                                !isSquareAttacked(59, WHITE) &&
                                !isSquareAttacked(58, WHITE)
                            ) {
                                out[count++] = MovePack.pack(60, 58, 0, FLAG_CASTLE_QS, 0)
                            }
                        }
                    }
                }
            }
        }
        return count
    }

    private fun addSliderMoves(
        out: IntArray,
        startCount: Int,
        sq: Int,
        f: Int,
        r: Int,
        df: Int,
        dr: Int,
        enemy: Int,
        capturesOnly: Boolean
    ): Int {
        var count = startCount
        var cf = f + df
        var cr = r + dr
        while (cf in 0..7 && cr in 0..7) {
            val to = square(cf, cr)
            val t = squares[to]
            if (t == EMPTY) {
                if (!capturesOnly) out[count++] = MovePack.pack(sq, to)
            } else {
                if (pieceColor(t) == enemy) {
                    out[count++] = MovePack.pack(sq, to, 0, FLAG_CAPTURE, pieceType(t))
                }
                break
            }
            cf += df
            cr += dr
        }
        return count
    }

    /** Internal fast move execution (no legality check, no SAN). */
    fun makeMoveRaw(move: Int) {
        val from = MovePack.from(move)
        val to = MovePack.to(move)
        val promo = MovePack.promotion(move)
        val flags = MovePack.flags(move)
        val piece = squares[from]
        val color = sideToMove
        val type = pieceType(piece)

        val prevCastling = castlingRights
        val prevEp = enPassantSquare
        val prevHalf = halfMoveClock
        val prevFull = fullMoveNumber
        val prevHash = zobristHash
        val prevKingSq = kingSquare[color]

        val capturedPiece = if ((flags and FLAG_EN_PASSANT) != 0) {
            val epCapSq = square(fileOf(to), rankOf(from))
            squares[epCapSq]
        } else {
            squares[to]
        }

        undoStack.add(
            UndoEntry(move, capturedPiece, prevCastling, prevEp, prevHalf, prevFull, prevHash, prevKingSq)
        )

        var h = zobristHash
        // Remove previous ep key if it was effective
        if (prevEp >= 0 && hasEffectiveEnPassant()) {
            h = h xor Zobrist.epFileKeys[fileOf(prevEp)]
        }
        h = h xor Zobrist.castleKeys[prevCastling]

        // Move piece
        squares[from] = EMPTY
        h = h xor Zobrist.pieceKeys[piece][from]

        if ((flags and FLAG_EN_PASSANT) != 0) {
            val epCapSq = square(fileOf(to), rankOf(from))
            squares[epCapSq] = EMPTY
            h = h xor Zobrist.pieceKeys[capturedPiece][epCapSq]
        } else if (capturedPiece != EMPTY) {
            h = h xor Zobrist.pieceKeys[capturedPiece][to]
        }

        val placedPiece = if (promo != 0) makePiece(color, promo) else piece
        squares[to] = placedPiece
        h = h xor Zobrist.pieceKeys[placedPiece][to]

        // Update castling rook
        if ((flags and FLAG_CASTLE_KS) != 0) {
            if (color == WHITE) {
                squares[7] = EMPTY
                squares[5] = ChessConst.WR
                h = h xor Zobrist.pieceKeys[ChessConst.WR][7] xor Zobrist.pieceKeys[ChessConst.WR][5]
            } else {
                squares[63] = EMPTY
                squares[61] = ChessConst.BR
                h = h xor Zobrist.pieceKeys[ChessConst.BR][63] xor Zobrist.pieceKeys[ChessConst.BR][61]
            }
        } else if ((flags and FLAG_CASTLE_QS) != 0) {
            if (color == WHITE) {
                squares[0] = EMPTY
                squares[3] = ChessConst.WR
                h = h xor Zobrist.pieceKeys[ChessConst.WR][0] xor Zobrist.pieceKeys[ChessConst.WR][3]
            } else {
                squares[56] = EMPTY
                squares[59] = ChessConst.BR
                h = h xor Zobrist.pieceKeys[ChessConst.BR][56] xor Zobrist.pieceKeys[ChessConst.BR][59]
            }
        }

        // Update king square
        if (type == KING) {
            kingSquare[color] = to
        }

        // Update castling rights
        var newCr = prevCastling
        when (from) {
            4 -> newCr = newCr and (CASTLE_WK or CASTLE_WQ).inv()
            60 -> newCr = newCr and (CASTLE_BK or CASTLE_BQ).inv()
            0 -> newCr = newCr and CASTLE_WQ.inv()
            7 -> newCr = newCr and CASTLE_WK.inv()
            56 -> newCr = newCr and CASTLE_BQ.inv()
            63 -> newCr = newCr and CASTLE_BK.inv()
        }
        when (to) {
            0 -> newCr = newCr and CASTLE_WQ.inv()
            7 -> newCr = newCr and CASTLE_WK.inv()
            56 -> newCr = newCr and CASTLE_BQ.inv()
            63 -> newCr = newCr and CASTLE_BK.inv()
        }
        castlingRights = newCr
        h = h xor Zobrist.castleKeys[newCr]

        // Update en passant square
        enPassantSquare = if ((flags and FLAG_DOUBLE_PAWN) != 0) {
            (from + to) ushr 1
        } else {
            -1
        }

        // Update clocks
        if (type == PAWN || capturedPiece != EMPTY) {
            halfMoveClock = 0
        } else {
            halfMoveClock++
        }
        if (color == BLACK) {
            fullMoveNumber++
        }

        // Flip side
        sideToMove = opposite(color)
        h = h xor Zobrist.sideKey

        if (enPassantSquare >= 0 && hasEffectiveEnPassant()) {
            h = h xor Zobrist.epFileKeys[fileOf(enPassantSquare)]
        }

        zobristHash = h
        hashHistory.add(h)
    }

    fun undoMoveRaw() {
        val entry = undoStack.removeAt(undoStack.size - 1)
        val move = entry.move
        val from = MovePack.from(move)
        val to = MovePack.to(move)
        val promo = MovePack.promotion(move)
        val flags = MovePack.flags(move)

        val prevSide = opposite(sideToMove)
        sideToMove = prevSide

        val movedPiece = if (promo != 0) makePiece(prevSide, PAWN) else squares[to]
        squares[from] = movedPiece

        if ((flags and FLAG_EN_PASSANT) != 0) {
            squares[to] = EMPTY
            val epCapSq = square(fileOf(to), rankOf(from))
            squares[epCapSq] = entry.capturedPiece
        } else {
            squares[to] = entry.capturedPiece
        }

        if ((flags and FLAG_CASTLE_KS) != 0) {
            if (prevSide == WHITE) {
                squares[7] = ChessConst.WR
                squares[5] = EMPTY
            } else {
                squares[63] = ChessConst.BR
                squares[61] = EMPTY
            }
        } else if ((flags and FLAG_CASTLE_QS) != 0) {
            if (prevSide == WHITE) {
                squares[0] = ChessConst.WR
                squares[3] = EMPTY
            } else {
                squares[56] = ChessConst.BR
                squares[59] = EMPTY
            }
        }

        castlingRights = entry.prevCastling
        enPassantSquare = entry.prevEnPassant
        halfMoveClock = entry.prevHalfMove
        fullMoveNumber = entry.prevFullMove
        zobristHash = entry.prevHash
        kingSquare[prevSide] = entry.prevKingSq

        hashHistory.removeAt(hashHistory.size - 1)
    }

    /**
     * Validates and applies a legal move, updating SAN moveHistory and captured piece lists.
     * Returns true if legal and applied, false if illegal.
     */
    fun makeMove(move: Int): Boolean {
        val legal = IntArray(220)
        val n = generateLegalMoves(legal, false)
        var matched = MovePack.NULL_MOVE
        for (i in 0 until n) {
            if (legal[i] == move) {
                matched = legal[i]
                break
            }
        }
        if (matched == MovePack.NULL_MOVE) return false

        val color = sideToMove
        val moveNum = fullMoveNumber
        val sanBase = buildSanBase(matched, legal, n)
        val capturedPiece = if (MovePack.isEnPassant(matched)) {
            makePiece(opposite(color), PAWN)
        } else {
            squares[MovePack.to(matched)]
        }

        makeMoveRaw(matched)

        // Append + or # suffix
        val outcome = getGameOutcome()
        val san = when (outcome) {
            GameOutcome.WHITE_WINS_CHECKMATE, GameOutcome.BLACK_WINS_CHECKMATE -> "$sanBase#"
            GameOutcome.CHECK -> "$sanBase+"
            else -> sanBase
        }

        if (capturedPiece != EMPTY) {
            if (color == WHITE) capturedByWhite.add(pieceType(capturedPiece))
            else capturedByBlack.add(pieceType(capturedPiece))
        }
        moveHistory.add(MoveRecord(matched, san, color, moveNum))
        return true
    }

    /** Finds and executes a legal move matching (from, to, promotion). */
    fun makeMoveCoords(from: Int, to: Int, promotion: Int = 0): Boolean {
        val legal = IntArray(220)
        val n = generateLegalMoves(legal, false)
        for (i in 0 until n) {
            val m = legal[i]
            if (MovePack.from(m) == from && MovePack.to(m) == to && MovePack.promotion(m) == promotion) {
                return makeMove(m)
            }
        }
        return false
    }

    /** Returns true if there is a legal promotion move from [from] to [to]. */
    fun isPromotionMove(from: Int, to: Int): Boolean {
        val piece = squares[from]
        if (pieceType(piece) != PAWN || pieceColor(piece) != sideToMove) return false
        val targetRank = rankOf(to)
        val promoRank = if (sideToMove == WHITE) 7 else 0
        if (targetRank != promoRank) return false
        val legal = IntArray(220)
        val n = generateLegalMoves(legal, false)
        for (i in 0 until n) {
            val m = legal[i]
            if (MovePack.from(m) == from && MovePack.to(m) == to && MovePack.isPromotion(m)) {
                return true
            }
        }
        return false
    }

    fun canUndo(): Boolean = undoStack.isNotEmpty()

    fun undoMove(): Boolean {
        if (undoStack.isEmpty()) return false
        val lastRec = if (moveHistory.isNotEmpty()) moveHistory.removeAt(moveHistory.size - 1) else null
        undoMoveRaw()
        if (lastRec != null && MovePack.isCapture(lastRec.move)) {
            if (lastRec.color == WHITE && capturedByWhite.isNotEmpty()) {
                capturedByWhite.removeAt(capturedByWhite.size - 1)
            } else if (lastRec.color == BLACK && capturedByBlack.isNotEmpty()) {
                capturedByBlack.removeAt(capturedByBlack.size - 1)
            }
        }
        return true
    }

    fun lastMove(): Int = if (moveHistory.isNotEmpty()) moveHistory.last().move else MovePack.NULL_MOVE

    fun getCapturedBy(color: Int): List<Int> {
        val list = if (color == WHITE) capturedByWhite else capturedByBlack
        return list.sortedByDescending { ChessConst.pieceMaterialValue(it) }
    }

    fun materialAdvantage(): Int {
        var score = 0
        for (sq in 0..63) {
            val p = squares[sq]
            if (p != EMPTY) {
                val v = ChessConst.pieceMaterialValue(pieceType(p))
                score += if (pieceColor(p) == WHITE) v else -v
            }
        }
        return score
    }

    private fun buildSanBase(move: Int, legalMoves: IntArray, legalCount: Int): String {
        if (MovePack.isCastleKS(move)) return "O-O"
        if (MovePack.isCastleQS(move)) return "O-O-O"

        val from = MovePack.from(move)
        val to = MovePack.to(move)
        val piece = squares[from]
        val type = pieceType(piece)
        val capture = MovePack.isCapture(move)
        val promo = MovePack.promotion(move)
        val sb = StringBuilder(8)

        if (type == PAWN) {
            if (capture) {
                sb.append(('a' + fileOf(from)))
                sb.append('x')
            }
            sb.append(ChessConst.squareName(to))
            if (promo != 0) {
                sb.append('=')
                sb.append(ChessConst.pieceLetter(promo))
            }
        } else {
            sb.append(ChessConst.pieceLetter(type))
            // Disambiguation among other legal moves of same piece type to same square
            var sameFile = false
            var sameRank = false
            var otherExists = false
            val f = fileOf(from)
            val r = rankOf(from)
            for (i in 0 until legalCount) {
                val m = legalMoves[i]
                if (m == move) continue
                if (MovePack.to(m) != to) continue
                val otherPiece = squares[MovePack.from(m)]
                if (otherPiece == piece) {
                    otherExists = true
                    if (fileOf(MovePack.from(m)) == f) sameFile = true
                    if (rankOf(MovePack.from(m)) == r) sameRank = true
                }
            }
            if (otherExists) {
                if (!sameFile) {
                    sb.append(('a' + f))
                } else if (!sameRank) {
                    sb.append(('1' + r))
                } else {
                    sb.append(('a' + f))
                    sb.append(('1' + r))
                }
            }
            if (capture) sb.append('x')
            sb.append(ChessConst.squareName(to))
        }
        return sb.toString()
    }

    fun repetitionCount(): Int {
        val current = zobristHash
        var count = 0
        // Only check back as far as halfMoveClock allows (optimization + exactness)
        val minIdx = (hashHistory.size - 1 - halfMoveClock).coerceAtLeast(0)
        var i = hashHistory.size - 1
        while (i >= minIdx) {
            if (hashHistory[i] == current) count++
            i--
        }
        return count
    }

    fun isInsufficientMaterial(): Boolean {
        var whiteBishops = 0
        var blackBishops = 0
        var whiteKnights = 0
        var blackKnights = 0
        var whiteBishopColor = -1
        var blackBishopColor = -1

        for (sq in 0..63) {
            val p = squares[sq]
            if (p == EMPTY) continue
            val t = pieceType(p)
            when (t) {
                PAWN, ROOK, QUEEN -> return false
                BISHOP -> {
                    val sqColor = (fileOf(sq) + rankOf(sq)) and 1
                    if (pieceColor(p) == WHITE) {
                        whiteBishops++
                        whiteBishopColor = sqColor
                    } else {
                        blackBishops++
                        blackBishopColor = sqColor
                    }
                }
                KNIGHT -> {
                    if (pieceColor(p) == WHITE) whiteKnights++ else blackKnights++
                }
            }
        }

        val totalMinors = whiteBishops + blackBishops + whiteKnights + blackKnights
        // K vs K, K+B vs K, K+N vs K
        if (totalMinors <= 1) return true
        // K+B vs K+B on same color square
        if (whiteKnights == 0 && blackKnights == 0 &&
            whiteBishops == 1 && blackBishops == 1 &&
            whiteBishopColor == blackBishopColor
        ) {
            return true
        }
        return false
    }

    fun getGameOutcome(): GameOutcome {
        val inCheck = isInCheck(sideToMove)
        if (!hasAnyLegalMove()) {
            return if (inCheck) {
                if (sideToMove == WHITE) GameOutcome.BLACK_WINS_CHECKMATE
                else GameOutcome.WHITE_WINS_CHECKMATE
            } else {
                GameOutcome.DRAW_STALEMATE
            }
        }
        if (halfMoveClock >= 100) return GameOutcome.DRAW_FIFTY_MOVE_RULE
        if (repetitionCount() >= 3) return GameOutcome.DRAW_THREEFOLD_REPETITION
        if (isInsufficientMaterial()) return GameOutcome.DRAW_INSUFFICIENT_MATERIAL
        return if (inCheck) GameOutcome.CHECK else GameOutcome.ONGOING
    }

    /** Perft (performance test) counting leaf nodes at [depth] for rules correctness testing. */
    fun perft(depth: Int): Long {
        if (depth == 0) return 1L
        val moves = IntArray(220)
        val n = generateLegalMoves(moves, false)
        if (depth == 1) return n.toLong()
        var nodes = 0L
        for (i in 0 until n) {
            makeMoveRaw(moves[i])
            nodes += perft(depth - 1)
            undoMoveRaw()
        }
        return nodes
    }
}
