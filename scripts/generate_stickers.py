"""Generate Melt Tape's bundled 32x32 die-cut pixel-art starter sticker pack.

Usage:
    uv run --no-project --with pillow python MeltTape/scripts/generate_stickers.py
"""

from __future__ import annotations

import json
from pathlib import Path
from PIL import Image

SIZE = 32

FONT_3X5: dict[str, tuple[str, ...]] = {
    "C": ("###", "#..", "#..", "#..", "###"),
    "E": ("###", "#..", "###", "#..", "###"),
    "G": ("###", "#..", "#.#", "#.#", "###"),
    "I": ("###", ".#.", ".#.", ".#.", "###"),
    "L": ("#..", "#..", "#..", "#..", "###"),
    "O": ("###", "#.#", "#.#", "#.#", "###"),
    "P": ("###", "#.#", "###", "#..", "#.."),
    "W": ("#.#", "#.#", "###", "###", "#.#"),
}


def make_canvas() -> Image.Image:
    return Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))


def put(img: Image.Image, x: int, y: int, rgba: tuple[int, int, int, int]) -> None:
    if 0 <= x < SIZE and 0 <= y < SIZE:
        img.putpixel((x, y), rgba)


def fill_rect(img: Image.Image, x0: int, y0: int, x1: int, y1: int, rgba: tuple[int, int, int, int]) -> None:
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            put(img, x, y, rgba)


def fill_round_rect(
    img: Image.Image, x0: int, y0: int, x1: int, y1: int, radius: int, rgba: tuple[int, int, int, int]
) -> None:
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            dx = 0
            dy = 0
            if x < x0 + radius:
                dx = (x0 + radius) - x
            elif x > x1 - radius:
                dx = x - (x1 - radius)
            if y < y0 + radius:
                dy = (y0 + radius) - y
            elif y > y1 - radius:
                dy = y - (y1 - radius)
            if dx * dx + dy * dy <= radius * radius + 1:
                put(img, x, y, rgba)


def fill_circle(
    img: Image.Image, cx: float, cy: float, r: float, rgba: tuple[int, int, int, int]
) -> None:
    for y in range(SIZE):
        for x in range(SIZE):
            if (x - cx) ** 2 + (y - cy) ** 2 <= r * r:
                put(img, x, y, rgba)


def draw_text_3x5(img: Image.Image, text: str, start_x: int, start_y: int, rgba: tuple[int, int, int, int]) -> None:
    x = start_x
    for ch in text:
        glyph = FONT_3X5[ch]
        for gy, row in enumerate(glyph):
            for gx, cell in enumerate(row):
                if cell == "#":
                    put(img, x + gx, start_y + gy, rgba)
        x += 4


def dilate(mask: list[list[bool]], radius_sq: int) -> list[list[bool]]:
    out = [[False] * SIZE for _ in range(SIZE)]
    r = int(radius_sq**0.5) + 1
    for y in range(SIZE):
        for x in range(SIZE):
            if not mask[y][x]:
                continue
            for dy in range(-r, r + 1):
                for dx in range(-r, r + 1):
                    if dx * dx + dy * dy <= radius_sq:
                        nx, ny = x + dx, y + dy
                        if 0 <= nx < SIZE and 0 <= ny < SIZE:
                            out[ny][nx] = True
    return out


def to_die_cut_sticker(fg: Image.Image) -> Image.Image:
    px = fg.load()
    fg_mask = [[px[x, y][3] > 0 for x in range(SIZE)] for y in range(SIZE)]
    white_mask = dilate(fg_mask, 5)  # ~2.2px rounded white die-cut border
    rim_mask = dilate(white_mask, 1)  # 1px outer gray edge

    out = make_canvas()
    out_px = out.load()

    # Baked soft drop shadow (+1, +1)
    for y in range(SIZE):
        for x in range(SIZE):
            sx, sy = x - 1, y - 1
            if 0 <= sx < SIZE and 0 <= sy < SIZE and rim_mask[sy][sx]:
                out_px[x, y] = (0, 0, 0, 72)

    # Outer soft-gray vinyl rim
    for y in range(SIZE):
        for x in range(SIZE):
            if rim_mask[y][x] and not white_mask[y][x]:
                out_px[x, y] = (200, 200, 200, 185)

    # Crisp 2px white die-cut backing
    for y in range(SIZE):
        for x in range(SIZE):
            if white_mask[y][x]:
                out_px[x, y] = (255, 255, 255, 255)

    # Composite foreground
    out.alpha_composite(fg)
    return out


