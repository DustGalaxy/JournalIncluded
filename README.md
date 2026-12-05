<p align="center">
  <img src="docs/banner.png" alt="Journal Included" width="680" />
</p>

# Journal Included

A **100% client-side** Minecraft Fabric mod for **`1.21.1`**, **`1.21.11`**, and **`26.3`** that turns your adventures into a **cross-instance instant clip recorder and living scrapbook journal** floating directly over the game world.

No replay packet lock-in, no bulky windows — record rolling ShadowPlay-style clips (`pre + post` roll), snap clean or HUD photos (including **Spyglass Camera** mode), and arrange them into physical 2-page scrapbook spreads with playable inline clips, 3D armor snapshots, item badges, book/sign notes, custom stickers, hand-drawn arrows, and Minecraft music tracks.

---

## Key Features

- **Cross-Instance Memory Library (`~/JournalIncluded/`)**:
  - Every photo, `.sbclip` recording, scrapbook spread (`book.json`), Story collection (`stories.json`), and embedded asset snapshot lives in one unified library shared across all your modpacks, profiles, and Minecraft versions (`1.21.1`, `1.21.11`, `26.3`).
- **ShadowPlay-Style Rolling Clip Buffer + Photos + Spyglass Camera**:
  - Continuous in-memory pre-roll buffer (`preSeconds`, `10–60 FPS` configurable) combined with post-roll capture (`postSeconds`) saved into compact, seekable `.sbclip` files.
  - Switch anytime between **Clean World (`PRE_HUD`)** and **With HUD (`POST_HUD`)** capture modes.
  - **Spyglass Viewfinder HUD**: Aiming through a spyglass displays a camera viewfinder inside the lens (corner brackets, rule-of-thirds marks, live `REC`/`CAM` indicator, compass & FPS readout, and `[F8] Photo · [F9] Clip` hint) and captures clean world shots without the dark spyglass border.
  - **Auto-Moments**: Optional automatic clip triggers on **Advancements** (with `Key Milestones`, `Goals & Challenges`, `All Advancements`, and `Custom` presets plus a live mod-aware filter menu), **Deaths**, **Clutch survival** (`< 2❤`), **Dimension travel**, and **Boss / Raid victories**, complete with capture toast and optional shutter flash/sound.
- **Tactile Physical 2-Page Scrapbook & Bookshelf**:
  - **Slide-Out Multi-Tier Bookshelf Drawer**: Shelve and pick up Stories on a left-edge wooden bookshelf with search, spine thickness scaled by page count, and smooth **3D book cover open/close animations**.
  - **Movable & Resizable Desk Book**: Drag the book around your screen with spring-damped pickup lift and inertia tilt, resize from bottom corners (double-click to reset), flip pages with 3D spine foreshortening and paper sound effects, and reopen directly to your last viewed book and spread.
  - **Independent Customization**: 5 hardcover styles (`Leather`, `Linen`, `Grimoire`, `Emerald`, `Amethyst`), 6 paper textures (`Parchment`, `Dotted`, `Grid`, `Ruled`, `Kraft`, `Night Folio`), 7 live UI themes, silk bookmark ribbon, and page music playback.
- **Bottom Timeline + Detached Moment Preview**:
  - Chronological horizontal dot-timeline with `Moments` drawer toggle, `Search`, `★` favorites, instance/world/media filters, and a floating 3-card tilted Polaroid Focus Fan.
  - Click or drag moments onto any page or inspect them in the detached `MomentPreviewWindow` with inline caption/tag editing.
- **Vanilla Books, Signs & Desk Notes Pile**:
  - Capture books (`BookViewScreen` / `BookEditScreen`) and signs (`AbstractSignEditScreen` or `[K]` while looking at a sign in the world) into the diegetic **Desk Notes Pile** next to your book.
  - Paste collapsible multi-page mini-books (`< 1 / N >`) and double-sided wooden signs (`Front / Back`), and export scrapbook books back into a held **Book and Quill** (`WRITABLE_BOOK`, unsigned by default or signed on explicit choice) — 100% client-side in Survival.
- **3D Moment Gear, PNG Spread Export & `.journal` Bundles**:
  - **3D Moment Gear Micro-Badge**: Captures your equipped armor, trims, and held items at the moment of the photo/clip and lets you inspect a live 3D character preview inside the page.
  - **1-Click PNG Export**: Export an entire decorated 2-page spread or an individual framed Polaroid card to `~/JournalIncluded/exports/`.
  - **`.journal` Story Sharing**: Export and drag-and-drop import complete Stories (layout, moments, clips, and deduplicated embedded assets) as single `.journal` packages (also supports legacy `.melttape` bundles).
- **Drag-and-Drop Stickers, Frames, Badges & FFmpeg Export**:
  - Drag `.png` files or `.zip` packs directly onto the Minecraft window to import custom **Stickers**, **Frames**, or **Item Badge** backgrounds; built-in deduplicated `embedded/` pool keeps Stories intact even if source folders are cleaned up.
  - Visual **Frame Picker** (8 built-in frames including `Oak Wood`, `Gilded Gold`, `Netherite`, `Filmstrip`, `Polaroid`, `Tape`, `Corners`, `Clean` + custom PNGs) and 6 **Item Badge** styles.
  - Export `.sbclip` clips asynchronously to **MP4** or **GIF** via FFmpeg (supports 1-drop FFmpeg archive/binary setup).
- **Addon & Sticker Pack API (`"journal_included_addon"`)**:
  - Extensible `MeltTapeAddonRegistry` for custom widget types, timeline filters, media exporters, and custom sticker packs.

---

## Controls & Commands

| Action | Default Keybind | Command |
| --- | --- | --- |
| Open Scrapbook Journal | `J` | `/journal` |
| Take Scrapbook Photo | `F8` | `/journal photo` |
| Save Instant Clip (`pre + post`) | `F9` | `/journal clip` |
| Capture Looked-At Sign to Desk Pile | `K` | — |
| Toggle Spyglass Camera | Unbound (Controls menu) | — |
| Switch Clean / HUD Capture | — | `/journal hud pre` / `/journal hud post` |
| Check Buffer & FFmpeg Status | — | `/journal status` |

---

## Requirements

- **Minecraft**: `1.21.1`, `1.21.11`, or `26.3`
- **Fabric Loader**: `>= 0.18.0`
- **Fabric API**: matching target Minecraft version (`0.116.18+1.21.1`, `0.141.2+1.21.11`, or `0.166.2+26.3`)
- **Java**: `21+` (`1.21.1` / `1.21.11`), `25+` (`26.3`)

---

## Building & Testing (Stonecutter Multi-Version)

```powershell
.\gradlew.bat chiseledTest chiseledBuild --no-daemon
.\gradlew.bat :26.3:runClientGameTest --no-daemon
```

Release JARs are written to:
- `versions/1.21.1/build/libs/journal_included-1.0.0+1.21.1.jar`
- `versions/1.21.11/build/libs/journal_included-1.0.0+1.21.11.jar`
- `versions/26.3/build/libs/journal_included-1.0.0+26.3.jar`

---

## Credits

- Promotional icon and 3D render textures use the **[Trailers Vision](https://modrinth.com/resourcepack/trailers-vision)** resource pack by **DiamondIsntHere** & **Roxtro**, licensed under [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/).

---

## Localization & License

- Full **English (`en_us`)** and **Russian (`ru_ru`)** translations included.
- Licensed under [MIT](LICENSE).
