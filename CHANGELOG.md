# Changelog

## [1.2.0] - 2026-12-09

### Added
- **Contextual Ink Stamps & Seals**: Automatically stamp photos and pages with the current in-game day, weather, moon phase, and biome, or place custom wax seals and ink stamps with rotatable ink colors.
- **Decorative Washi Tape**: 8 pixel-art Washi tape patterns with one-click corner attachment (*Both Top Corners*, *Top-Left*, *Top-Right*, *Top Center*) and pattern cycling.
- **Clip Trimming & Cover Frame Picker**: Trim the start and end of recorded clips directly inside the Moment Preview window and choose any frame as the card cover thumbnail.
- **Chat Quotes**: Captures recent in-game chat lines when taking a photo or clip so you can paste memorable quotes onto your journal pages in one click.
- **Fullscreen Lightbox Viewer**: Inspect any photo or clip fullscreen with smooth zoom, panning, frame-by-frame stepping (`,` / `.`), and spread carousel navigation.
- **Before / After Comparison Slider, Build Timelapse & Ghost Framing**: Compare any two photos with an interactive split-screen slider, stitch multiple spread photos into a timelapse clip, and pin a translucent Ghost Frame HUD overlay while lining up shots in the world.
- **Story Playback (Watch Mode)**: Launch a clean, distraction-free presentation mode from the right-edge Watch tab with automatic spread turning, clip playback, and adjustable slide speed.
- **Editor Shortcuts & Tactile Sounds**: Added `Ctrl+Z` / `Ctrl+Shift+Z` / `Ctrl+Y` undo/redo, `Ctrl+D` duplicate, `Delete`/`Backspace` remove, arrow-key nudging (`Shift` for larger steps), plus distinct sounds for stamps, tape, duplication, and removal.

### Improved & Fixed
- Redesigned page and element right-click menus into compact, icon-annotated flyout submenus with thumbnail previews.
- Removed the obsolete corner gear badge in favor of per-card Flip Card details.
- Fixed collapsed mini-book/sign notes expanding when clicking empty space beneath them or when clicking to select/drag them in Edit mode.
- Frameless sticker images now render cleanly without rectangular drop shadows or text-badge editors.

## [1.1.1] - 2026-12-06

### Added
- **In-Card Photo & Clip Zoom/Pan**: Zoom up to `8.0×` inside any photo or clip card using the mouse wheel toward the cursor, pan with LMB (in view mode) or MMB (in any mode), reset via the top-left zoom pill or *Reset Zoom* in the context menu, with zoom/pan state persisted per widget.
- **Weak-PC Capture Options**: Added a `480p` (`854×480`) resolution preset alongside `720p` and `1080p`, plus an explicit **Pre-roll ON/OFF** toggle in Settings (manual `F9` and Auto-Moment post-roll clips work even with pre-roll off).
- **Expanded Addon API**: Added `CaptureMetadataContributor`, `PageContextActionContributor`, and embedded static photo widget support for addons.

### Performance
- **Lighter Defaults**: Defaulted to **Pre-roll OFF (`0s`)** and **`720p 30 FPS`** (zero background ring-buffer RAM when pre-roll is off) and lowered encoder thread priorities.
- **Rendering & Encoding Optimization**: Baked the physical book background into a cached texture, switched JPEG encoding to zero-alloc `TYPE_3BYTE_BGR` with direct in-memory output, fused fixed-point bilinear downscaling, enabled native screenshot downscaling on MC `1.21.11` / `26.3`, cached custom badge catalog lookups, and optimized 1080p `.sbclip` playback decoding.

### Fixed
- Fixed rotated sign and mini-book notes losing text due to axis-aligned scissor clipping.
- Fixed 60 FPS clip capture pacing and parallel JPEG encoding, and removed the white shutter flash overlay.
- Fixed addon-embedded photo widgets being treated as video clips.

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