def build_badge_round_gold() -> Image.Image:
    fg = make_canvas()
    fill_circle(fg, 15.5, 15.5, 10.2, (180, 105, 14, 255))
    fill_circle(fg, 15.5, 15.5, 9.0, (245, 158, 11, 255))
    fill_circle(fg, 15.0, 15.0, 7.2, (251, 191, 36, 255))
    # Star emblem in center
    star_pts = [
        (15, 10), (16, 10),
        (14, 11), (15, 11), (16, 11), (17, 11),
        (11, 13), (12, 13), (13, 13), (14, 13), (15, 13), (16, 13), (17, 13), (18, 13), (19, 13), (20, 13),
        (12, 14), (13, 14), (14, 14), (15, 14), (16, 14), (17, 14), (18, 14), (19, 14),
        (13, 15), (14, 15), (15, 15), (16, 15), (17, 15), (18, 15),
        (13, 16), (14, 16), (15, 16), (16, 16), (17, 16), (18, 16),
        (12, 17), (13, 17), (14, 17), (17, 17), (18, 17), (19, 17),
        (12, 18), (13, 18), (18, 18), (19, 18),
    ]
    for sx, sy in star_pts:
        put(fg, sx, sy, (254, 249, 195, 255))
    return to_die_cut_sticker(fg)


def build_badge_round_emerald() -> Image.Image:
    fg = make_canvas()
    fill_circle(fg, 15.5, 15.5, 10.2, (6, 78, 59, 255))
    fill_circle(fg, 15.5, 15.5, 9.0, (16, 185, 129, 255))
    fill_circle(fg, 15.0, 15.0, 6.8, (52, 211, 153, 255))
    for dy in range(-4, 5):
        span = 4 - abs(dy)
        for dx in range(-span, span + 1):
            c = (209, 250, 229, 255) if dy < 0 and dx <= 0 else (5, 150, 105, 255)
            put(fg, 15 + dx, 15 + dy, c)
    return to_die_cut_sticker(fg)


def build_smiley() -> Image.Image:
    fg = make_canvas()
    fill_circle(fg, 15.5, 15.5, 10.2, (202, 138, 4, 255))
    fill_circle(fg, 15.5, 15.5, 9.1, (250, 204, 21, 255))
    fill_circle(fg, 13.5, 13.0, 5.5, (254, 240, 138, 255))
    # Eyes
    fill_rect(fg, 11, 12, 12, 14, (51, 30, 10, 255))
    fill_rect(fg, 19, 12, 20, 14, (51, 30, 10, 255))
    # Rosy cheeks
    fill_rect(fg, 9, 16, 10, 17, (251, 113, 133, 255))
    fill_rect(fg, 21, 16, 22, 17, (251, 113, 133, 255))
    # Smile
    for sx, sy in [(11, 18), (12, 19), (13, 20), (14, 20), (15, 20), (16, 20), (17, 20), (18, 20), (19, 19), (20, 18)]:
        put(fg, sx, sy, (51, 30, 10, 255))
    return to_die_cut_sticker(fg)


def build_coin() -> Image.Image:
    fg = make_canvas()
    fill_circle(fg, 15.5, 15.5, 10.0, (161, 98, 7, 255))
    fill_circle(fg, 15.5, 15.5, 8.8, (250, 204, 21, 255))
    fill_circle(fg, 15.5, 15.5, 6.8, (234, 179, 8, 255))
    fill_rect(fg, 14, 11, 16, 20, (254, 249, 195, 255))
    fill_rect(fg, 15, 12, 16, 19, (254, 240, 138, 255))
    return to_die_cut_sticker(fg)


def build_pill(text: str, border_col: tuple[int, int, int, int], fill_col: tuple[int, int, int, int], top_shine: tuple[int, int, int, int]) -> Image.Image:
    fg = make_canvas()
    fill_round_rect(fg, 3, 9, 28, 22, 5, border_col)
    fill_round_rect(fg, 4, 10, 27, 21, 4, fill_col)
    fill_round_rect(fg, 6, 11, 25, 13, 2, top_shine)
    text_w = len(text) * 4 - 1
    tx = (SIZE - text_w) // 2
    ty = 13
    draw_text_3x5(fg, text, tx + 1, ty + 1, (15, 23, 42, 160))
    draw_text_3x5(fg, text, tx, ty, (255, 255, 255, 255))
    return to_die_cut_sticker(fg)


def build_heart() -> Image.Image:
    fg = make_canvas()
    rows = [
        "..####..####..",
        ".######.#####.",
        "##############",
        "##############",
        "##############",
        ".############.",
        "..##########..",
        "...########...",
        "....######....",
        ".....####.....",
        "......##......",
    ]
    ox, oy = 9, 10
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch == "#":
                is_edge = y == 0 or y == len(rows) - 1 or x == 0 or x == len(row) - 1 or row[x - 1] == "." or row[x + 1] == "."
                c = (159, 18, 57, 255) if is_edge else (244, 63, 94, 255)
                put(fg, ox + x, oy + y, c)
    # Highlight
    for hx, hy in [(11, 12), (12, 12), (11, 13)]:
        put(fg, hx, hy, (254, 205, 211, 255))
    return to_die_cut_sticker(fg)


