package com.example

import android.app.Activity
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.example.chess.ChessAi
import com.example.chess.ChessBoard
import com.example.chess.ChessConst
import com.example.chess.Difficulty
import com.example.chess.GameMode
import com.example.chess.GameOutcome
import com.example.chess.MovePack
import com.example.ui.AppTheme
import com.example.ui.CapturedPiecesView
import com.example.ui.ChessBoardView
import com.example.ui.ChessDialogs
import com.example.ui.GlassTheme
import com.example.ui.HomeBackdropView
import com.example.ui.PieceIconView
import com.example.ui.UiIconView
import com.example.util.ChessPrefs
import com.example.util.ChessSound
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * CG Chess — ultra-lightweight 100% offline Android chess application.
 * Built with pure native Android Views & Canvas for instant launch and sub-1 MB APK.
 */
class MainActivity : Activity() {

    private lateinit var prefs: ChessPrefs
    private val board = ChessBoard()
    private val ai = ChessAi()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val aiExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var onHomeScreen = true
    private var gameMode = GameMode.TWO_PLAYER
    private var difficulty = Difficulty.MEDIUM
    private var humanColor = ChessConst.WHITE
    private var boardFlipped = false
    private var aiThinking = false
    private var aiSearchToken = 0
    private var gameOverShownForPly = -1
    private var pendingPromoFrom = -1
    private var pendingPromoTo = -1

    private var backCallback: OnBackInvokedCallback? = null

    // Root & screen containers
    private lateinit var rootContainer: FrameLayout
    private var homeView: View? = null
    private var gameView: View? = null

    // Live game UI references
    private var boardView: ChessBoardView? = null
    private var statusText: TextView? = null
    private var thinkingIndicator: View? = null
    private var topPlayerLabel: TextView? = null
    private var botPlayerLabel: TextView? = null
    private var topSideDot: View? = null
    private var botSideDot: View? = null
    private var topCaptured: CapturedPiecesView? = null
    private var botCaptured: CapturedPiecesView? = null
    private var topCard: View? = null
    private var botCard: View? = null
    private var moveHistoryContainer: LinearLayout? = null
    private var moveHistoryScroll: HorizontalScrollView? = null
    private var moveHistoryWrapper: View? = null
    private var undoBtn: View? = null
    private var modeTitleText: TextView? = null

    private var insetLeft = 0
    private var insetTop = 0
    private var insetRight = 0
    private var insetBottom = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = ChessPrefs(this)
        GlassTheme.applyTheme(prefs.appTheme)
        difficulty = prefs.lastDifficulty
        humanColor = prefs.lastHumanColor

        setupEdgeToEdge()
        registerBackHandler()

        rootContainer = FrameLayout(this).apply {
            background = GlassTheme.appBackground()
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        rootContainer.setOnApplyWindowInsetsListener { _, insets ->
            applySystemInsets(insets)
            insets
        }
        setContentView(rootContainer)
        applySystemBarAppearance()

        if (savedInstanceState != null) {
            restoreState(savedInstanceState)
        }

        if (onHomeScreen) {
            showHomeScreen(animate = false)
        } else {
            showGameScreen(animate = false)
            maybeTriggerAiMove()
        }
    }

