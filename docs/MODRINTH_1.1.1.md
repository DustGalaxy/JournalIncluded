# Modrinth Upload Data — Journal Included `1.1.1`

## Project Settings
- **Environments**: `Client: Required` | `Server: Unsupported`
- **License**: `MIT`
- **Categories**: `Utility`, `Decoration`, `HUD`
- **Source / Issues**: `https://github.com/DustGalaxy/JournalIncluded`

---

## Version Uploads (3 Separate Modrinth Versions)

> Upload **one Modrinth Version per target Minecraft JAR** (never `-sources.jar` or `-dev.jar`). Do **NOT** add `minecraft`, `fabricloader`, or `java` to Dependencies.

1. **Minecraft `26.3`**
   - **Primary File**: `versions/26.3/build/libs/journal_included-1.1.1+26.3.jar`
   - **Channel**: `Release`
   - **Version Number**: `1.1.1+26.3`
   - **Mod Loaders**: `Fabric`
   - **Game Versions**: `26.3`
   - **Dependencies**: `Fabric API` -> **Required**

2. **Minecraft `1.21.11`**
   - **Primary File**: `versions/1.21.11/build/libs/journal_included-1.1.1+1.21.11.jar`
   - **Channel**: `Release`
   - **Version Number**: `1.1.1+1.21.11`
   - **Mod Loaders**: `Fabric`
   - **Game Versions**: `1.21.11`
   - **Dependencies**: `Fabric API` -> **Required**

3. **Minecraft `1.21.1`**
   - **Primary File**: `versions/1.21.1/build/libs/journal_included-1.1.1+1.21.1.jar`
   - **Channel**: `Release`
   - **Version Number**: `1.1.1+1.21.1`
   - **Mod Loaders**: `Fabric`
   - **Game Versions**: `1.21.1`
   - **Dependencies**: `Fabric API` -> **Required**

---

## Player-Facing Changelog (`1.1.1` — Copy-Paste to Modrinth)

```markdown
### What's New
- **In-Card Photo & Clip Zoom (up to 8×)**: Scroll the mouse wheel over any photo or video card to zoom in toward your cursor, drag to pan around details, and click the top-left zoom badge (or right-click -> *Reset Zoom*) to reset. Your zoom and pan position is saved per card.
- **Pre-Roll Toggle & 480p Preset for Lower-End PCs**: Added an explicit **Pre-roll ON/OFF** switch and a **`480p`** resolution option alongside `720p` and `1080p` in Settings. Manual **`F9`** clips and Auto-Moments still record post-trigger clips even when pre-roll is turned off.
- **Expanded Addon Support**: Addons can now attach custom capture metadata, add page context-menu actions, and place static photo cards onto journal pages.

### Performance & Polish
- **Much Lighter Default Footprint**: Pre-roll now defaults to **OFF (`0s`)** at **`720p 30 FPS`**, using zero background clip memory until you enable pre-roll.
- **Smoother Book UI & Clip Playback**: Sped up scrapbook rendering, reduced memory allocations during clip recording, and improved playback smoothness for existing `1080p` clips.
- **Bug Fixes**: Fixed text disappearing on rotated signs and mini-books, improved `60 FPS` clip capture pacing, removed the white camera flash overlay, and fixed addon-embedded photos being treated as video clips.

### Compatibility & Languages
- Built for **Fabric** on **Minecraft `1.21.1`**, **`1.21.11`**, and **`26.3`** (requires **Fabric API**).
- Works **100% client-side** in Singleplayer, Realms, and any multiplayer server.
- Full **English** and **Russian** translations included.
```