def build_star() -> Image.Image:
    fg = make_canvas()
    rows = [
        ".......##.......",
        "......####......",
        "......####......",
        ".....######.....",
        "################",
        ".##############.",
        "..############..",
        "...##########...",
        "...##########...",
        "..#####..#####..",
        "..###......###..",
        ".##..........##.",
    ]
    ox, oy = 8, 9
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch == "#":
                c = (250, 204, 21, 255) if y < 6 else (234, 179, 8, 255)
                put(fg, ox + x, oy + y, c)
    fill_rect(fg, 14, 11, 15, 14, (254, 249, 195, 255))
    return to_die_cut_sticker(fg)


def build_crown() -> Image.Image:
    fg = make_canvas()
    rows = [
        "#......##......#",
        "##....####....##",
        "###..######..###",
        "################",
        "################",
        "################",
        "################",
        ".##############.",
    ]
    ox, oy = 8, 12
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch == "#":
                c = (217, 119, 6, 255) if y >= 6 else (250, 204, 21, 255)
                put(fg, ox + x, oy + y, c)
    fill_rect(fg, 10, 16, 11, 17, (244, 63, 94, 255))
    fill_rect(fg, 15, 15, 16, 17, (56, 189, 248, 255))
    fill_rect(fg, 20, 16, 21, 17, (244, 63, 94, 255))
    return to_die_cut_sticker(fg)


def build_diamond_gem() -> Image.Image:
    fg = make_canvas()
    rows = [
        "....########....",
        "..############..",
        ".##############.",
        "################",
        "################",
        ".##############.",
        "..############..",
        "...##########...",
        "....########....",
        ".....######.....",
        "......####......",
        ".......##.......",
    ]
    ox, oy = 8, 10
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch == "#":
                if y <= 3 and x <= 8:
                    c = (165, 243, 252, 255)
                elif y <= 4:
                    c = (56, 189, 248, 255)
                else:
                    c = (14, 116, 144, 255)
                put(fg, ox + x, oy + y, c)
    return to_die_cut_sticker(fg)


def build_creeper_face() -> Image.Image:
    fg = make_canvas()
    fill_round_rect(fg, 6, 6, 25, 25, 4, (21, 128, 61, 255))
    fill_round_rect(fg, 7, 7, 24, 24, 3, (34, 197, 94, 255))
    fill_rect(fg, 9, 8, 14, 10, (74, 222, 128, 255))
    # Eyes
    fill_rect(fg, 10, 11, 13, 14, (15, 23, 42, 255))
    fill_rect(fg, 18, 11, 21, 14, (15, 23, 42, 255))
    # Nose & mouth
    fill_rect(fg, 14, 15, 17, 20, (15, 23, 42, 255))
    fill_rect(fg, 12, 17, 13, 22, (15, 23, 42, 255))
    fill_rect(fg, 18, 17, 19, 22, (15, 23, 42, 255))
    return to_die_cut_sticker(fg)


def build_sword() -> Image.Image:
    fg = make_canvas()
    for i in range(11):
        bx = 22 - i
        by = 8 + i
        put(fg, bx, by, (103, 232, 249, 255))
        put(fg, bx - 1, by, (34, 211, 238, 255))
        put(fg, bx, by + 1, (8, 145, 178, 255))
    # Crossguard
    for d in range(-3, 4):
        put(fg, 12 + d, 19 + d, (146, 64, 14, 255))
        put(fg, 11 + d, 19 + d, (217, 119, 6, 255))
    # Handle + pommel
    for i in range(4):
        put(fg, 10 - i, 21 + i, (120, 53, 15, 255))
    fill_rect(fg, 6, 24, 7, 25, (250, 204, 21, 255))
    return to_die_cut_sticker(fg)


def build_pickaxe() -> Image.Image:
    fg = make_canvas()
    # Handle
    for i in range(14):
        put(fg, 8 + i, 23 - i, (146, 64, 14, 255))
        put(fg, 8 + i, 24 - i, (120, 53, 15, 255))
    # Curved cyan pick head
    head = [
        (13, 7), (14, 7), (15, 7), (16, 7), (17, 7), (18, 7), (19, 8), (20, 8),
        (21, 9), (22, 10), (23, 11), (24, 12), (24, 13), (24, 14), (24, 15), (23, 16),
        (15, 8), (16, 8), (17, 8), (18, 8), (19, 9), (20, 9), (21, 10), (22, 11), (23, 12), (23, 13),
    ]
    for hx, hy in head:
        put(fg, hx, hy, (34, 211, 238, 255))
    for hx, hy in [(15, 7), (16, 7), (17, 7), (21, 9), (22, 10)]:
        put(fg, hx, hy, (165, 243, 252, 255))
    return to_die_cut_sticker(fg)