    @Suppress("DEPRECATION")
    private fun setupEdgeToEdge() {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
        } else {
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                )
        }
    }

    @Suppress("DEPRECATION")
    private fun applySystemBarAppearance() {
        val lightBars = GlassTheme.current.theme.isLightBars
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(
                if (lightBars) mask else 0,
                mask
            )
        } else {
            var flags = window.decorView.systemUiVisibility
            flags = if (lightBars) {
                flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            } else {
                flags and (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR).inv()
            }
            window.decorView.systemUiVisibility = flags
        }
    }

    private fun changeTheme(theme: AppTheme) {
        prefs.appTheme = theme
        GlassTheme.applyTheme(theme)
        rootContainer.background = GlassTheme.appBackground()
        applySystemBarAppearance()
        if (onHomeScreen) {
            showHomeScreen(animate = false)
        } else {
            showGameScreen(animate = false)
        }
    }

    @Suppress("DEPRECATION")
    private fun applySystemInsets(insets: WindowInsets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sys = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            insetLeft = sys.left
            insetTop = sys.top
            insetRight = sys.right
            insetBottom = sys.bottom
        } else {
            insetLeft = insets.systemWindowInsetLeft
            insetTop = insets.systemWindowInsetTop
            insetRight = insets.systemWindowInsetRight
            insetBottom = insets.systemWindowInsetBottom
        }
        homeView?.setPadding(insetLeft, insetTop, insetRight, insetBottom)
        gameView?.setPadding(insetLeft, insetTop, insetRight, insetBottom)
    }

    private fun registerBackHandler() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val cb = OnBackInvokedCallback { handleBackAction() }
            backCallback = cb
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                cb
            )
        }
    }

    @Deprecated("Fallback for API 28-32")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (!handleBackAction()) {
            super.onBackPressed()
        }
    }

    private fun handleBackAction(): Boolean {
        if (!onHomeScreen) {
            cancelAiSearch()
            showHomeScreen(animate = true)
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            finish()
            return true
        }
        return false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("on_home", onHomeScreen)
        outState.putString("game_mode", gameMode.name)
        outState.putString("difficulty", difficulty.name)
        outState.putInt("human_color", humanColor)
        outState.putBoolean("flipped", boardFlipped)
        outState.putInt("gameover_ply", gameOverShownForPly)
        val uciList = ArrayList<String>(board.moveHistory.size)
        for (rec in board.moveHistory) uciList.add(MovePack.toUci(rec.move))
        outState.putStringArrayList("moves_uci", uciList)
    }

    private fun restoreState(bundle: Bundle) {
        onHomeScreen = bundle.getBoolean("on_home", true)
        gameMode = try {
            GameMode.valueOf(bundle.getString("game_mode", GameMode.TWO_PLAYER.name))
        } catch (_: Exception) {
            GameMode.TWO_PLAYER
        }
        difficulty = try {
            Difficulty.valueOf(bundle.getString("difficulty", Difficulty.MEDIUM.name))
        } catch (_: Exception) {
            Difficulty.MEDIUM
        }
        humanColor = bundle.getInt("human_color", ChessConst.WHITE)
        boardFlipped = bundle.getBoolean("flipped", false)
        gameOverShownForPly = bundle.getInt("gameover_ply", -1)

        board.reset()
        val uciList = bundle.getStringArrayList("moves_uci")
        if (uciList != null) {
            for (uci in uciList) {
                if (uci.length < 4) continue
                val from = ChessConst.parseSquare(uci.substring(0, 2))
                val to = ChessConst.parseSquare(uci.substring(2, 4))
                val promo = if (uci.length >= 5) {
                    when (uci[4].lowercaseChar()) {
                        'q' -> ChessConst.QUEEN
                        'r' -> ChessConst.ROOK
                        'b' -> ChessConst.BISHOP
                        'n' -> ChessConst.KNIGHT
                        else -> 0
                    }
                } else 0
                if (from >= 0 && to >= 0) board.makeMoveCoords(from, to, promo)
            }
        }
    }

    override fun onDestroy() {
        cancelAiSearch()
        mainHandler.removeCallbacksAndMessages(null)
        aiExecutor.shutdownNow()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backCallback?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
        }
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    // ============================================================
    // HOME SCREEN
    // ============================================================

    private fun showHomeScreen(animate: Boolean) {
        onHomeScreen = true
        val view = buildHomeScreen()
        homeView = view
        view.setPadding(insetLeft, insetTop, insetRight, insetBottom)

        rootContainer.removeAllViews()
        rootContainer.addView(view)
        if (animate) {
            view.alpha = 0f
            view.animate().alpha(1f).setDuration(190L).start()
        }
    }

    private fun buildHomeScreen(): View {
        val outer = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Subtle atmospheric watermark backdrop
        outer.addView(HomeBackdropView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(26), dp(32), dp(26), dp(24))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        // Responsive max-width column for tablets & landscape
        val cardCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val maxW = minOf(resources.displayMetrics.widthPixels - dp(52), dp(420))
            layoutParams = LinearLayout.LayoutParams(maxW, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val p = GlassTheme.current
        // Emblem crest
        val emblem = FrameLayout(this).apply {
            background = GlassTheme.glassCard(
                radiusPx = dp(22).toFloat(),
                fillColor = p.glassFillStrong,
                strokeColor = p.glassBorderStrong,
                strokeWidthPx = dp(1).coerceAtLeast(1)
            )
            layoutParams = LinearLayout.LayoutParams(dp(84), dp(84))
            addView(PieceIconView(this@MainActivity, ChessConst.WK).apply {
                layoutParams = FrameLayout.LayoutParams(dp(60), dp(60), Gravity.CENTER)
            })
        }
        cardCol.addView(emblem)
        cardCol.addView(spacer(20))

        // Brand title
        cardCol.addView(TextView(this).apply {
            text = "CG CHESS"
            setTextColor(p.textPrimary)
            textSize = 34f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.14f
            gravity = Gravity.CENTER
        })
        cardCol.addView(spacer(6))
        cardCol.addView(TextView(this).apply {
            text = "Classic Chess. Anywhere."
            setTextColor(p.textSecondary)
            textSize = 14f
            letterSpacing = 0.05f
            gravity = Gravity.CENTER
        })
        cardCol.addView(spacer(32))

        // Primary Mode A: Two Players
        cardCol.addView(
            buildModeCard(
                title = "Two Players",
                subtitle = "Local pass & play on one device",
                iconType = UiIconView.IconType.TWO_PLAYER,
                highlightPrimary = false
            ) {
                startNewGame(GameMode.TWO_PLAYER, difficulty, ChessConst.WHITE)
            }
        )
        cardCol.addView(spacer(14))

        // Primary Mode B: Play vs Computer
        cardCol.addView(
            buildModeCard(
                title = "Play vs Computer",
                subtitle = "Offline engine • Easy, Medium, Hard",
                iconType = UiIconView.IconType.COMPUTER,
                highlightPrimary = true
            ) {
                ChessDialogs.showComputerSetupDialog(
                    this,
                    initialDifficulty = difficulty,
                    initialColor = humanColor
                ) { chosenDiff, chosenColor ->
                    prefs.lastDifficulty = chosenDiff
                    prefs.lastHumanColor = chosenColor
                    startNewGame(GameMode.VS_COMPUTER, chosenDiff, chosenColor)
                }
            }
        )
        cardCol.addView(spacer(22))

        // Quick Theme Switcher: Light | Dark | Eye Care
        cardCol.addView(buildThemeSwitcher())
        cardCol.addView(spacer(14))

        // Secondary controls: Settings & About
        val secRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(48)
            )
        }
        secRow.addView(buildSecondaryButton("Settings", UiIconView.IconType.SETTINGS) {
            ChessDialogs.showSettingsDialog(
                this,
                prefs,
                onThemeChanged = { changeTheme(it) },
                onChanged = {}
            )
        })
        val spacerView = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(12), 1)
        }
        secRow.addView(spacerView)
        secRow.addView(buildSecondaryButton("About", UiIconView.IconType.INFO) {
            ChessDialogs.showAboutDialog(this)
        })
        cardCol.addView(secRow)

        cardCol.addView(spacer(22))
        cardCol.addView(TextView(this).apply {
            text = "100% OFFLINE  •  NO ADS  •  NO TRACKING"
            setTextColor(p.textMuted)
            textSize = 10.5f
            letterSpacing = 0.14f
            gravity = Gravity.CENTER
        })

        content.addView(cardCol)
        scroll.addView(content)
        outer.addView(scroll)
        return outer
    }

    private fun buildThemeSwitcher(): View {
        val p = GlassTheme.current
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GlassTheme.glassCard(dp(14).toFloat(), fillColor = p.glassFill, strokeColor = p.glassBorder)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52))
        }
        AppTheme.entries.forEachIndexed { idx, theme ->
            val active = theme == prefs.appTheme
            val btn = TextView(this).apply {
                text = theme.label
                gravity = Gravity.CENTER
                textSize = 12.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, if (active) Typeface.BOLD else Typeface.NORMAL)
                contentDescription = "Switch to ${theme.label} theme"
                setTextColor(if (active) p.accentOnPrimary else p.textSecondary)
                background = if (active) {
                    GlassTheme.primaryButton(dp(10).toFloat())
                } else {
                    GlassTheme.glassButton(dp(10).toFloat(), fillColor = 0x00000000, strokeColor = 0x00000000, strokeWidthPx = 0)
                }
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (idx > 0) marginStart = dp(4)
                }
                setOnClickListener {
                    if (prefs.appTheme != theme) changeTheme(theme)
                }
            }
            row.addView(btn)
        }
        return row
    }

    private fun buildModeCard(
        title: String,
        subtitle: String,
        iconType: UiIconView.IconType,
        highlightPrimary: Boolean,
        onClick: () -> Unit
    ): View {
        val p = GlassTheme.current
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            contentDescription = "$title: $subtitle"
            setPadding(dp(20), dp(18), dp(20), dp(18))
            minimumHeight = dp(78)
            background = if (highlightPrimary) {
                GlassTheme.glassButton(
                    radiusPx = dp(16).toFloat(),
                    fillColor = p.glassFillStrong,
                    strokeColor = p.glassBorderStrong,
                    strokeWidthPx = dp(1).coerceAtLeast(1)
                )
            } else {
                GlassTheme.glassButton(
                    radiusPx = dp(16).toFloat(),
                    fillColor = p.glassFill,
                    strokeColor = p.glassBorder,
                    strokeWidthPx = dp(1).coerceAtLeast(1)
                )
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { onClick() }
        }

        val iconCircle = FrameLayout(this).apply {
            background = GlassTheme.badgeCircle(
                fillColor = if (highlightPrimary) p.accentPrimary else p.glassFillStrong,
                strokeColor = if (highlightPrimary) p.accentPrimary else p.glassBorder,
                strokeWidthPx = 1
            )
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46))
            addView(UiIconView(
                this@MainActivity,
                iconType,
                if (highlightPrimary) p.accentOnPrimary else p.textPrimary
            ).apply {
                layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
            })
        }

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(16)
            }
        }
        textCol.addView(TextView(this).apply {
            text = title
            setTextColor(p.textPrimary)
            textSize = 17f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.01f
        })
        textCol.addView(TextView(this).apply {
            text = subtitle
            setTextColor(p.textSecondary)
            textSize = 12.5f
        })

        val chevron = TextView(this).apply {
            text = "›"
            setTextColor(if (highlightPrimary) p.textPrimary else p.textMuted)
            textSize = 24f
            setPadding(dp(8), 0, 0, dp(2))
        }

        card.addView(iconCircle)
        card.addView(textCol)
        card.addView(chevron)
        return card
    }

    private fun buildSecondaryButton(
        label: String,
        iconType: UiIconView.IconType,
        onClick: () -> Unit
    ): LinearLayout {
        val p = GlassTheme.current
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            contentDescription = label
            background = GlassTheme.glassButton(dp(14).toFloat(), fillColor = p.glassFill, strokeColor = p.glassBorder)
            setPadding(dp(16), 0, dp(16), 0)
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
            addView(UiIconView(this@MainActivity, iconType, p.textSecondary).apply {
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
            })
            addView(TextView(this@MainActivity).apply {
                text = label
                setTextColor(p.textPrimary)
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(8) }
            })
            setOnClickListener { onClick() }
        }
    }

    // ============================================================
    // GAME SCREEN & LIFECYCLE
    // ============================================================

    private fun startNewGame(mode: GameMode, diff: Difficulty, humanSide: Int) {
        cancelAiSearch()
        gameMode = mode
        difficulty = diff
        humanColor = humanSide
        boardFlipped = if (mode == GameMode.VS_COMPUTER) {
            humanSide == ChessConst.BLACK
        } else {
            prefs.defaultFlipped
        }
        gameOverShownForPly = -1
        board.reset()
        ai.clearTable()
        onHomeScreen = false
        showGameScreen(animate = true)
        maybeTriggerAiMove()
    }

    private fun restartCurrentMatch() {
        cancelAiSearch()
        gameOverShownForPly = -1
        board.reset()
        ai.clearTable()
        boardView?.clearSelection()
        refreshGameUi()
        maybeTriggerAiMove()
    }

    private fun showGameScreen(animate: Boolean) {
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val view = if (isLandscape) buildLandscapeGameScreen() else buildPortraitGameScreen()
        gameView = view
        view.setPadding(insetLeft, insetTop, insetRight, insetBottom)

        rootContainer.removeAllViews()
        rootContainer.addView(view)
        refreshGameUi()

        if (animate) {
            view.alpha = 0f
            view.animate().alpha(1f).setDuration(190L).start()
        }
    }

    private fun buildPortraitGameScreen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Top glass navigation bar
        root.addView(buildTopBar().apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(56)
            ).apply {
                leftMargin = dp(12)
                rightMargin = dp(12)
                topMargin = dp(6)
            }
        })

        // Top player strip (opponent)
        val topStrip = buildPlayerStrip(isTop = true)
        root.addView(topStrip.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply {
                leftMargin = dp(14)
                rightMargin = dp(14)
                topMargin = dp(8)
            }
        })

        // Responsive centered chessboard container
        val boardHolder = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        val bv = createBoardView()
        boardHolder.addView(bv, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ))
        root.addView(boardHolder)

        // Bottom player strip (player / White default)
        val botStrip = buildPlayerStrip(isTop = false)
        root.addView(botStrip.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply {
                leftMargin = dp(14)
                rightMargin = dp(14)
                bottomMargin = dp(6)
            }
        })

        // Compact status bar
        root.addView(buildStatusStrip().apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = dp(14)
                rightMargin = dp(14)
                bottomMargin = dp(6)
            }
        })

        // Move history strip (toggleable in Settings)
        val histStrip = buildMoveHistoryStrip(horizontal = true)
        moveHistoryWrapper = histStrip
        root.addView(histStrip.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(40)
            ).apply {
                leftMargin = dp(14)
                rightMargin = dp(14)
                bottomMargin = dp(8)
            }
        })

        // Bottom glass controls
        root.addView(buildControlsBar().apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(58)
            ).apply {
                leftMargin = dp(12)
                rightMargin = dp(12)
                bottomMargin = dp(10)
            }
        })

        return root
    }

    private fun buildLandscapeGameScreen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Left: full-height centered chessboard
        val boardHolder = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.MATCH_PARENT,
                1.18f
            )
            setPadding(dp(10), dp(8), dp(6), dp(8))
        }
        val bv = createBoardView()
        boardHolder.addView(bv, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ))
        root.addView(boardHolder)

        // Right: glass side panel with players, status, history & controls
        val side = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.MATCH_PARENT,
                1f
            )
            setPadding(dp(6), dp(8), dp(12), dp(8))
        }

        side.addView(buildTopBar().apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48))
        })
        side.addView(spacer(6))
        side.addView(buildPlayerStrip(isTop = true).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42))
        })
        side.addView(spacer(6))
        side.addView(buildStatusStrip().apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        })
        side.addView(spacer(6))

        val histStrip = buildMoveHistoryStrip(horizontal = true)
        moveHistoryWrapper = histStrip
        side.addView(histStrip.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(40)
            )
        })

        side.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        })

        side.addView(buildPlayerStrip(isTop = false).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42))
        })
        side.addView(spacer(6))
        side.addView(buildControlsBar().apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52))
        })

        root.addView(side)
        return root
    }

    private fun createBoardView(): ChessBoardView {
        val bv = ChessBoardView(this).apply {
            board = this@MainActivity.board
            flipped = boardFlipped
            showCoordinates = prefs.showCoordinates
            highlightLegalMoves = prefs.highlightLegalMoves
            animateMoves = prefs.pieceAnimation
            listener = object : ChessBoardView.Listener {
                override fun onMoveRequested(from: Int, to: Int) {
                    handleHumanMoveRequest(from, to)
                }

                override fun onSquareSelected(square: Int) {
                    // Selection handled inside ChessBoardView
                }
            }
        }
        boardView = bv
        return bv
    }

    private fun buildTopBar(): View {
        val p = GlassTheme.current
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GlassTheme.glassCard(dp(14).toFloat(), fillColor = p.glassFill, strokeColor = p.glassBorder)
            setPadding(dp(4), 0, dp(4), 0)
        }

        val backBtn = iconButton(UiIconView.IconType.BACK, "Back to menu") {
            cancelAiSearch()
            showHomeScreen(animate = true)
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(4)
            }
        }
        val title = TextView(this).apply {
            setTextColor(p.textPrimary)
            textSize = 15.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.02f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        modeTitleText = title
        titleCol.addView(title)

        val flipBtn = iconButton(UiIconView.IconType.FLIP, "Flip board orientation") {
            boardFlipped = !boardFlipped
            refreshGameUi()
        }

        val settingsBtn = iconButton(UiIconView.IconType.SETTINGS, "Open settings") {
            ChessDialogs.showSettingsDialog(
                this,
                prefs,
                onThemeChanged = { changeTheme(it) },
                onChanged = {
                    boardView?.showCoordinates = prefs.showCoordinates
                    boardView?.highlightLegalMoves = prefs.highlightLegalMoves
                    boardView?.animateMoves = prefs.pieceAnimation
                    boardView?.invalidate()
                    moveHistoryWrapper?.visibility = if (prefs.showMoveHistory) View.VISIBLE else View.GONE
                }
            )
        }

        bar.addView(backBtn)
        bar.addView(titleCol)
        bar.addView(flipBtn)
        bar.addView(settingsBtn)
        return bar
    }

    private fun buildPlayerStrip(isTop: Boolean): View {
        val p = GlassTheme.current
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(4))
            background = GlassTheme.glassCard(dp(12).toFloat(), fillColor = p.glassFill, strokeColor = p.glassBorder)
        }

        val dot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(12), dp(12))
        }
        val nameTv = TextView(this).apply {
            setTextColor(p.textPrimary)
            textSize = 13.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(8) }
        }
        val capView = CapturedPiecesView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(24), 1f).apply {
                marginStart = dp(10)
            }
        }

        card.addView(dot)
        card.addView(nameTv)
        card.addView(capView)

        if (isTop) {
            topCard = card
            topSideDot = dot
            topPlayerLabel = nameTv
            topCaptured = capView
        } else {
            botCard = card
            botSideDot = dot
            botPlayerLabel = nameTv
            botCaptured = capView
        }
        return card
    }

    private fun buildStatusStrip(): View {
        val p = GlassTheme.current
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GlassTheme.glassCard(dp(10).toFloat(), fillColor = p.glassFill, strokeColor = p.glassBorder)
            setPadding(dp(12), dp(7), dp(12), dp(7))
        }

        val tv = TextView(this).apply {
            setTextColor(p.textPrimary)
            textSize = 13.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        statusText = tv

        val prog = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            addView(ProgressBar(this@MainActivity).apply {
                isIndeterminate = true
                indeterminateTintList = ColorStateList.valueOf(p.textPrimary)
                layoutParams = LinearLayout.LayoutParams(dp(16), dp(16))
            })
            addView(TextView(this@MainActivity).apply {
                text = "Thinking…"
                setTextColor(p.textPrimary)
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(6) }
            })
        }
        thinkingIndicator = prog

        row.addView(tv)
        row.addView(prog)
        return row
    }

    private fun buildMoveHistoryStrip(horizontal: Boolean): View {
        val p = GlassTheme.current
        val wrapper = FrameLayout(this).apply {
            background = GlassTheme.glassCard(dp(10).toFloat(), fillColor = p.glassFill, strokeColor = p.glassBorder)
            setPadding(dp(10), 0, dp(10), 0)
            visibility = if (prefs.showMoveHistory) View.VISIBLE else View.GONE
        }

        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        scroll.addView(row)
        wrapper.addView(scroll)

        moveHistoryScroll = scroll
        moveHistoryContainer = row
        return wrapper
    }

    private fun buildControlsBar(): View {
        val p = GlassTheme.current
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = GlassTheme.glassCard(dp(16).toFloat(), fillColor = p.glassFill, strokeColor = p.glassBorder)
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }

        val undo = labeledControl(UiIconView.IconType.UNDO, "Undo", "Undo last move") {
            handleUndo()
        }
        undoBtn = undo

        val restart = labeledControl(UiIconView.IconType.RESTART, "Restart", "Restart match") {
            restartCurrentMatch()
        }

        val newGame = labeledControl(UiIconView.IconType.NEW_GAME, "New", "Start a new game") {
            cancelAiSearch()
            showHomeScreen(animate = true)
        }

        val flip = labeledControl(UiIconView.IconType.FLIP, "Flip", "Flip board") {
            boardFlipped = !boardFlipped
            refreshGameUi()
        }

        bar.addView(undo)
        bar.addView(restart)
        bar.addView(flip)
        bar.addView(newGame)
        return bar
    }

    private fun iconButton(icon: UiIconView.IconType, desc: String, onClick: () -> Unit): View {
        val p = GlassTheme.current
        return FrameLayout(this).apply {
            isClickable = true
            isFocusable = true
            contentDescription = desc
            background = GlassTheme.glassButton(dp(12).toFloat(), fillColor = 0x00000000, strokeColor = 0x00000000)
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            addView(UiIconView(this@MainActivity, icon, p.textPrimary).apply {
                layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
            })
            setOnClickListener { onClick() }
        }
    }

    private fun labeledControl(
        icon: UiIconView.IconType,
        label: String,
        desc: String,
        onClick: () -> Unit
    ): View {
        val p = GlassTheme.current
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            contentDescription = desc
            background = GlassTheme.glassButton(dp(12).toFloat(), fillColor = 0x00000000, strokeColor = 0x00000000)
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
            addView(UiIconView(this@MainActivity, icon, p.textPrimary).apply {
                layoutParams = LinearLayout.LayoutParams(dp(19), dp(19))
            })
            addView(TextView(this@MainActivity).apply {
                text = label
                setTextColor(p.textSecondary)
                textSize = 10.5f
                gravity = Gravity.CENTER
            })
            setOnClickListener { onClick() }
        }
    }

    private fun spacer(heightDp: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp))
    }

    // ============================================================
    // GAME LOGIC & AI EXECUTION
    // ============================================================

    private fun handleHumanMoveRequest(from: Int, to: Int) {
        if (aiThinking) return
        val outcome = board.getGameOutcome()
        if (outcome.isGameOver) return
        if (gameMode == GameMode.VS_COMPUTER && board.sideToMove != humanColor) return

        if (board.isPromotionMove(from, to)) {
            pendingPromoFrom = from
            pendingPromoTo = to
            ChessDialogs.showPromotionDialog(
                context = this,
                color = board.sideToMove,
                onSelected = { promoType ->
                    val pf = pendingPromoFrom
                    val pt = pendingPromoTo
                    pendingPromoFrom = -1
                    pendingPromoTo = -1
                    executeMoveCoords(pf, pt, promoType)
                },
                onCancel = {
                    pendingPromoFrom = -1
                    pendingPromoTo = -1
                    boardView?.clearSelection()
                }
            )
            return
        }

        executeMoveCoords(from, to, 0)
    }

    private fun executeMoveCoords(from: Int, to: Int, promotion: Int) {
        val movingPiece = board.squares[from]
        val applied = board.makeMoveCoords(from, to, promotion)
        if (!applied) return

        val record = board.moveHistory.last()
        val finalPiece = board.squares[to]
        boardView?.triggerMoveAnimation(
            if (promotion != 0) finalPiece else movingPiece,
            from,
            to
        )
        playSoundForMove(record.move)
        refreshGameUi()

        if (!board.getGameOutcome().isGameOver) {
            maybeTriggerAiMove()
        }
    }

    private fun playSoundForMove(move: Int) {
        if (!prefs.soundEnabled) return
        val outcome = board.getGameOutcome()
        when {
            outcome.isGameOver -> ChessSound.playGameOver()
            outcome == GameOutcome.CHECK -> ChessSound.playCheck()
            MovePack.isCastle(move) -> ChessSound.playCastle()
            MovePack.isCapture(move) -> ChessSound.playCapture()
            else -> ChessSound.playMove()
        }
    }

    private fun handleUndo() {
        val wasThinking = aiThinking
        cancelAiSearch()

        if (!board.canUndo()) return

        if (gameMode == GameMode.VS_COMPUTER && !wasThinking) {
            // Undo computer's reply + player's move so it returns to the human's turn
            if (board.sideToMove == humanColor && board.moveHistory.size >= 2) {
                board.undoMove()
                board.undoMove()
            } else {
                board.undoMove()
            }
        } else {
            board.undoMove()
        }

        gameOverShownForPly = -1
        boardView?.clearSelection()
        refreshGameUi()

        // If human is Black and undid all the way to initial position, let AI play White again
        maybeTriggerAiMove()
    }

    private fun cancelAiSearch() {
        aiSearchToken++
        ai.cancelled = true
        aiThinking = false
        thinkingIndicator?.visibility = View.GONE
    }

    private fun maybeTriggerAiMove() {
        if (onHomeScreen) return
        if (gameMode != GameMode.VS_COMPUTER) return
        if (board.getGameOutcome().isGameOver) return
        if (board.sideToMove == humanColor) return
        if (aiThinking) return

        aiThinking = true
        val token = ++aiSearchToken
        val snapshot = board.copyForSearch()
        val chosenDiff = difficulty

        refreshGameUi()

        aiExecutor.execute {
            val startMs = System.currentTimeMillis()
            val bestMove = ai.findBestMove(snapshot, chosenDiff)
            val elapsed = System.currentTimeMillis() - startMs
            // Brief natural pacing so instant depth-1 moves don't snap jarringly
            val minDelay = 200L
            if (elapsed < minDelay && token == aiSearchToken) {
                try {
                    Thread.sleep(minDelay - elapsed)
                } catch (_: InterruptedException) {
                    return@execute
                }
            }

            mainHandler.post {
                if (token != aiSearchToken || isDestroyed || onHomeScreen) return@post
                aiThinking = false
                if (bestMove != MovePack.NULL_MOVE && !board.getGameOutcome().isGameOver) {
                    val from = MovePack.from(bestMove)
                    val to = MovePack.to(bestMove)
                    val promo = MovePack.promotion(bestMove)
                    val movingPiece = board.squares[from]
                    if (board.makeMove(bestMove)) {
                        val finalPiece = board.squares[to]
                        boardView?.triggerMoveAnimation(
                            if (promo != 0) finalPiece else movingPiece,
                            from,
                            to
                        )
                        playSoundForMove(bestMove)
                    }
                }
                refreshGameUi()
            }
        }
    }

    // ============================================================
    // UI REFRESH
    // ============================================================

    private fun refreshGameUi() {
        val outcome = board.getGameOutcome()
        val stm = board.sideToMove

        modeTitleText?.text = if (gameMode == GameMode.TWO_PLAYER) {
            "Two Players"
        } else {
            "vs Computer • ${difficulty.label}"
        }

        // Update board control gating
        boardView?.apply {
            flipped = boardFlipped
            interactiveColor = when {
                outcome.isGameOver || aiThinking -> -1
                gameMode == GameMode.TWO_PLAYER -> 2
                else -> humanColor
            }
            invalidate()
        }

        // Top vs Bottom colors according to board orientation
        val topColor = if (boardFlipped) ChessConst.WHITE else ChessConst.BLACK
        val botColor = if (boardFlipped) ChessConst.BLACK else ChessConst.WHITE
        val advWhite = board.materialAdvantage()

        updatePlayerStrip(
            card = topCard,
            dot = topSideDot,
            label = topPlayerLabel,
            capView = topCaptured,
            color = topColor,
            isActive = !outcome.isGameOver && stm == topColor,
            lead = if (topColor == ChessConst.WHITE) advWhite else -advWhite
        )
        updatePlayerStrip(
            card = botCard,
            dot = botSideDot,
            label = botPlayerLabel,
            capView = botCaptured,
            color = botColor,
            isActive = !outcome.isGameOver && stm == botColor,
            lead = if (botColor == ChessConst.WHITE) advWhite else -advWhite
        )

        // Status text & thinking spinner
        val p = GlassTheme.current
        statusText?.apply {
            text = outcome.describe(stm)
            setTextColor(if (outcome == GameOutcome.CHECK || outcome.isGameOver) p.accentPrimary else p.textPrimary)
        }
        thinkingIndicator?.visibility = if (aiThinking) View.VISIBLE else View.GONE

        // Undo availability
        undoBtn?.alpha = if (board.canUndo()) 1f else 0.38f
        undoBtn?.isEnabled = board.canUndo()

        // Move history strip
        rebuildMoveHistoryStrip()

        // Show Game Over dialog once per ended position
        if (outcome.isGameOver && gameOverShownForPly != board.moveHistory.size) {
            gameOverShownForPly = board.moveHistory.size
            val moveCount = board.moveHistory.size
            mainHandler.postDelayed({
                if (!isDestroyed && !onHomeScreen && board.getGameOutcome().isGameOver) {
                    ChessDialogs.showGameOverDialog(
                        context = this,
                        outcome = outcome,
                        moveCount = moveCount,
                        onPlayAgain = { restartCurrentMatch() },
                        onReviewBoard = { /* keep board open for inspection */ },
                        onHome = { showHomeScreen(animate = true) }
                    )
                }
            }, 420L)
        }
    }

    private fun updatePlayerStrip(
        card: View?,
        dot: View?,
        label: TextView?,
        capView: CapturedPiecesView?,
        color: Int,
        isActive: Boolean,
        lead: Int
    ) {
        val p = GlassTheme.current
        val isWhite = color == ChessConst.WHITE
        val nameBase = if (isWhite) "White" else "Black"
        val role = when {
            gameMode == GameMode.TWO_PLAYER -> nameBase
            color == humanColor -> "$nameBase (You)"
            else -> "$nameBase (AI • ${difficulty.label})"
        }
        label?.text = role
        dot?.background = GlassTheme.badgeCircle(
            fillColor = if (isWhite) p.whitePieceTop else p.blackPieceBot,
            strokeColor = if (isActive) p.accentPrimary else p.glassBorder,
            strokeWidthPx = dp(if (isActive) 2 else 1).coerceAtLeast(1)
        )
        card?.background = GlassTheme.glassCard(
            radiusPx = dp(12).toFloat(),
            fillColor = if (isActive) p.glassFillStrong else p.glassFill,
            strokeColor = if (isActive) p.glassBorderStrong else p.glassBorder,
            strokeWidthPx = dp(if (isActive) 2 else 1).coerceAtLeast(1)
        )
        capView?.update(board.getCapturedBy(color), color, lead.coerceAtLeast(0))
    }

    private fun rebuildMoveHistoryStrip() {
        val p = GlassTheme.current
        val container = moveHistoryContainer ?: return
        val scroll = moveHistoryScroll ?: return
        container.removeAllViews()

        val history = board.moveHistory
        if (history.isEmpty()) {
            container.addView(TextView(this).apply {
                text = "Tap or drag a piece to begin • White moves first"
                setTextColor(p.textMuted)
                textSize = 12f
            })
            return
        }

        val lastIdx = history.size - 1
        var i = 0
        while (i < history.size) {
            val whiteRec = history[i]
            val numTv = TextView(this).apply {
                text = "${whiteRec.fullMoveNumber}."
                setTextColor(p.textMuted)
                textSize = 12f
                setPadding(if (i == 0) 0 else dp(10), 0, dp(3), 0)
            }
            container.addView(numTv)

            container.addView(buildSanChip(whiteRec.san, isCurrent = i == lastIdx))

            if (i + 1 < history.size) {
                val blackRec = history[i + 1]
                container.addView(buildSanChip(blackRec.san, isCurrent = (i + 1) == lastIdx))
            }
            i += 2
        }

        scroll.post { scroll.fullScroll(View.FOCUS_RIGHT) }
    }

    private fun buildSanChip(san: String, isCurrent: Boolean): TextView {
        val p = GlassTheme.current
        return TextView(this).apply {
            text = san
            textSize = 12.5f
            typeface = Typeface.create(Typeface.MONOSPACE, if (isCurrent) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(if (isCurrent) p.accentOnPrimary else p.textPrimary)
            setPadding(dp(6), dp(2), dp(6), dp(2))
            if (isCurrent) {
                background = GlassTheme.glassCard(
                    radiusPx = dp(6).toFloat(),
                    fillColor = p.accentPrimary,
                    strokeColor = p.accentPrimary,
                    strokeWidthPx = 0
                )
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(3) }
        }
    }
}
