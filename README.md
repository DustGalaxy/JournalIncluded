<p align="center">
  <img src="docs/banner.png" alt="Melt Tape" width="680" />
</p>

# Melt Tape

A **100% client-side** Minecraft `26.3` Fabric mod that turns your adventures into a **cross-instance instant clip recorder and living scrapbook journal** floating directly over the game world.

No replay packet lock-in, no bulky windows — record rolling ShadowPlay-style clips (`pre + post` roll), snap clean or HUD photos (including **Spyglass Camera** mode), and arrange them into physical 2-page scrapbook spreads with playable inline clips, item chips, book/sign notes, hand-drawn arrows, and Minecraft music tracks.

---

## Key Features

- **Cross-Instance Memory Library (`~/MeltTape/`)**:
  - Every photo, `.sbclip` recording, scrapbook spread (`book.json`), and Story collection (`stories.json`) lives in one unified library shared across all your modpacks and Minecraft profiles.
- **ShadowPlay-Style Rolling Clip Buffer + Photos**:
  - Continuous in-memory pre-roll buffer (`preSeconds`, configurable) combined with post-roll capture (`postSeconds`) saved into compact, seekable `.sbclip` files (`MTCL` v1).
  - Switch anytime between **Clean World (`PRE_HUD`)** and **With HUD (`POST_HUD`)** capture modes.
  - **Spyglass Camera**: Aiming through a spyglass automatically captures clean world photos without the spyglass overlay vignette.
  - **Auto-Moments**: Optional automatic clip triggers on clutch survival, dimension travel, advancements, and boss encounters (tagged `"auto"`).
- **Windowless Diegetic Scrapbook UI**:
  - **Centered Physical 2-Page Book**: Stitched hardcover (`Leather`, `Linen`, `Grimoire`, `Emerald`, `Amethyst`), independent paper textures (`Parchment`, `Dotted`, `Grid`, `Ruled`, `Kraft`, `Night Folio`), curved page gutter shading, silk bookmark ribbon, page-flip animation, and authentic book/paper sounds.
  - **Bottom Horizontal Dot-Timeline + Focus Fan**: Inline `Search` and `★` favorites filter alongside a chronological dot-line with a 3-card tilted Polaroid Focus Fan hovering over the active memory.
  - **Direct Manipulation & Context Menus**: Click the right-edge Quill tab (`✎`) to drag, rotate, resize from all 4 corners, draw arrows, edit text/titles inline, paste held items (`Item Chip`), capture held written books or crosshair signs (`Book / Sign Note`), cycle frame styles (`polaroid`, `tape`, `corners`, `clean`), and play Minecraft music tracks (`C418`, `Lena Raine`).
  - **In-Book Settings & World Archive**: Toggle capture timings, themes, covers, paper, and per-world visibility directly on an open journal spread.
- **Custom PNG Stickers & Frames + Downloadable Sticker Packs + FFmpeg Export**:
  - Drop `.png` files, pack subfolders, or downloaded `.zip` sticker packs directly into `~/MeltTape/assets/stickers/` (and frames into `~/MeltTape/assets/frames/`) — open the folder or hot-reload packs straight from the in-game Sticker Picker (`📁` / `↻`).
  - Export `.sbclip` recordings asynchronously to **MP4** or **GIF** using FFmpeg (auto-detected or configurable).
- **Addon & Sticker Pack API (`"melt_tape_addon"`)**:
  - Extensible registry (`MeltTapeAddonRegistry`) for custom widget types, timeline filters, media exporters, and custom sticker packs (`registerStickerPack(StickerPackDescriptor)`).

---

## Sticker Packs & Addons

Players and creators can add downloadable sticker packs in three ways:

1. **ZIP Archive or Folder Packs (`~/MeltTape/assets/stickers/`)**:
   - Drop a `.zip` pack (e.g., `cute_mobs.zip`) or a subfolder (`cute_mobs/`) containing `.png` stickers and an optional `pack.json`:
     ```json
     {
       "name": "Cute Mobs",
       "author": "YourName"
     }
     ```
   - Loose `.png` files placed directly in `~/MeltTape/assets/stickers/` appear in the **Custom** tab.
2. **Minecraft Resource Packs**:
   - Place `.png` textures under `assets/<namespace>/melt_tape/stickers/<pack_id>/*.png` with an optional `pack.json` in the same folder.
3. **Fabric Addon Mods (`"melt_tape_addon"` entrypoint)**:
   - Implement `MeltTapeAddon` and register packs via `registrar.registerStickerPack(new StickerPackDescriptor(...))`.

---

## Controls & Commands

| Action | Default Keybind | Command |
| --- | --- | --- |
| Open Scrapbook Journal | `J` | `/melttape` |
| Take Scrapbook Photo | `F8` | `/melttape photo` |
| Save Instant Clip (`pre + post`) | `F9` | `/melttape clip` |
| Toggle Spyglass Camera | Unbound (Controls menu) | — |
| Switch Clean / HUD Capture | — | `/melttape hud pre` / `/melttape hud post` |
| Check Buffer & FFmpeg Status | — | `/melttape status` |

---

## Requirements

- **Minecraft**: `26.3` (`~26.3`)
- **Fabric Loader**: `>=0.18.0` (built with `0.20.1`)
- **Fabric API**: `26.3` (`0.166.2+26.3` or compatible)
- **Java**: `25+`

---

## Building & Testing

```powershell
.\gradlew.bat test build
.\gradlew.bat runClientGameTest
```

## License

MIT — see [LICENSE](LICENSE) if present, or `fabric.mod.json`.
