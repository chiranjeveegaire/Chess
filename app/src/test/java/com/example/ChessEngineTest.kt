package com.example

import com.example.chess.ChessAi
import com.example.chess.ChessBoard
import com.example.chess.ChessConst
import com.example.chess.Difficulty
import com.example.chess.GameOutcome
import com.example.chess.MovePack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rigorous automated verification of CG Chess rules engine and offline alpha-beta AI.
 */
class ChessEngineTest {

    private fun sq(name: String): Int = ChessConst.parseSquare(name)

    @Test
    fun initialPositionSetupAndQueens() {
        val board = ChessBoard()
        assertEquals(ChessConst.INITIAL_FEN, board.toFen())
        assertEquals(ChessConst.WHITE, board.sideToMove)
        assertEquals(ChessConst.WQ, board.squares[sq("d1")])
        assertEquals(ChessConst.WK, board.squares[sq("e1")])
        assertEquals(ChessConst.BQ, board.squares[sq("d8")])
        assertEquals(ChessConst.BK, board.squares[sq("e8")])
        assertEquals(20, board.getLegalMoves().size)
    }

    @Test
    fun perftStartingPositionDepth3() {
        val board = ChessBoard()
        assertEquals(20L, board.perft(1))
        assertEquals(400L, board.perft(2))
        assertEquals(8902L, board.perft(3))
    }

