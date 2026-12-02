# Changelog

## [1.0.0] - 2026-12-02

### Added
- **Cross-Instance Library (`~/MeltTape/`)**: Unified storage for photos (`photo.png`), rolling `.sbclip` clips (`MTCL` v1), 2-page scrapbook layouts (`book.json`), Story collections (`stories.json`), and custom PNG assets (`assets/stickers/`, `assets/frames/`).
- **Capture Pipeline**: Rolling pre-roll + post-roll clip buffer, `PRE_HUD` / `POST_HUD` capture modes, Spyglass Camera mode, Auto-Moment detection (`clutch`, `dimension`, `advancement`, `boss`), keybinds (`J`, `F8`, `F9`), and `/melttape` client commands.
- **Windowless Diegetic Journal UI**: Centered physical 2-page open book over the live world with decoupled `UiTheme` (7 presets), `BookCoverStyle` (5 covers), and `PaperStyle` (6 paper textures), cloth Story index tabs, right-edge Quill & ink-tool tabs, curled page-turn corners, 220ms page-flip animation, and Minecraft book/paper sound effects.
- **Bottom Horizontal Timeline & Focus Fan**: Frameless search and favorites filters with a horizontal chronological dot-line and floating 3-card tilted Polaroid Focus Fan.
- **Interactive Scrapbook Widgets**: Visual widget rotation with rotation-aware hit-testing, anchor-aware 4-corner resizing, held item chips with tooltips, collapsible book & crosshair sign PiP notes, hand-drawn arrows, inline text/title/story editing, page music playback (`SoundManager`), and async MP4/GIF export via FFmpeg.
- **Localization & Verification**: Full English (`en_us`) and Russian (`ru_ru`) translations backed by JUnit 5 unit tests and automated `1280×720` Fabric Client GameTest verification.
