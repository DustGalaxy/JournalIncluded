# Changelog

## [1.1.0] - 2026-12-05

### Added
- **Flip Card Back & Addon Section API**: Click the top-right flip button (or choose *Flip Card* in the right-click menu) on any photo or clip card to smoothly flip it over to a postcard-style back showing date, world/server, profile, biome, nearby players, an editable postcard note, and custom sections from `CardBackSectionProvider` addons.
- **Nearby Players ("Who Was There")**: Automatically captures nearby non-spectator players (UUID + name within 48 blocks) when taking photos or clips, renders miniature skin heads on card backs, the Moment Preview window, and Timeline focus cards, and adds a **Friends** filter chip & player-name search to the timeline rail.
- **In-Game Addon Manager**: Added an **Addons** tab in Settings to inspect installed addons, see their contributed components, toggle them on/off at runtime (persisted in `journal_included.json`), and open the `mods/` folder in one click.

## [1.0.0] - 2026-12-05

### Added
- **Multi-Version Fabric Support (Stonecutter)**: Targets Minecraft `1.21.1`, `1.21.11`, and `26.3` sharing one unified cross-instance `~/JournalIncluded/` memory library.
- **Cross-Instance Library (`~/JournalIncluded/`)**: Unified storage for photos (`photo.png`), rolling `.sbclip` clips (`MTCL` v1), 2-page scrapbook layouts (`book.json`), Story collections (`stories.json`), Desk Notes (`desk_notes.json`), and deduplicated SHA-256 `embedded/` asset snapshots.
- **Capture Pipeline & Spyglass Camera**: Rolling pre-roll + post-roll clip buffer (`10–60 FPS`), `PRE_HUD` / `POST_HUD` capture modes, centered Spyglass Viewfinder HUD with compass/FPS readout and shutter flash/sound, keybinds (`J`, `F8`, `F9`, `K`), and `/journal` client commands.
- **Auto-Moments & Mod-Aware Advancement Filter**: Automatic triggers for Advancements (`Key Milestones`, `Goals & Challenges`, `All Advancements`, `Custom` presets + live modded advancement tree filter), Deaths, Clutch (`< 2❤`), Dimension travel, and Boss / Raid kills.
- **Physical 2-Page Scrapbook, Bookshelf & Session Memory**: Slide-out multi-tier Bookshelf Drawer with physical book ownership and 3D cover open/close animations, movable & resizable desk book with spring-damped pickup lift and inertia tilt, 3D spine-foreshortened page flip, automatic restore of last opened book/spread/shelved state, 5 covers, 6 papers, and 7 UI themes.
- **Vanilla Book & Sign Integration**: Capture buttons inside vanilla book/sign screens + world sign dwell prompt (`[K]`), Desk Notes Pile, collapsible multi-page PiP mini-books and double-sided signs, and 100% client-side Survival export back to an unsigned (or optionally signed) Book and Quill.
- **Custom Assets, 3D Moment Gear & Sharing**: Drag-and-drop `.png` / `.zip` / `.journal` import, visual Frame Picker (8 built-in + custom PNG frames), 6 Item Badge styles, 3D Moment Gear armor/skin micro-badge, 1-click full-spread & card PNG export, and async MP4/GIF export via FFmpeg (with 1-drop FFmpeg setup).
- **Localization & Verification**: Full English (`en_us`) and Russian (`ru_ru`) translations verified with JUnit 5 tests and automated `26.3` Fabric Client GameTests.
