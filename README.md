# CG Chess (`cg-chess`)

Ultra-lightweight, **100% offline** Android chess app built with pure native Android Views, resolution-independent Canvas vector pieces, and zero third-party runtime dependencies.

- **App name:** `chess`
- **Package ID:** `com.cg.chess`
- **Min / Target SDK:** Android 9 (API 28) – Android 17 (API 37)
- **Permissions:** None (no `INTERNET` permission, no ads, no accounts, no analytics, no tracking)

## Features

- **Two Players** — local pass-and-play with optional board orientation flip.
- **Play vs Computer** — choose **White** or **Black** (White always moves first) against a local alpha-beta negamax engine with iterative deepening, quiescence search, transposition table, killer moves, and tapered PeSTO-style evaluation (**Easy**, **Medium**, **Hard**).
- **Complete Chess Rules** — pawn single/double moves, captures, en passant (including horizontal-pin legality), kingside/queenside castling with full path/check validation, promotion (Q/R/B/N), check, checkmate, stalemate, insufficient material, threefold repetition (Zobrist hashing), fifty-move rule, SAN move history with disambiguation, undo, restart, and rotation state restoration.
- **Themes** — instant switch between **Light**, **Dark**, and **Eye Care** (warm low-blue paper), persisted locally via `SharedPreferences`.
- **Interactions & Audio** — tap-to-move and drag-and-drop, smooth slide animations, optional board coordinates and legal move indicators, and zero-asset synthesized wood-tap/chime sounds via `AudioTrack`.

## Download (Debug-Signed APK)

- **Download:** [cg-chess-signed.apk](./cg-chess-signed.apk) (in the repository root)
- **Size:** `99,659 bytes` (`97.3 KB`)
- **SHA-256:** `6c74277fe76cddd203b99020f097643b630cc7ac2be41475603ee587af6df50c`
- **Signature:** APK Signature Scheme v3 (`debug.keystore` — debug-signed; uninstall before installing a future release-signed build)

## Build & Run from Source

### Prerequisites
- JDK 17+ (or JDK 21)
- Android SDK with API 37 installed (`ANDROID_SDK_ROOT` configured)

### Run unit tests
```bash
./gradlew :app:testDebugUnitTest
```
Includes Perft node-count checks, castling/en passant/promotion edge cases, draw rules, undo/restart, SAN disambiguation, AI legality & mate-in-1 checks, and a Robolectric context test.

### Build debug APK
```bash
./gradlew :app:assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

### Build release APK (R8 + resource shrinking)
Set your private upload keystore via environment variables (never commit keystores to git):
```bash
KEYSTORE_PATH=/path/to/my-upload-key.jks \
STORE_PASSWORD=your_store_password \
KEY_PASSWORD=your_key_password \
./gradlew :app:assembleRelease
```
Output: `app/build/outputs/apk/release/app-release.apk`

## Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt          # Home & adaptive portrait/landscape Game UI, theme switching, AI runner
├── chess/
│   ├── ChessTypes.kt        # Compact integer piece/move encoding, Zobrist keys, enums
│   ├── ChessBoard.kt        # Complete rules engine, FEN I/O, SAN, undo stack, perft
│   └── ChessAi.kt           # Offline alpha-beta negamax AI with TT & quiescence search
├── ui/
│   ├── ChessBoardView.kt    # Custom Canvas board with tap/drag, animations & highlights
│   ├── ChessPieceRenderer.kt# Resolution-independent Staunton vector piece renderer
│   ├── GlassDrawables.kt    # Light, Dark & Eye Care palettes and hairline glass drawables
│   ├── ChessDialogs.kt      # Computer setup, promotion, settings, about & game-over dialogs
│   └── SmallViews.kt        # Vector UI icons, captured piece strip & Home backdrop
└── util/
    ├── ChessPrefs.kt        # SharedPreferences persistence
    └── ChessSound.kt        # Synthesized AudioTrack sound effects
```

## Notes for Contributors

- Keep secrets, keystores (`debug.keystore`, `debug.keystore.base64`, `*.jks`, `*.keystore`), `.env`, `local.properties`, and other build outputs out of version control — they remain excluded in `.gitignore`. Only `/cg-chess-signed.apk` is allowlisted for direct download from the repository root.