def build_fire() -> Image.Image:
    fg = make_canvas()
    outer = [
        ".....##.....",
        "....####....",
        "....#####...",
        "...######...",
        "..########..",
        ".##########.",
        ".##########.",
        ".##########.",
        "..########..",
        "...######...",
    ]
    ox, oy = 10, 10
    for y, row in enumerate(outer):
        for x, ch in enumerate(row):
            if ch == "#":
                put(fg, ox + x, oy + y + 2, (234, 88, 12, 255))
    fill_round_rect(fg, 13, 14, 18, 20, 2, (250, 204, 21, 255))
    fill_rect(fg, 14, 16, 17, 19, (254, 249, 195, 255))
    return to_die_cut_sticker(fg)


def build_skull() -> Image.Image:
    fg = make_canvas()
    fill_round_rect(fg, 8, 7, 23, 19, 5, (203, 213, 225, 255))
    fill_round_rect(fg, 9, 8, 22, 18, 4, (248, 250, 252, 255))
    fill_rect(fg, 11, 19, 20, 23, (226, 232, 240, 255))
    # Eyes + nose + teeth gaps
    fill_rect(fg, 11, 12, 13, 14, (30, 41, 59, 255))
    fill_rect(fg, 18, 12, 20, 14, (30, 41, 59, 255))
    fill_rect(fg, 15, 16, 16, 17, (51, 65, 85, 255))
    for tx in (13, 15, 17, 19):
        fill_rect(fg, tx, 21, tx, 23, (51, 65, 85, 255))
    return to_die_cut_sticker(fg)


def build_speech_bubble() -> Image.Image:
    fg = make_canvas()
    fill_round_rect(fg, 5, 7, 26, 20, 4, (3, 105, 161, 255))
    fill_round_rect(fg, 6, 8, 25, 19, 3, (56, 189, 248, 255))
    # Bubble tail
    fill_rect(fg, 10, 20, 13, 22, (56, 189, 248, 255))
    fill_rect(fg, 10, 23, 11, 23, (3, 105, 161, 255))
    # Dots
    for dx in (10, 15, 20):
        fill_rect(fg, dx, 13, dx + 1, 14, (255, 255, 255, 255))
    return to_die_cut_sticker(fg)


def main() -> None:
    repo_root = Path(__file__).resolve().parent.parent
    out_dir = repo_root / "src" / "main" / "resources" / "assets" / "melt_tape" / "melt_tape" / "stickers" / "starter"
    out_dir.mkdir(parents=True, exist_ok=True)

    stickers: dict[str, Image.Image] = {
        "badge_round_gold.png": build_badge_round_gold(),
        "badge_round_emerald.png": build_badge_round_emerald(),
        "smiley.png": build_smiley(),
        "coin.png": build_coin(),
        "pill_gg.png": build_pill("GG", (153, 27, 27, 255), (239, 68, 68, 255), (252, 165, 165, 255)),
        "pill_wow.png": build_pill("WOW", (3, 105, 161, 255), (14, 165, 233, 255), (125, 211, 252, 255)),
        "pill_epic.png": build_pill("EPIC", (88, 28, 135, 255), (147, 51, 234, 255), (216, 180, 254, 255)),
        "pill_lol.png": build_pill("LOL", (6, 95, 70, 255), (16, 185, 129, 255), (110, 231, 183, 255)),
        "heart.png": build_heart(),
        "star.png": build_star(),
        "crown.png": build_crown(),
        "diamond_gem.png": build_diamond_gem(),
        "creeper_face.png": build_creeper_face(),
        "sword.png": build_sword(),
        "pickaxe.png": build_pickaxe(),
        "fire.png": build_fire(),
        "skull.png": build_skull(),
        "speech_bubble.png": build_speech_bubble(),
    }

    written: list[Path] = []
    pack_json = out_dir / "pack.json"
    pack_json.write_text(json.dumps({"name": "Starter Stickers", "author": "Melt Tape"}, indent=2) + "\n", encoding="utf-8")
    written.append(pack_json)

    for filename, img in stickers.items():
        target = out_dir / filename
        img.save(target, format="PNG")
        written.append(target)

    for path in written:
        print(path)


if __name__ == "__main__":
    main()
