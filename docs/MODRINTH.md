# Modrinth Page Data — Melt Tape

## 1. Project Settings & Multi-Version Upload Metadata

- **Mod Name**: `Melt Tape`
- **Environments**: Client: `Required` | Server: `Unsupported` *(100% client-side — works on any vanilla, modded, or Realms server without server installation)*
- **Categories**: `Utility`, `Decoration`, `HUD`
- **License**: `MIT`
- **External Links**:
  - **Source**: `https://github.com/DustGalaxy/MeltTape`
  - **Issues**: `https://github.com/DustGalaxy/MeltTape/issues`

### Version Uploads (`1.0.0` — 3 Separate Modrinth Versions)

> Upload **one Modrinth Version per target Minecraft JAR** (never `-sources.jar` or `-dev.jar`). Do **NOT** add `minecraft`, `fabricloader`, or `java` to Dependencies.

1. **Minecraft `26.3`**
   - **Primary File**: `versions/26.3/build/libs/melt_tape-1.0.0+26.3.jar`
   - **Channel**: `Release`
   - **Version Number**: `1.0.0+26.3`
   - **Mod Loaders**: `Fabric`
   - **Game Versions**: `26.3`
   - **Dependencies**: `Fabric API` -> **Required**

2. **Minecraft `1.21.11`**
   - **Primary File**: `versions/1.21.11/build/libs/melt_tape-1.0.0+1.21.11.jar`
   - **Channel**: `Release`
   - **Version Number**: `1.0.0+1.21.11`
   - **Mod Loaders**: `Fabric`
   - **Game Versions**: `1.21.11`
   - **Dependencies**: `Fabric API` -> **Required**

3. **Minecraft `1.21.1`**
   - **Primary File**: `versions/1.21.1/build/libs/melt_tape-1.0.0+1.21.1.jar`
   - **Channel**: `Release`
   - **Version Number**: `1.0.0+1.21.1`
   - **Mod Loaders**: `Fabric`
   - **Game Versions**: `1.21.1`
   - **Dependencies**: `Fabric API` -> **Required**

---

## 2. Summary & GitHub Metadata

### Modrinth Short Summary (143 chars)
```text
Client-side instant clip recorder and living 2-page scrapbook journal shared across modpacks, with auto-moments, spyglass camera, and PNG export.
```

### GitHub About (149 chars)
```text
Client-side Minecraft (1.21.1 / 1.21.11 / 26.3) Fabric mod: cross-instance instant clip recorder & living 2-page scrapbook journal over the live world.
```

### GitHub Topics
```text
minecraft, fabric, minecraft-mod, scrapbook, clip-recorder, client-side, photography, java
```

---

## 3. Project Description (Copy-Paste to Modrinth)

````markdown
<p align="center">
  <img src="https://raw.githubusercontent.com/DustGalaxy/MeltTape/main/docs/banner.png" alt="Melt Tape" width="760">
</p>

**Melt Tape** is a **100% client-side** instant clip recorder and living 2-page scrapbook journal that floats directly over your Minecraft world — and shares all of your memories across every modpack, profile, and Minecraft version.

> **Works Everywhere**: No server installation required. Capture memories in Singleplayer, Realms, or any multiplayer server and keep them in one shared personal library (`~/MeltTape/`).

Press **`J`** to open your scrapbook, **`F8`** to snap a photo, **`F9`** to save an instant rolling clip, or run **`/melttape`**.

---

## Features

### Instant Clips, Photos & Spyglass Camera
- **Rolling Clip Buffer** — Continuously keeps the last few seconds of gameplay ready in memory (`10–60 FPS`) so pressing **`F9`** saves both what just happened and the moments right after.
- **Clean World or With HUD** — Switch between clean world captures and HUD captures anytime with `/melttape hud pre` or `/melttape hud post`.
- **Spyglass Camera Viewfinder** — Aim through a spyglass for a built-in camera viewfinder inside the lens (with compass, FPS readout, and quick `[F8]` / `[F9]` hints) that captures clean zoomed photos without the dark vignette.
- **Auto-Moments** — Automatically save clips when you earn **Advancements** (with presets plus a filter menu supporting modded advancements), survive on **half a heart**, **change dimensions**, **defeat bosses/raids**, or **die**.

