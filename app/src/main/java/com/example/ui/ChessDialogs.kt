package com.example.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import com.example.chess.ChessConst
import com.example.chess.Difficulty
import com.example.chess.GameOutcome
import com.example.util.ChessPrefs

/**
 * Clean theme-aware modal dialogs built with lightweight native Views.
 * Supports Light, Dark, and warm Eye Protection palettes seamlessly.
 */
object ChessDialogs {

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private fun createBaseDialog(context: Context, cancelable: Boolean = true): Pair<Dialog, LinearLayout> {
        val p = GlassTheme.current
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(cancelable)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(if (p.theme.isLightBars) 0.42f else 0.62f)
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GlassTheme.glassCard(
                radiusPx = dp(context, 18).toFloat(),
                fillColor = p.dialogFill,
                strokeColor = p.glassBorderStrong,
                strokeWidthPx = dp(context, 1).coerceAtLeast(1)
            )
            setPadding(dp(context, 22), dp(context, 20), dp(context, 22), dp(context, 18))
            elevation = dp(context, 12).toFloat()
        }
        return dialog to card
    }

    private fun showDialogSized(context: Context, dialog: Dialog, content: View, maxWidthDp: Int = 380) {
        val screenW = context.resources.displayMetrics.widthPixels
        val targetW = minOf((screenW * 0.9f).toInt(), dp(context, maxWidthDp))
        dialog.setContentView(content)
        dialog.show()
        dialog.window?.setLayout(targetW, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun titleView(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(GlassTheme.current.textPrimary)
        textSize = 20f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        letterSpacing = 0.02f
        gravity = Gravity.CENTER_HORIZONTAL
    }

    private fun subtitleView(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(GlassTheme.current.textSecondary)
        textSize = 13f
        gravity = Gravity.CENTER_HORIZONTAL
    }

    private fun sectionLabel(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(GlassTheme.current.textSecondary)
        textSize = 11f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        letterSpacing = 0.12f
    }

    private fun spacer(context: Context, heightDp: Int): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, heightDp))
    }

    fun showComputerSetupDialog(
        context: Context,
        initialDifficulty: Difficulty,
        initialColor: Int,
        onStart: (difficulty: Difficulty, humanColor: Int) -> Unit
    ) {
        val p = GlassTheme.current
        val (dialog, card) = createBaseDialog(context)
        var selectedDiff = initialDifficulty
        var selectedColor = initialColor

        card.addView(titleView(context, "Play vs Computer"))
        card.addView(spacer(context, 4))
        card.addView(subtitleView(context, "100% offline alpha-beta chess engine"))
        card.addView(spacer(context, 16))

        card.addView(sectionLabel(context, "DIFFICULTY"))
        card.addView(spacer(context, 8))

        val diffRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 48)
            )
        }
        val diffButtons = ArrayList<TextView>(3)
        fun refreshDiffStyles() {
            val pal = GlassTheme.current
            Difficulty.entries.forEachIndexed { i, d ->
                val active = d == selectedDiff
                diffButtons[i].apply {
                    background = GlassTheme.glassButton(
                        radiusPx = dp(context, 12).toFloat(),
                        fillColor = if (active) pal.accentPrimary else pal.glassFill,
                        strokeColor = if (active) pal.accentPrimary else pal.glassBorder,
                        strokeWidthPx = dp(context, if (active) 2 else 1).coerceAtLeast(1)
                    )
                    setTextColor(if (active) pal.accentOnPrimary else pal.textPrimary)
                }
            }
        }
        Difficulty.entries.forEachIndexed { i, d ->
            val btn = TextView(context).apply {
                text = d.label
                gravity = Gravity.CENTER
                textSize = 14f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                contentDescription = "Difficulty ${d.label}"
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (i > 0) marginStart = dp(context, 8)
                }
                setOnClickListener {
                    selectedDiff = d
                    refreshDiffStyles()
                }
            }
            diffButtons.add(btn)
            diffRow.addView(btn)
        }
        refreshDiffStyles()
        card.addView(diffRow)
        card.addView(spacer(context, 16))

        card.addView(sectionLabel(context, "PLAY AS"))
        card.addView(spacer(context, 8))

        val colorRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 62)
            )
        }
        val whiteCard = buildSideOption(context, "White", ChessConst.WK)
        val blackCard = buildSideOption(context, "Black", ChessConst.BK)
        (blackCard.layoutParams as LinearLayout.LayoutParams).marginStart = dp(context, 10)

        fun refreshColorStyles() {
            val pal = GlassTheme.current
            val wActive = selectedColor == ChessConst.WHITE
            whiteCard.background = GlassTheme.glassButton(
                radiusPx = dp(context, 12).toFloat(),
                fillColor = if (wActive) pal.glassFillStrong else pal.glassFill,
                strokeColor = if (wActive) pal.accentPrimary else pal.glassBorder,
                strokeWidthPx = dp(context, if (wActive) 2 else 1).coerceAtLeast(1)
            )
            blackCard.background = GlassTheme.glassButton(
                radiusPx = dp(context, 12).toFloat(),
                fillColor = if (!wActive) pal.glassFillStrong else pal.glassFill,
                strokeColor = if (!wActive) pal.accentPrimary else pal.glassBorder,
                strokeWidthPx = dp(context, if (!wActive) 2 else 1).coerceAtLeast(1)
            )
        }
        whiteCard.setOnClickListener {
            selectedColor = ChessConst.WHITE
            refreshColorStyles()
        }
        blackCard.setOnClickListener {
            selectedColor = ChessConst.BLACK
            refreshColorStyles()
        }
        refreshColorStyles()
        colorRow.addView(whiteCard)
        colorRow.addView(blackCard)
        card.addView(colorRow)
        card.addView(spacer(context, 20))

        val btnRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val cancelBtn = TextView(context).apply {
            text = "Cancel"
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(p.textSecondary)
            background = GlassTheme.glassButton(dp(context, 12).toFloat(), fillColor = p.glassFill)
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 48), 1f)
            setOnClickListener { dialog.dismiss() }
        }
        val startBtn = TextView(context).apply {
            text = "Start Match"
            gravity = Gravity.CENTER
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setTextColor(p.accentOnPrimary)
            background = GlassTheme.primaryButton(dp(context, 12).toFloat())
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 48), 1.4f).apply {
                marginStart = dp(context, 10)
            }
            setOnClickListener {
                dialog.dismiss()
                onStart(selectedDiff, selectedColor)
            }
        }
        btnRow.addView(cancelBtn)
        btnRow.addView(startBtn)
        card.addView(btnRow)

        showDialogSized(context, dialog, card)
    }

    private fun buildSideOption(context: Context, label: String, kingPiece: Int): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            contentDescription = "Play as $label"
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            addView(PieceIconView(context, kingPiece).apply {
                layoutParams = LinearLayout.LayoutParams(dp(context, 38), dp(context, 38))
            })
            addView(TextView(context).apply {
                text = label
                setTextColor(GlassTheme.current.textPrimary)
                textSize = 15f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(context, 8) }
            })
        }
    }

    fun showPromotionDialog(
        context: Context,
        color: Int,
        onSelected: (pieceType: Int) -> Unit,
        onCancel: () -> Unit
    ) {
        val p = GlassTheme.current
        val (dialog, card) = createBaseDialog(context, cancelable = true)
        dialog.setOnCancelListener { onCancel() }

        card.addView(titleView(context, "Promote Pawn"))
        card.addView(spacer(context, 4))
        card.addView(subtitleView(context, "Choose a piece"))
        card.addView(spacer(context, 16))

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val choices = listOf(
            ChessConst.QUEEN to "Queen",
            ChessConst.ROOK to "Rook",
            ChessConst.BISHOP to "Bishop",
            ChessConst.KNIGHT to "Knight"
        )
        choices.forEachIndexed { idx, (type, name) ->
            val piece = ChessConst.makePiece(color, type)
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                contentDescription = "Promote to $name"
                background = GlassTheme.glassButton(dp(context, 12).toFloat(), fillColor = p.glassFillStrong)
                setPadding(dp(context, 4), dp(context, 8), dp(context, 4), dp(context, 8))
                layoutParams = LinearLayout.LayoutParams(0, dp(context, 84), 1f).apply {
                    if (idx > 0) marginStart = dp(context, 8)
                }
                addView(PieceIconView(context, piece).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(context, 48), dp(context, 48))
                })
                addView(TextView(context).apply {
                    text = name
                    setTextColor(p.textSecondary)
                    textSize = 11f
                    gravity = Gravity.CENTER
                })
                setOnClickListener {
                    dialog.dismiss()
                    onSelected(type)
                }
            }
            row.addView(cell)
        }
        card.addView(row)
        showDialogSized(context, dialog, card, maxWidthDp = 360)
    }

    fun showSettingsDialog(
        context: Context,
        prefs: ChessPrefs,
        onThemeChanged: (AppTheme) -> Unit,
        onChanged: () -> Unit
    ) {
        val p = GlassTheme.current
        val (dialog, outerCard) = createBaseDialog(context)
        outerCard.addView(titleView(context, "Settings"))
        outerCard.addView(spacer(context, 4))
        outerCard.addView(subtitleView(context, "Saved locally on this device"))
        outerCard.addView(spacer(context, 14))

        // Theme selector: Light | Dark | Eye Care
        outerCard.addView(sectionLabel(context, "THEME"))
        outerCard.addView(spacer(context, 8))
        val themeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 48)
            )
        }
        val themeBtns = ArrayList<TextView>(3)
        AppTheme.entries.forEachIndexed { idx, theme ->
            val btn = TextView(context).apply {
                text = theme.label
                gravity = Gravity.CENTER
                textSize = 13f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                contentDescription = "Theme ${theme.label}"
                val active = theme == prefs.appTheme
                background = GlassTheme.glassButton(
                    radiusPx = dp(context, 10).toFloat(),
                    fillColor = if (active) p.accentPrimary else p.glassFill,
                    strokeColor = if (active) p.accentPrimary else p.glassBorder,
                    strokeWidthPx = dp(context, if (active) 2 else 1).coerceAtLeast(1)
                )
                setTextColor(if (active) p.accentOnPrimary else p.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (idx > 0) marginStart = dp(context, 6)
                }
                setOnClickListener {
                    if (prefs.appTheme != theme) {
                        dialog.dismiss()
                        onThemeChanged(theme)
                        // Re-open settings immediately in the new theme for smooth previewing
                        showSettingsDialog(context, prefs, onThemeChanged, onChanged)
                    }
                }
            }
            themeBtns.add(btn)
            themeRow.addView(btn)
        }
        outerCard.addView(themeRow)
        outerCard.addView(spacer(context, 12))

        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        list.addView(toggleRow(context, "Sound effects", "Classic wood taps & alerts", prefs.soundEnabled) {
            prefs.soundEnabled = it; onChanged()
        })
        list.addView(toggleRow(context, "Board coordinates", "Show files (a–h) & ranks (1–8)", prefs.showCoordinates) {
            prefs.showCoordinates = it; onChanged()
        })
        list.addView(toggleRow(context, "Highlight legal moves", "Show dots & capture rings", prefs.highlightLegalMoves) {
            prefs.highlightLegalMoves = it; onChanged()
        })
        list.addView(toggleRow(context, "Show move history", "Algebraic notation strip", prefs.showMoveHistory) {
            prefs.showMoveHistory = it; onChanged()
        })
        list.addView(toggleRow(context, "Piece animation", "Smooth sliding transitions", prefs.pieceAnimation) {
            prefs.pieceAnimation = it; onChanged()
        })
        list.addView(toggleRow(context, "Flip default board", "Black perspective in 2-player", prefs.defaultFlipped) {
            prefs.defaultFlipped = it; onChanged()
        })

        val scroll = ScrollView(context).apply { addView(list) }
        outerCard.addView(scroll)
        outerCard.addView(spacer(context, 14))

        val doneBtn = TextView(context).apply {
            text = "Done"
            gravity = Gravity.CENTER
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setTextColor(p.accentOnPrimary)
            background = GlassTheme.primaryButton(dp(context, 12).toFloat())
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 48))
            setOnClickListener { dialog.dismiss() }
        }
        outerCard.addView(doneBtn)

        showDialogSized(context, dialog, outerCard, maxWidthDp = 390)
    }

    private fun toggleRow(
        context: Context,
        title: String,
        desc: String,
        initial: Boolean,
        onToggle: (Boolean) -> Unit
    ): LinearLayout {
        val p = GlassTheme.current
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(context, 52)
            setPadding(dp(context, 4), dp(context, 6), dp(context, 4), dp(context, 6))
        }
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(context).apply {
            text = title
            setTextColor(p.textPrimary)
            textSize = 14.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        })
        textCol.addView(TextView(context).apply {
            text = desc
            setTextColor(p.textMuted)
            textSize = 12f
        })
        val sw = Switch(context).apply {
            isChecked = initial
            contentDescription = title
            setOnCheckedChangeListener { _, checked -> onToggle(checked) }
        }
        row.setOnClickListener { sw.toggle() }
        row.addView(textCol)
        row.addView(sw)
        return row
    }

    fun showAboutDialog(context: Context) {
        val p = GlassTheme.current
        val (dialog, card) = createBaseDialog(context)
        val crest = PieceIconView(context, ChessConst.WK).apply {
            layoutParams = LinearLayout.LayoutParams(dp(context, 56), dp(context, 56)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }
        card.addView(crest)
        card.addView(spacer(context, 8))
        card.addView(titleView(context, "CG CHESS"))
        card.addView(spacer(context, 2))
        card.addView(subtitleView(context, "Classic Chess. Anywhere.  •  v1.0.0"))
        card.addView(spacer(context, 14))

        val body = TextView(context).apply {
            text = "Ultra-lightweight offline chess crafted for distraction-free play on Android 9 through 17.\n\n" +
                "• Themes: Light, Dark & Eye Care (warm low-blue paper)\n" +
                "• 100% offline — zero network permissions\n" +
                "• No accounts, ads, analytics, or tracking\n" +
                "• Complete FIDE rules & local alpha-beta engine"
            setTextColor(p.textSecondary)
            textSize = 13f
            setLineSpacing(dp(context, 3).toFloat(), 1f)
        }
        card.addView(body)
        card.addView(spacer(context, 18))

        val closeBtn = TextView(context).apply {
            text = "Close"
            gravity = Gravity.CENTER
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setTextColor(p.accentOnPrimary)
            background = GlassTheme.primaryButton(dp(context, 12).toFloat())
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 48))
            setOnClickListener { dialog.dismiss() }
        }
        card.addView(closeBtn)
        showDialogSized(context, dialog, card, maxWidthDp = 360)
    }

    fun showGameOverDialog(
        context: Context,
        outcome: GameOutcome,
        moveCount: Int,
        onPlayAgain: () -> Unit,
        onReviewBoard: () -> Unit,
        onHome: () -> Unit
    ) {
        val p = GlassTheme.current
        val (dialog, card) = createBaseDialog(context, cancelable = true)

        val winnerPiece = when (outcome) {
            GameOutcome.WHITE_WINS_CHECKMATE -> ChessConst.WK
            GameOutcome.BLACK_WINS_CHECKMATE -> ChessConst.BK
            else -> ChessConst.WQ
        }
        card.addView(PieceIconView(context, winnerPiece).apply {
            layoutParams = LinearLayout.LayoutParams(dp(context, 56), dp(context, 56)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        })
        card.addView(spacer(context, 8))

        val heading = when (outcome) {
            GameOutcome.WHITE_WINS_CHECKMATE -> "White Wins"
            GameOutcome.BLACK_WINS_CHECKMATE -> "Black Wins"
            else -> "Draw"
        }
        card.addView(titleView(context, heading))
        card.addView(spacer(context, 4))
        card.addView(subtitleView(context, "${outcome.describe(ChessConst.WHITE)}  •  $moveCount moves"))
        card.addView(spacer(context, 18))

        val playAgainBtn = TextView(context).apply {
            text = "Play Again"
            gravity = Gravity.CENTER
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setTextColor(p.accentOnPrimary)
            background = GlassTheme.primaryButton(dp(context, 12).toFloat())
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 48))
            setOnClickListener {
                dialog.dismiss()
                onPlayAgain()
            }
        }
        card.addView(playAgainBtn)
        card.addView(spacer(context, 10))

        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val reviewBtn = TextView(context).apply {
            text = "Review Board"
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(p.textPrimary)
            background = GlassTheme.glassButton(dp(context, 12).toFloat(), fillColor = p.glassFillStrong)
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 48), 1f)
            setOnClickListener {
                dialog.dismiss()
                onReviewBoard()
            }
        }
        val homeBtn = TextView(context).apply {
            text = "Home"
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(p.textSecondary)
            background = GlassTheme.glassButton(dp(context, 12).toFloat(), fillColor = p.glassFill)
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 48), 1f).apply {
                marginStart = dp(context, 10)
            }
            setOnClickListener {
                dialog.dismiss()
                onHome()
            }
        }
        row.addView(reviewBtn)
        row.addView(homeBtn)
        card.addView(row)

        showDialogSized(context, dialog, card, maxWidthDp = 350)
    }
}