    @Test
    fun perftKiwipeteComplexPositionDepth2() {
        val board = ChessBoard()
        assertTrue(board.loadFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"))
        assertEquals(48L, board.perft(1))
        assertEquals(2039L, board.perft(2))
    }

    @Test
    fun turnAlternationAndIllegalMovesRejected() {
        val board = ChessBoard()
        // Black cannot move first
        assertFalse(board.makeMoveCoords(sq("e7"), sq("e5")))
        // White pawn cannot jump 3 squares or move sideways without capture
        assertFalse(board.makeMoveCoords(sq("e2"), sq("e5")))
        assertFalse(board.makeMoveCoords(sq("e2"), sq("d3")))
        // White moves e2-e4
        assertTrue(board.makeMoveCoords(sq("e2"), sq("e4")))
        assertEquals(ChessConst.BLACK, board.sideToMove)
        // White cannot move twice in a row
        assertFalse(board.makeMoveCoords(sq("d2"), sq("d4")))
        // Black moves e7-e5
        assertTrue(board.makeMoveCoords(sq("e7"), sq("e5")))
        assertEquals(ChessConst.WHITE, board.sideToMove)
        assertEquals("e4", board.moveHistory[0].san)
        assertEquals("e5", board.moveHistory[1].san)
    }

    @Test
    fun knightBishopRookQueenKingMovement() {
        val board = ChessBoard()
        // Knight jumps over pawns
        assertTrue(board.makeMoveCoords(sq("b1"), sq("c3")))
        // Black pawn
        assertTrue(board.makeMoveCoords(sq("e7"), sq("e5")))
        // Rook blocked on a1
        assertFalse(board.makeMoveCoords(sq("a1"), sq("a3")))
        // Open pawn for bishop & queen
        assertTrue(board.makeMoveCoords(sq("e2"), sq("e3")))
        assertTrue(board.makeMoveCoords(sq("b8"), sq("c6")))
        assertTrue(board.makeMoveCoords(sq("f1"), sq("c4")))
        assertTrue(board.makeMoveCoords(sq("g8"), sq("f6")))
        assertTrue(board.makeMoveCoords(sq("d1"), sq("h5")))
        assertEquals(ChessConst.WQ, board.squares[sq("h5")])
    }

    @Test
    fun castlingKingsideQueensideAndRestrictions() {
        val board = ChessBoard()
        assertTrue(board.loadFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"))
        // White can castle both ways
        assertTrue(board.makeMoveCoords(sq("e1"), sq("g1")))
        assertEquals(ChessConst.WK, board.squares[sq("g1")])
        assertEquals(ChessConst.WR, board.squares[sq("f1")])
        assertEquals("O-O", board.moveHistory.last().san)
        // Black castles queenside
        assertTrue(board.makeMoveCoords(sq("e8"), sq("c8")))
        assertEquals(ChessConst.BK, board.squares[sq("c8")])
        assertEquals(ChessConst.BR, board.squares[sq("d8")])
        assertEquals("O-O-O", board.moveHistory.last().san)

        // Cannot castle through check
        assertTrue(board.loadFen("4r3/8/8/8/8/8/8/R3K2R w KQ - 0 1"))
        assertFalse("King in check cannot castle", board.makeMoveCoords(sq("e1"), sq("g1")))
        assertTrue(board.loadFen("5r2/8/8/8/8/8/8/R3K2R w KQ - 0 1"))
        assertFalse("King cannot castle through attacked f1", board.makeMoveCoords(sq("e1"), sq("g1")))
        // Queenside IS allowed when f1 is attacked
        assertTrue(board.makeMoveCoords(sq("e1"), sq("c1")))
    }

    @Test
    fun enPassantCaptureAndHorizontalPinCheck() {
        val board = ChessBoard()
        // Normal en passant
        assertTrue(board.loadFen("4k3/3p4/8/4P3/8/8/8/4K3 b - - 0 1"))
        assertTrue(board.makeMoveCoords(sq("d7"), sq("d5")))
        assertEquals(sq("d6"), board.enPassantSquare)
        assertTrue(board.makeMoveCoords(sq("e5"), sq("d6")))
        assertEquals(ChessConst.WP, board.squares[sq("d6")])
        assertEquals(ChessConst.EMPTY, board.squares[sq("d5")])
        assertEquals("exd6", board.moveHistory.last().san)

        // Horizontal pin: capturing en passant exposes White King to Black Rook on a5!
        assertTrue(board.loadFen("4k3/3p4/8/r3P2K/8/8/8/8 b - - 0 1"))
        assertTrue(board.makeMoveCoords(sq("d7"), sq("d5")))
        assertFalse("En passant exposing own king to rook check must be illegal", board.makeMoveCoords(sq("e5"), sq("d6")))
    }

    @Test
    fun pawnPromotionAllFourPieces() {
        for (promo in listOf(ChessConst.QUEEN, ChessConst.ROOK, ChessConst.BISHOP, ChessConst.KNIGHT)) {
            val board = ChessBoard()
            assertTrue(board.loadFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1"))
            assertTrue(board.isPromotionMove(sq("a7"), sq("a8")))
            assertTrue(board.makeMoveCoords(sq("a7"), sq("a8"), promo))
            assertEquals(ChessConst.makePiece(ChessConst.WHITE, promo), board.squares[sq("a8")])
            val expectedLetter = ChessConst.pieceLetter(promo)
            assertTrue(board.moveHistory.last().san.contains("=$expectedLetter"))
        }
    }

    @Test
    fun foolsMateCheckmateDetection() {
        val board = ChessBoard()
        assertTrue(board.makeMoveCoords(sq("f2"), sq("f3")))
        assertTrue(board.makeMoveCoords(sq("e7"), sq("e5")))
        assertTrue(board.makeMoveCoords(sq("g2"), sq("g4")))
        assertTrue(board.makeMoveCoords(sq("d8"), sq("h4")))
        assertEquals(GameOutcome.BLACK_WINS_CHECKMATE, board.getGameOutcome())
        assertEquals("Qh4#", board.moveHistory.last().san)
    }

    @Test
    fun stalemateDetection() {
        val board = ChessBoard()
        assertTrue(board.loadFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1"))
        assertEquals(GameOutcome.DRAW_STALEMATE, board.getGameOutcome())
    }

    @Test
    fun insufficientMaterialDrawDetection() {
        val board = ChessBoard()
        assertTrue(board.loadFen("4k3/8/8/8/8/8/8/4K3 w - - 0 1"))
        assertEquals(GameOutcome.DRAW_INSUFFICIENT_MATERIAL, board.getGameOutcome())

        assertTrue(board.loadFen("4k3/8/8/8/8/8/5B2/4K3 w - - 0 1"))
        assertEquals(GameOutcome.DRAW_INSUFFICIENT_MATERIAL, board.getGameOutcome())

        // Same-color bishops draw
        assertTrue(board.loadFen("4k2b/8/8/8/8/8/8/4K2B w - - 0 1"))
        assertFalse(board.isInsufficientMaterial()) // a1 dark, h8 dark -> wait h8 is (7+7)=14 even(dark), h1 is (7+0)=7 odd(light) -> opposite colors!
        assertTrue(board.loadFen("4k1b1/8/8/8/8/8/8/4K2B w - - 0 1")) // g8 (6+7)=13 light, h1 (7+0)=7 light -> same color!
        assertEquals(GameOutcome.DRAW_INSUFFICIENT_MATERIAL, board.getGameOutcome())
    }

    @Test
    fun threefoldRepetitionDrawDetection() {
        val board = ChessBoard()
        // Initial pos (1)
        repeat(2) {
            assertTrue(board.makeMoveCoords(sq("g1"), sq("f3")))
            assertTrue(board.makeMoveCoords(sq("g8"), sq("f6")))
            assertTrue(board.makeMoveCoords(sq("f3"), sq("g1")))
            assertTrue(board.makeMoveCoords(sq("f6"), sq("g8")))
        }
        assertEquals(GameOutcome.DRAW_THREEFOLD_REPETITION, board.getGameOutcome())
    }

    @Test
    fun fiftyMoveRuleDrawDetection() {
        val board = ChessBoard()
        assertTrue(board.loadFen("4k3/8/8/8/8/8/R7/4K3 w - - 99 60"))
        assertEquals(GameOutcome.ONGOING, board.getGameOutcome())
        assertTrue(board.makeMoveCoords(sq("a2"), sq("a3")))
        assertEquals(100, board.halfMoveClock)
        assertEquals(GameOutcome.DRAW_FIFTY_MOVE_RULE, board.getGameOutcome())
    }

    @Test
    fun undoRestoresCompleteStateAndRestartWorks() {
        val board = ChessBoard()
        val initialFen = board.toFen()
        assertTrue(board.makeMoveCoords(sq("e2"), sq("e4")))
        val afterE4Fen = board.toFen()
        assertTrue(board.makeMoveCoords(sq("c7"), sq("c5")))
        assertTrue(board.makeMoveCoords(sq("g1"), sq("f3")))
        assertEquals(3, board.moveHistory.size)

        assertTrue(board.undoMove())
        assertTrue(board.undoMove())
        assertEquals(afterE4Fen, board.toFen())
        assertEquals(1, board.moveHistory.size)

        assertTrue(board.undoMove())
        assertEquals(initialFen, board.toFen())
        assertEquals(0, board.moveHistory.size)
        assertFalse(board.canUndo())

        // Restart
        assertTrue(board.makeMoveCoords(sq("d2"), sq("d4")))
        board.reset()
        assertEquals(initialFen, board.toFen())
        assertTrue(board.moveHistory.isEmpty())
    }

    @Test
    fun sanDisambiguationWorks() {
        val board = ChessBoard()
        // Two knights can both move to d2
        assertTrue(board.loadFen("4k3/8/8/8/8/8/8/1N2KN2 w - - 0 1"))
        assertTrue(board.makeMoveCoords(sq("b1"), sq("d2")))
        assertEquals("Nbd2", board.moveHistory.last().san)
    }

    @Test
    fun aiReturnsLegalMovesAndFindsMateInOne() {
        val ai = ChessAi()
        val board = ChessBoard()

        // Starting position across all 3 difficulties
        for (diff in Difficulty.entries) {
            val m = ai.findBestMove(board, diff)
            assertNotEquals(MovePack.NULL_MOVE, m)
            val legal = board.getLegalMoves()
            assertTrue("AI move must be legal for $diff", legal.contains(m))
        }

        // Mate in 1: White Queen on f7 / King on g6 / Black King on h8 -> Qg7# or Qh7#
        assertTrue(board.loadFen("7k/8/6K1/8/8/8/8/5Q2 w - - 0 1"))
        val mateMove = ai.findBestMove(board, Difficulty.MEDIUM)
        assertTrue(board.makeMove(mateMove))
        assertEquals(GameOutcome.WHITE_WINS_CHECKMATE, board.getGameOutcome())

        // AI plays White when human picks Black
        board.reset()
        val firstMove = ai.findBestMove(board, Difficulty.EASY)
        assertTrue(board.makeMove(firstMove))
        assertEquals(ChessConst.BLACK, board.sideToMove)
    }
}
