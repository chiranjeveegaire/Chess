package com.example.util

import android.content.Context
import android.content.SharedPreferences
import com.example.chess.ChessConst
import com.example.chess.Difficulty
import com.example.ui.AppTheme

/**
 * Minimal SharedPreferences persistence for offline CG Chess settings.
 */
class ChessPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("cg_chess_prefs", Context.MODE_PRIVATE)

    var appTheme: AppTheme
        get() = try {
            AppTheme.valueOf(prefs.getString("app_theme", AppTheme.DARK.name) ?: AppTheme.DARK.name)
        } catch (_: Exception) {
            AppTheme.DARK
        }
        set(value) = prefs.edit().putString("app_theme", value.name).apply()

    var soundEnabled: Boolean
        get() = prefs.getBoolean("sound_enabled", true)
        set(value) = prefs.edit().putBoolean("sound_enabled", value).apply()

    var showCoordinates: Boolean
        get() = prefs.getBoolean("show_coords", true)
        set(value) = prefs.edit().putBoolean("show_coords", value).apply()

    var highlightLegalMoves: Boolean
        get() = prefs.getBoolean("highlight_legal", true)
        set(value) = prefs.edit().putBoolean("highlight_legal", value).apply()

    var showMoveHistory: Boolean
        get() = prefs.getBoolean("show_history", true)
        set(value) = prefs.edit().putBoolean("show_history", value).apply()

    var pieceAnimation: Boolean
        get() = prefs.getBoolean("piece_anim", true)
        set(value) = prefs.edit().putBoolean("piece_anim", value).apply()

    var defaultFlipped: Boolean
        get() = prefs.getBoolean("default_flipped", false)
        set(value) = prefs.edit().putBoolean("default_flipped", value).apply()

    var lastDifficulty: Difficulty
        get() = try {
            Difficulty.valueOf(prefs.getString("ai_difficulty", Difficulty.MEDIUM.name) ?: Difficulty.MEDIUM.name)
        } catch (_: Exception) {
            Difficulty.MEDIUM
        }
        set(value) = prefs.edit().putString("ai_difficulty", value.name).apply()

    var lastHumanColor: Int
        get() = prefs.getInt("human_color", ChessConst.WHITE).let {
            if (it == ChessConst.BLACK) ChessConst.BLACK else ChessConst.WHITE
        }
        set(value) = prefs.edit().putInt("human_color", value).apply()
}