### Physical 2-Page Scrapbook & Bookshelf
- **Slide-Out Wooden Bookshelf** — Organize multiple Stories on a shelf tucked to the side of your screen, with search and smooth 3D book open/close animations.
- **Tactile Desk Book** — Move and resize the open book freely on screen, flip pages with 3D page-turn animation and paper sounds, and customize **5 covers**, **6 paper styles**, and **7 interface themes**.
- **Timeline & Moment Cards** — Browse memories chronologically on a bottom dot-timeline, search by text, biome, world, or instance, mark favorites (`★`), and edit captions and tags.

### Items, Books, Signs & 3D Gear Badges
- **3D Moment Gear** — Every photo and clip remembers the armor, trims, and held items you were wearing at that moment — hover or click the badge to inspect a live 3D preview of your character from that memory.
- **Item Badges** — Paste held items onto any page in **6 visual styles** (`Classic`, `MC Slot`, `Gold Relic`, `Museum Tag`, `Obsidian Neon`, `Minimal`) or icon-only mode.
- **Books, Signs & Desk Notes Pile** — Save written books, editable books, and world signs (press **`K`** while looking at a sign or click the capture button inside book/sign screens) into your Desk Pile, paste collapsible multi-page mini-books and double-sided signs onto pages, and export journal text back into a **Book and Quill** in your hand.

### Custom Stickers, Frames & Sharing
- **Drag-and-Drop Customization** — Drop `.png` stickers, `.png` frames, `.zip` sticker packs, or `.melttape` Story bundles straight into the Minecraft window.
- **1-Click PNG & Video Export** — Export a decorated 2-page spread or single Polaroid card as a PNG image, export clips as **MP4** or **GIF** (with FFmpeg), or share whole Stories as `.melttape` files with friends.
- **Music & Drawing** — Sketch freehand ink notes and arrows on pages and attach Minecraft music tracks to individual spreads.

---

## Controls & Commands
- **`J`** / `/melttape` — Open or close the Scrapbook Journal
- **`F8`** / `/melttape photo` — Take a Scrapbook Photo
- **`F9`** / `/melttape clip` — Save an Instant Rolling Clip
- **`K`** — Save the sign you are looking at into your Desk Pile
- **`/melttape hud pre`** | **`/melttape hud post`** — Switch between clean world and HUD capture
- **`/melttape status`** — Check rolling buffer and exporter status

---

## Compatibility & Languages
- **Client**: Required | **Server**: Unsupported (100% client-side)
- Available for **Minecraft `1.21.1`**, **`1.21.11`**, and **`26.3`** on **Fabric** (`0.18.0+`)
- Requires **Fabric API**
- Full **English** and **Russian** translations included
````

---

## 4. Player-Facing Release Changelog (`1.0.0` — All MC Targets)

```markdown
**Initial release of Melt Tape!**

Press **`J`** to open your floating scrapbook journal, **`F8`** to snap a photo, **`F9`** to save an instant rolling clip, or **`K`** while looking at a sign to save it for later.

### Highlights
- **Cross-Instance Memory Library**: Your photos, rolling video clips, Stories, and custom stickers are stored in one shared library (`~/MeltTape/`) across all your profiles and Minecraft versions.
- **Instant Clips, Photos & Spyglass Camera**: Capture rolling pre-roll + post-roll gameplay clips (`10–60 FPS`), clean world or HUD photos, and zoomed Spyglass Viewfinder shots with subtle shutter feedback.
- **Auto-Moments**: Automatically record clips on Advancements (with customizable presets and support for modded advancements), Boss/Raid victories, near-death clutches, dimension changes, and deaths.
- **Tactile 2-Page Scrapbook & Bookshelf**: Shelve and open Stories from a slide-out wooden bookshelf with 3D cover animations, move and resize the open book on screen, flip pages with 3D page turns and paper sounds, and pick from 5 covers, 6 paper textures, and 7 interface themes.
- **3D Moment Gear, Item Badges & Book/Sign Notes**: Inspect a live 3D character preview of the armor and items you wore in any memory, paste held items in 6 badge styles, capture and browse multi-page books and double-sided signs, and export journal notes back into a Book and Quill in your hand.
- **Drag-and-Drop Stickers, PNG Spreads & Story Sharing**: Drop PNG stickers, PNG frames, ZIP sticker packs, or `.melttape` Story bundles straight onto the game window, export full 2-page spreads or Polaroid cards to PNG, and export clips to MP4 or GIF with FFmpeg.

### Compatibility & Languages
- Built for **Fabric** on **Minecraft `1.21.1`**, **`1.21.11`**, and **`26.3`** (requires **Fabric API**).
- Works **100% client-side** in Singleplayer, Realms, and any multiplayer server.
- Full **English** and **Russian** translations included.
```
