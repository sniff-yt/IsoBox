"""
IsoBox Workbench — High-Resolution PBR & Typographic Decal Texture Generator
Uses Pillow (PIL) to generate razor-sharp textures for the 3D PC Workbench:
  - app/src/main/assets/workshop/textures/mb_pcb.jpg (2048x2048)
  - app/src/main/assets/workshop/textures/mb_bump.jpg (2048x2048)
  - tools/blender/tex_cache/*.png (packed directly into .glb exports by Blender 4.0)

Run:
    python3 tools/blender/generate_textures.py
"""
import math
import os
import random
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
TEX_OUT = os.path.join(ROOT, "app", "src", "main", "assets", "workshop", "textures")
CACHE_OUT = os.path.join(os.path.dirname(__file__), "tex_cache")
os.makedirs(TEX_OUT, exist_ok=True)
os.makedirs(CACHE_OUT, exist_ok=True)

FONT_SANS_BOLD = "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf"
FONT_SANS_REG = "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf"
FONT_MONO_BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf"
FONT_MONO_REG = "/usr/share/fonts/truetype/liberation/LiberationMono-Regular.ttf"
FONT_DJ_BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"


def font(path, size):
    return ImageFont.truetype(path, size)


def mb_px(by, bz, size=2048):
    """Exact mapping from mb_heatsink.glb Blender local (by, bz) to mb_pcb.jpg pixel coords.
    Motherboard PCB PlaneGeometry(1.72, 2.04) rotated +PI/2 around Y:
      u=0 -> by=-0.86 (front edge, +Z in case, LEFT from camera)
      u=1 -> by=+0.86 (rear edge,  -Z in case, RIGHT from camera)
      v=1 -> bz=+1.02 (top edge,   +Y in case, py=0)
      v=0 -> bz=-1.02 (bottom edge,-Y in case, py=2048)
    """
    return (
        int(round((by + 0.86) / 1.72 * size)),
        int(round((1.02 - bz) / 2.04 * size)),
    )


def brushed_noise_bg(w, h, base_rgb, streak_amp=8, vertical=False, seed=42):
    rng = random.Random(seed)
    img = Image.new("RGB", (w, h), base_rgb)
    draw = ImageDraw.Draw(img)
    r0, g0, b0 = base_rgb
    count = int((h if not vertical else w) * 1.4)
    for _ in range(count):
        delta = rng.randint(-streak_amp, streak_amp)
        col = (
            max(0, min(255, r0 + delta)),
            max(0, min(255, g0 + delta)),
            max(0, min(255, b0 + delta + (1 if delta > 0 else 0))),
        )
        if not vertical:
            y = rng.randint(0, h - 1)
            x0 = rng.randint(0, w // 3)
            x1 = rng.randint(w * 2 // 3, w)
            draw.line([(x0, y), (x1, y)], fill=col, width=1)
        else:
            x = rng.randint(0, w - 1)
            y0 = rng.randint(0, h // 3)
            y1 = rng.randint(h * 2 // 3, h)
            draw.line([(x, y0), (x, y1)], fill=col, width=1)
    return img


def make_motherboard_pcb():
    S = 2048
    rng = random.Random(2026)

    # Rich matte charcoal-black 8-layer PCB solder mask
    img = Image.new("RGB", (S, S), (20, 21, 26))
    bump = Image.new("L", (S, S), 118)
    d = ImageDraw.Draw(img)
    bd = ImageDraw.Draw(bump)

    # Subtle woven FR-4 fiberglass micro-grid under solder mask
    for i in range(0, S, 8):
        shade = 23 if (i // 8) % 2 == 0 else 18
        d.line([(i, 0), (i, S)], fill=(shade, shade + 1, shade + 4), width=1)
        d.line([(0, i), (S, i)], fill=(shade, shade + 1, shade + 5), width=1)

    # Subtle architectural silkscreen geometric zones (dark slate satin sheen)
    d.polygon([(mb_px(-0.86, 0.92)), (mb_px(0.86, 0.92)), (mb_px(0.86, 0.45)), (mb_px(0.45, 0.92))], fill=(25, 26, 33))
    d.polygon([(mb_px(-0.86, -0.18)), (mb_px(-0.18, -0.18)), (mb_px(-0.86, -0.92))], fill=(25, 26, 33))
    d.line([mb_px(-0.82, 0.04), mb_px(0.48, 0.04)], fill=(38, 40, 50), width=3)
    d.line([mb_px(-0.82, -0.02), mb_px(-0.16, -0.02)], fill=(120, 102, 168), width=3)

    # Helper to route clean 45-degree chamfered PCB trace buses
    def draw_trace_bus(start_by, start_bz, end_by, end_bz, count=6, pitch=0.016,
                       color=(58, 52, 48), highlight=False, width=3):
        dx = end_by - start_by
        dz = end_bz - start_bz
        horiz_first = abs(dx) >= abs(dz)
        for i in range(count):
            off = (i - (count - 1) / 2.0) * pitch
            if horiz_first:
                p0 = (start_by, start_bz + off)
                p3 = (end_by, end_bz + off)
                mid_z = p3[1] - p0[1]
                diag = min(abs(dx) * 0.45, abs(mid_z))
                sx = 1 if dx >= 0 else -1
                p1 = (p0[0] + (abs(dx) - diag) * 0.45 * sx, p0[1])
                p2 = (p1[0] + diag * sx, p3[1])
            else:
                p0 = (start_by + off, start_bz)
                p3 = (end_by + off, end_bz)
                mid_x = p3[0] - p0[0]
                diag = min(abs(dz) * 0.45, abs(mid_x))
                sz = 1 if dz >= 0 else -1
                p1 = (p0[0], p0[1] + (abs(dz) - diag) * 0.45 * sz)
                p2 = (p3[0], p1[1] + diag * sz)
            pts = [mb_px(*p) for p in (p0, p1, p2, p3)]
            c = (96, 76, 56) if (highlight and i % 3 == 0) else color
            d.line(pts, fill=c, width=width, joint="curve")
            bd.line(pts, fill=165 if highlight else 146, width=width, joint="curve")

    # Realistic angled 45° differential pairs fanning from CPU socket (0.16, 0.46)
    # CPU -> DIMM memory channels (left)
    draw_trace_bus(-0.04, 0.56, -0.22, 0.62, count=9, pitch=0.014, color=(86, 72, 60), highlight=True, width=3)
    draw_trace_bus(-0.04, 0.36, -0.22, 0.30, count=9, pitch=0.014, color=(86, 72, 60), highlight=True, width=3)
    draw_trace_bus(-0.04, 0.46, -0.45, 0.46, count=6, pitch=0.015, color=(68, 60, 56), width=3)
    # CPU -> Primary PCIe 5.0 x16 (down)
    draw_trace_bus(0.08, 0.24, 0.08, -0.30, count=10, pitch=0.016, color=(92, 74, 58), highlight=True, width=3)
    draw_trace_bus(0.24, 0.24, 0.30, -0.30, count=8, pitch=0.016, color=(76, 64, 54), width=3)
    # CPU -> M.2 NVMe lane fan-out
    draw_trace_bus(0.14, 0.25, -0.02, -0.02, count=8, pitch=0.015, color=(74, 62, 54), width=3)
    # CPU -> Top & Rear VRM PWM control traces
    draw_trace_bus(0.32, 0.54, 0.48, 0.54, count=8, pitch=0.016, color=(78, 66, 56), width=3)
    draw_trace_bus(0.16, 0.64, 0.16, 0.72, count=6, pitch=0.016, color=(72, 62, 54), width=3)
    # Chipset -> SATA / 24-pin / PCIe_2 / F_PANEL
    draw_trace_bus(-0.46, -0.46, -0.76, -0.46, count=8, pitch=0.017, color=(76, 64, 56), width=3)
    draw_trace_bus(-0.30, -0.54, 0.10, -0.62, count=8, pitch=0.018, color=(74, 62, 54), width=3)
    draw_trace_bus(-0.52, -0.68, -0.52, -0.90, count=6, pitch=0.016, color=(70, 60, 54), width=3)
    # 24-pin ATX power distribution rails running up along front edge
    draw_trace_bus(-0.68, 0.18, -0.56, 0.62, count=6, pitch=0.018, color=(102, 82, 60), highlight=True, width=4)
    draw_trace_bus(-0.68, -0.10, -0.64, -0.42, count=5, pitch=0.017, color=(82, 68, 56), width=3)
    # Rear I/O USB/LAN traces
    draw_trace_bus(0.46, -0.34, 0.66, 0.18, count=7, pitch=0.018, color=(76, 64, 56), width=3)

    # Diagonal silkscreen copper accent lines under DIMMs & above PCIe
    d.line([mb_px(-0.82, 0.96), mb_px(-0.54, 0.96)], fill=(148, 130, 202), width=5)
    d.line([mb_px(0.56, -0.94), mb_px(0.80, -0.94)], fill=(148, 130, 202), width=5)

    # Realistic glowing-amber / dark-gold audio isolation trench (bottom-rear corner, +by, -bz)
    audio_pts = [mb_px(0.44, -1.00), mb_px(0.44, -0.48), mb_px(0.54, -0.38), mb_px(0.84, -0.38)]
    d.line(audio_pts, fill=(14, 12, 10), width=14, joint="curve")
    d.line(audio_pts, fill=(186, 132, 58), width=5, joint="curve")
    # 6 gold audio filter capacitor solder rings inside isolation zone
    for i in range(5):
        cx, cy = mb_px(0.70, -0.52 - i * 0.085)
        d.ellipse([cx - 18, cy - 18, cx + 18, cy + 18], fill=(166, 124, 52), outline=(42, 32, 18), width=3)
        d.ellipse([cx - 11, cy - 11, cx + 11, cy + 11], fill=(204, 162, 68))
        d.ellipse([cx - 6, cy - 6, cx + 6, cy + 6], fill=(140, 102, 42))
        bd.ellipse([cx - 18, cy - 18, cx + 18, cy + 18], fill=215)

    # Tiny gold test points & vias scattered neatly along trace buses
    for _ in range(280):
        vy = rng.uniform(-0.80, 0.78)
        vz = rng.uniform(-0.96, 0.96)
        # Skip socket cavity center
        if -0.04 < vy < 0.36 and 0.26 < vz < 0.66:
            continue
        px, py = mb_px(vy, vz)
        r = rng.choice([3, 4])
        d.ellipse([px - r, py - r, px + r, py + r], fill=(138, 114, 68))
        d.ellipse([px - 1, py - 1, px + 1, py + 1], fill=(14, 14, 18))

    # Structured SMD capacitor/resistor banks (organized real arrays, not confetti)
    def smd_bank(by0, bz0, count, step_by=0.0, step_bz=0.0, vertical=False):
        for k in range(count):
            cx, cy = mb_px(by0 + k * step_by, bz0 + k * step_bz)
            if not vertical:
                d.rectangle([cx - 8, cy - 4, cx + 8, cy + 4], fill=(165, 168, 176))
                d.rectangle([cx - 4, cy - 4, cx + 4, cy + 4], fill=(108, 72, 42))
                bd.rectangle([cx - 8, cy - 4, cx + 8, cy + 4], fill=200)
            else:
                d.rectangle([cx - 4, cy - 8, cx + 4, cy + 8], fill=(165, 168, 176))
                d.rectangle([cx - 4, cy - 4, cx + 4, cy + 4], fill=(108, 72, 42))
                bd.rectangle([cx - 4, cy - 8, cx + 4, cy + 8], fill=200)

    smd_bank(-0.08, 0.72, 8, step_by=0.032, vertical=True)
    smd_bank(-0.08, 0.20, 7, step_by=0.036, vertical=True)
    smd_bank(0.49, 0.24, 9, step_bz=0.055, vertical=False)
    smd_bank(-0.56, 0.14, 10, step_bz=0.062, vertical=False)
    smd_bank(-0.56, -0.22, 8, step_bz=0.032, vertical=False)
    smd_bank(-0.02, -0.26, 12, step_by=0.038, vertical=True)
    smd_bank(0.02, -0.45, 10, step_by=0.042, vertical=True)
    smd_bank(-0.18, -0.82, 4, step_by=0.038, vertical=True)
    smd_bank(-0.68, -0.88, 6, step_by=0.036, vertical=True)

    # Small silkscreen QFP / Super-IO / Audio Codec chips on exposed PCB areas
    def draw_ic(by, bz, w_px, h_px, label):
        cx, cy = mb_px(by, bz)
        for p in range(-w_px // 2 + 8, w_px // 2 - 4, 10):
            d.rectangle([cx + p, cy - h_px // 2 - 6, cx + p + 4, cy - h_px // 2], fill=(158, 162, 170))
            d.rectangle([cx + p, cy + h_px // 2, cx + p + 4, cy + h_px // 2 + 6], fill=(158, 162, 170))
        for p in range(-h_px // 2 + 8, h_px // 2 - 4, 10):
            d.rectangle([cx - w_px // 2 - 6, cy + p, cx - w_px // 2, cy + p + 4], fill=(158, 162, 170))
            d.rectangle([cx + w_px // 2, cy + p, cx + w_px // 2 + 6, cy + p + 4], fill=(158, 162, 170))
        d.rectangle([cx - w_px // 2, cy - h_px // 2, cx + w_px // 2, cy + h_px // 2],
                    fill=(18, 19, 23), outline=(58, 60, 70), width=2)
        bd.rectangle([cx - w_px // 2, cy - h_px // 2, cx + w_px // 2, cy + h_px // 2], fill=208)
        d.ellipse([cx - w_px // 2 + 6, cy - h_px // 2 + 6, cx - w_px // 2 + 12, cy - h_px // 2 + 12],
                  fill=(130, 134, 144))
        d.text((cx, cy), label, fill=(140, 144, 156), font=font(FONT_MONO_REG, 12), anchor="mm")

    draw_ic(0.56, -0.78, 72, 72, "ALC1220")
    draw_ic(0.60, -0.14, 62, 62, "IT8689")
    draw_ic(-0.62, -0.22, 48, 36, "ASM")
    draw_ic(-0.58, 0.80, 56, 36, "WINB")
    draw_ic(0.32, -0.68, 52, 52, "NCT")

    # 9 precision ATX brass/gold mounting holes with surrounding ground via rings
    for hy in (-0.78, -0.02, 0.78):
        for hz in (-0.94, 0.02, 0.94):
            cx, cy = mb_px(hy, hz)
            d.ellipse([cx - 32, cy - 32, cx + 32, cy + 32], fill=(38, 39, 46), outline=(146, 118, 62), width=3)
            d.ellipse([cx - 24, cy - 24, cx + 24, cy + 24], fill=(164, 132, 64))
            for a_i in range(8):
                ang = 2 * math.pi * a_i / 8
                vx = cx + math.cos(ang) * 28
                vy = cy + math.sin(ang) * 28
                d.ellipse([vx - 3, vy - 3, vx + 3, vy + 3], fill=(212, 182, 92))
            d.ellipse([cx - 14, cy - 14, cx + 14, cy + 14], fill=(10, 10, 14))
            bd.ellipse([cx - 24, cy - 24, cx + 24, cy + 24], fill=190)
            bd.ellipse([cx - 14, cy - 14, cx + 14, cy + 14], fill=40)

    # Crisp silkscreen outline boxes around headers & slots
    def silk_rect(by0, bz0, by1, bz1, col=(118, 122, 134), w=2):
        x0, y0 = mb_px(by0, bz1)
        x1, y1 = mb_px(by1, bz0)
        d.rectangle([min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1)], outline=col, width=w)

    silk_rect(-0.81, -0.03, -0.71, 0.47)  # 24-pin
    silk_rect(0.28, 0.84, 0.56, 0.93)    # 8-pin EPS
    silk_rect(-0.47, -0.01, -0.18, 0.93) # DIMMs

    # Crisp Silkscreen Typography (aligned cleanly to exposed spaces!)
    silk = (212, 215, 224)
    silk_dim = (158, 162, 176)
    silk_acc = (176, 158, 224)

    # Main board branding (clearly visible in lower middle below GPU AND near bottom edge!)
    d.text(mb_px(0.08, -0.82), "ISOBOX Q35 PRO", fill=silk, font=font(FONT_SANS_BOLD, 44), anchor="lm")
    d.text(mb_px(0.08, -0.89), "ATX · PCIe 5.0 · DDR5 · 2.5G LAN", fill=silk_dim, font=font(FONT_MONO_REG, 18), anchor="lm")
    d.rectangle([mb_px(0.04, -0.785)[0], mb_px(0.04, -0.785)[1], mb_px(0.06, -0.905)[0], mb_px(0.06, -0.905)[1]], fill=silk_acc)

    # Secondary brand tag visible when cooler/RAM removed (above DIMMs / socket)
    d.text(mb_px(-0.33, 0.955), "DDR5 BOOST", fill=silk, font=font(FONT_SANS_BOLD, 22), anchor="mm")
    d.text(mb_px(-0.33, -0.038), "A1  A2  B1  B2", fill=silk_dim, font=font(FONT_MONO_BOLD, 16), anchor="mm")
    d.text(mb_px(0.16, 0.16), "SOCKET AM5 · x86_64", fill=silk_dim, font=font(FONT_MONO_BOLD, 16), anchor="mm")
    d.text(mb_px(-0.18, 0.08), "M.2_1 GEN5 x4", fill=silk, font=font(FONT_MONO_BOLD, 18), anchor="lm")
    d.text(mb_px(-0.18, -0.22), "PCIe 5.0 x16", fill=silk, font=font(FONT_MONO_BOLD, 19), anchor="lm")
    d.text(mb_px(0.16, -0.52), "PCIEX16_2 · GEN4", fill=silk_dim, font=font(FONT_MONO_REG, 15), anchor="mm")
    d.text(mb_px(0.64, -0.44), "AUDIO BOOST", fill=(214, 172, 102), font=font(FONT_MONO_BOLD, 17), anchor="mm")
    d.text(mb_px(-0.66, 0.49), "ATX_24P", fill=silk_dim, font=font(FONT_MONO_BOLD, 15), anchor="mm")
    d.text(mb_px(0.42, 0.96), "CPU_PWR1", fill=silk_dim, font=font(FONT_MONO_BOLD, 14), anchor="mm")
    d.text(mb_px(-0.62, -0.34), "SATA 1–4", fill=silk_dim, font=font(FONT_MONO_BOLD, 15), anchor="mm")
    d.text(mb_px(-0.60, -0.94), "F_PANEL", fill=silk_dim, font=font(FONT_MONO_BOLD, 14), anchor="mm")
    d.text(mb_px(-0.14, -0.52), "CMOS", fill=silk_dim, font=font(FONT_MONO_BOLD, 14), anchor="mm")
    d.text(mb_px(-0.49, 0.72), "CPU_FAN", fill=silk_dim, font=font(FONT_MONO_REG, 13), anchor="rm")
    d.text(mb_px(-0.68, -0.78), "SYS_FAN", fill=silk_dim, font=font(FONT_MONO_REG, 13), anchor="mm")
    d.text(mb_px(0.66, -0.89), "JAUD1", fill=silk_dim, font=font(FONT_MONO_BOLD, 14), anchor="mm")
    d.text(mb_px(-0.74, 0.92), "REV 2.4", fill=silk_dim, font=font(FONT_MONO_REG, 14), anchor="lm")

    # Silkscreen corner debug LED labels near front-upper edge
    for li, lbl in enumerate(["CPU", "DRAM", "VGA", "BOOT"]):
        lx, ly = mb_px(-0.60, 0.62 + li * 0.045)
        d.rectangle([lx - 6, ly - 4, lx + 6, ly + 4], fill=(42, 44, 52), outline=(95, 98, 110), width=1)
        d.text((lx + 12, ly), lbl, fill=silk_dim, font=font(FONT_MONO_REG, 12), anchor="lm")

    bump = bump.filter(ImageFilter.GaussianBlur(radius=0.5))
    img.save(os.path.join(TEX_OUT, "mb_pcb.jpg"), quality=90, optimize=True)
    bump.save(os.path.join(TEX_OUT, "mb_bump.jpg"), quality=84, optimize=True)
    print(f"[Tex] Saved mb_pcb.jpg ({os.path.getsize(os.path.join(TEX_OUT, 'mb_pcb.jpg'))//1024} KB), mb_bump.jpg ({os.path.getsize(os.path.join(TEX_OUT, 'mb_bump.jpg'))//1024} KB)")


def make_gpu_backplate():
    W, H = 1024, 512
    img = brushed_noise_bg(W, H, (40, 42, 48), streak_amp=7, vertical=False, seed=11)
    d = ImageDraw.Draw(img)

    # Diagonal anodized two-tone split (Founders/ProArt inspired)
    d.polygon([(520, 0), (W, 0), (W, H), (440, H)], fill=(30, 32, 37))
    d.line([(520, 0), (440, H)], fill=(86, 90, 99), width=4)
    d.line([(534, 0), (454, H)], fill=(22, 23, 27), width=3)

    # Subtle outer chamfer border
    d.rectangle([14, 14, W - 14, H - 14], outline=(68, 72, 82), width=3)

    # Laser-etched horizontal accent bars
    d.rectangle([58, 108, 390, 116], fill=(168, 152, 212))
    d.rectangle([58, 386, 420, 390], fill=(92, 96, 108))

    # Crisp typography (left side = rear half of backplate)
    d.text((60, 212), "ISOBOX", fill=(214, 218, 226), font=font(FONT_DJ_BOLD, 66), anchor="lm")
    d.text((60, 286), "RTX", fill=(238, 240, 246), font=font(FONT_DJ_BOLD, 96), anchor="lm")
    d.text((284, 298), "SERIES", fill=(154, 158, 170), font=font(FONT_SANS_BOLD, 30), anchor="lm")
    d.text((60, 356), "FLOW-THROUGH  ·  VAPOR CHAMBER", fill=(142, 146, 158), font=font(FONT_MONO_BOLD, 18), anchor="lm")

    # Small technical marking bottom-left (clean margin from screw ring)
    d.text((60, 418), "IBX-RTX4080  //  PCIe 5.0 x16", fill=(124, 128, 140), font=font(FONT_MONO_REG, 16), anchor="lm")

    # Subtle geometric airflow hatching around right flow-through vent zone
    for i in range(18):
        x = 580 + i * 24
        d.line([(x, 86), (x - 36, 426)], fill=(48, 51, 58), width=4)
    # Dark recessed frame border for flow-through vent cutout
    d.rectangle([620, 92, 956, 420], fill=(16, 17, 21), outline=(74, 78, 88), width=4)
    for row in range(7):
        y = 114 + row * 44
        d.rounded_rectangle([644, y, 932, y + 20], radius=6, fill=(7, 8, 10), outline=(42, 44, 52), width=2)

    # Countersunk screw collar rings
    for sx in (52, 474, 600, 972):
        for sy in (48, H - 48):
            d.ellipse([sx - 15, sy - 15, sx + 15, sy + 15], fill=(24, 26, 30), outline=(88, 92, 102), width=3)

    img.save(os.path.join(CACHE_OUT, "gpu_backplate.png"), optimize=True)


def make_cooler_top():
    W, H = 1024, 512
    img = brushed_noise_bg(W, H, (28, 30, 35), streak_amp=6, vertical=False, seed=22)
    d = ImageDraw.Draw(img)

    # Machined chamfer perimeter groove
    d.rounded_rectangle([18, 18, W - 18, H - 18], radius=24, outline=(58, 62, 72), width=5)
    d.rounded_rectangle([30, 30, W - 30, H - 30], radius=18, outline=(18, 19, 23), width=3)

    # Subtle geometric diagonal machined fin accent motif in center
    for i in range(-4, 5):
        y = H // 2 + i * 26
        d.line([(240, y), (784, y)], fill=(36, 39, 46), width=2)

    # Dual slim brushed titanium framing strips separating heatpipe cap banks
    d.rectangle([40, 148, W - 40, 155], fill=(92, 96, 108))
    d.rectangle([40, H - 155, W - 40, H - 148], fill=(92, 96, 108))

    # Crisp centered minimalist badge (clean space between top & bottom 6-cap rows)
    d.rectangle([386, 212, 394, 300], fill=(162, 146, 212))
    d.text((414, 238), "ISOBOX", fill=(214, 218, 226), font=font(FONT_DJ_BOLD, 48), anchor="lm")
    d.text((414, 286), "D620  PRO  ·  DUAL TOWER", fill=(142, 146, 160), font=font(FONT_MONO_BOLD, 20), anchor="lm")

    # Subtle heatpipe cap socket recess rings matching exact Blender cap coords!
    # Blender cap coords on TopCap (size Y=0.48, Z=0.70):
    #   z_off in [-0.23, -0.14, -0.046, 0.046, 0.14, 0.23] -> mapped along W (u)
    #   y_off in [-0.125, +0.125] -> mapped along H (v)
    for z_off in (-0.23, -0.14, -0.046, 0.046, 0.14, 0.23):
        u = (z_off + 0.35) / 0.70
        cx = int(round(u * W))
        for y_off in (-0.125, 0.125):
            v = (0.24 - y_off) / 0.48
            cy = int(round(v * H))
            d.ellipse([cx - 42, cy - 42, cx + 42, cy + 42], fill=(18, 19, 23), outline=(72, 76, 86), width=4)

    img.save(os.path.join(CACHE_OUT, "cooler_top.png"), optimize=True)


def make_psu_label():
    W, H = 1024, 256
    img = brushed_noise_bg(W, H, (28, 30, 36), streak_amp=5, seed=33)
    d = ImageDraw.Draw(img)

    d.rectangle([6, 6, W - 6, H - 6], outline=(82, 86, 98), width=3)
    d.rectangle([0, 0, 16, H], fill=(198, 158, 72))  # 80+ Gold accent stripe

    d.text((40, 62), "ISOBOX PRIME", fill=(232, 234, 240), font=font(FONT_DJ_BOLD, 42), anchor="lm")
    d.text((40, 128), "850W", fill=(214, 174, 82), font=font(FONT_DJ_BOLD, 74), anchor="lm")
    d.text((284, 134), "FULLY\nMODULAR\nATX 3.0", fill=(154, 158, 170), font=font(FONT_MONO_BOLD, 16), anchor="lm")

    # 80+ GOLD badge
    d.rounded_rectangle([40, 182, 224, 232], radius=8, fill=(212, 170, 74))
    d.text((132, 207), "80+ GOLD", fill=(20, 18, 14), font=font(FONT_SANS_BOLD, 24), anchor="mm")

    # Voltage rail specification table
    tx = 420
    d.rectangle([tx, 26, 828, 226], fill=(20, 22, 27), outline=(74, 78, 90), width=2)
    cols = ["+3.3V", "+5V", "+12V", "-12V", "+5VSB"]
    vals = ["22A", "22A", "70.8A", "0.3A", "3.0A"]
    watts = ["120W", "120W", "850W", "3.6W", "15W"]
    cw = (828 - tx) / len(cols)
    d.rectangle([tx, 26, 828, 64], fill=(44, 47, 56))
    for i, c in enumerate(cols):
        cx = int(tx + i * cw + cw / 2)
        if i > 0:
            d.line([(int(tx + i * cw), 26), (int(tx + i * cw), 174)], fill=(58, 62, 72), width=2)
        d.text((cx, 45), c, fill=(224, 226, 234), font=font(FONT_MONO_BOLD, 17), anchor="mm")
        d.text((cx, 102), vals[i], fill=(198, 202, 212), font=font(FONT_MONO_BOLD, 18), anchor="mm")
        d.text((cx, 148), watts[i], fill=(154, 158, 170), font=font(FONT_MONO_REG, 15), anchor="mm")
    d.line([(tx, 174), (828, 174)], fill=(58, 62, 72), width=2)
    d.text((tx + 204, 200), "MAX TOTAL OUTPUT: 850W  ·  100-240VAC ~ 50/60Hz", fill=(176, 180, 192), font=font(FONT_MONO_REG, 13), anchor="mm")

    # Crisp barcode + safety marks on right
    bx = 852
    rng = random.Random(850)
    d.rectangle([bx - 8, 26, W - 22, 166], fill=(230, 232, 236))
    cur = bx + 4
    while cur < W - 36:
        bw = rng.choice([2, 3, 5])
        if rng.random() > 0.42:
            d.rectangle([cur, 38, cur + bw, 134], fill=(22, 24, 28))
        cur += bw + rng.choice([2, 3])
    d.text((bx + 68, 150), "IBX-850G-0241", fill=(28, 30, 36), font=font(FONT_MONO_BOLD, 13), anchor="mm")
    d.text((bx + 68, 200), "CE · FCC · RoHS", fill=(168, 172, 184), font=font(FONT_SANS_BOLD, 17), anchor="mm")

    img.save(os.path.join(CACHE_OUT, "psu_label.png"), optimize=True)


def make_nvme_label():
    W, H = 1024, 256
    img = brushed_noise_bg(W, H, (34, 36, 42), streak_amp=6, seed=44)
    d = ImageDraw.Draw(img)

    # Copper trim bars
    d.rectangle([0, 0, W, 16], fill=(196, 118, 68))
    d.rectangle([0, H - 16, W, H], fill=(196, 118, 68))
    d.polygon([(700, 16), (W, 16), (W, H - 16), (620, H - 16)], fill=(22, 24, 29))
    d.line([(700, 16), (620, H - 16)], fill=(196, 118, 68), width=4)

    d.text((48, 92), "ISOBOX PRO", fill=(228, 232, 240), font=font(FONT_DJ_BOLD, 56), anchor="lm")
    d.text((48, 168), "NVMe M.2 2280  ·  PCIe 4.0 x4", fill=(196, 140, 102), font=font(FONT_MONO_BOLD, 28), anchor="lm")
    d.text((845, 112), "2TB", fill=(238, 240, 246), font=font(FONT_DJ_BOLD, 72), anchor="mm")
    d.text((845, 176), "7400 MB/s", fill=(154, 158, 172), font=font(FONT_MONO_BOLD, 22), anchor="mm")

    img.save(os.path.join(CACHE_OUT, "nvme_label.png"), optimize=True)


def make_sata_label():
    W, H = 1024, 512
    img = brushed_noise_bg(W, H, (36, 38, 45), streak_amp=6, seed=55)
    d = ImageDraw.Draw(img)

    # Minimalist recessed chamfer rectangle & accent bar
    d.rounded_rectangle([24, 24, W - 24, H - 24], radius=24, outline=(78, 82, 94), width=4)
    d.rectangle([72, 134, 952, 146], fill=(142, 126, 198))
    d.rectangle([72, 134, 340, 146], fill=(220, 222, 230))

    d.text((76, 90), "ISOBOX", fill=(228, 230, 238), font=font(FONT_DJ_BOLD, 58), anchor="lm")
    d.text((342, 92), "EVO", fill=(176, 162, 224), font=font(FONT_SANS_BOLD, 54), anchor="lm")
    d.text((948, 92), "SATA 6Gb/s", fill=(148, 152, 166), font=font(FONT_MONO_BOLD, 26), anchor="rm")

    d.text((76, 286), "2TB", fill=(242, 244, 248), font=font(FONT_DJ_BOLD, 128), anchor="lm")
    d.text((400, 266), "SOLID STATE DRIVE", fill=(198, 202, 212), font=font(FONT_SANS_BOLD, 34), anchor="lm")
    d.text((400, 318), "2.5\" 7mm · V-NAND · 560 MB/s READ", fill=(140, 144, 158), font=font(FONT_MONO_REG, 22), anchor="lm")

    d.line([(72, 396), (952, 396)], fill=(66, 70, 82), width=2)
    d.text((76, 434), "MODEL: IBX-EVO-2T  ·  DC +5V 1.4A  ·  SN: 8842-091A", fill=(122, 126, 140), font=font(FONT_MONO_REG, 19), anchor="lm")
    d.text((948, 434), "CE  FC", fill=(148, 152, 166), font=font(FONT_SANS_BOLD, 22), anchor="rm")

    img.save(os.path.join(CACHE_OUT, "sata_label.png"), optimize=True)


def make_ram_label():
    W, H = 1024, 256
    img = brushed_noise_bg(W, H, (48, 52, 60), streak_amp=8, seed=66)
    d = ImageDraw.Draw(img)

    # Angular machined graphic bands
    d.polygon([(0, 0), (310, 0), (240, H), (0, H)], fill=(28, 30, 36))
    d.line([(310, 0), (240, H)], fill=(148, 132, 208), width=8)
    d.line([(326, 0), (256, H)], fill=(190, 194, 204), width=3)

    d.polygon([(W - 220, 0), (W, 0), (W, H), (W - 290, H)], fill=(30, 32, 38))
    d.rectangle([0, H - 14, W, H], fill=(128, 114, 186))

    d.text((130, 128), "IBX", fill=(230, 232, 240), font=font(FONT_DJ_BOLD, 54), anchor="mm")
    d.text((535, 108), "DDR5-6400", fill=(242, 244, 248), font=font(FONT_DJ_BOLD, 64), anchor="mm")
    d.text((535, 174), "CL32  ·  32GB KIT  ·  EXPO / XMP", fill=(182, 186, 198), font=font(FONT_MONO_BOLD, 22), anchor="mm")

    img.save(os.path.join(CACHE_OUT, "ram_label.png"), optimize=True)


def make_cpu_ihs():
    S = 1024
    rng = random.Random(77)
    # Realistic fine brushed & bead-blasted nickel IHS
    img = brushed_noise_bg(S, S, (186, 190, 196), streak_amp=7, vertical=False, seed=77)
    d = ImageDraw.Draw(img)
    for _ in range(9000):
        x = rng.randint(0, S - 1)
        y = rng.randint(0, S - 1)
        v = rng.randint(-12, 12)
        c = max(0, min(255, 188 + v))
        d.point((x, y), fill=(c, c + 1, min(255, c + 3)))

    # Subtle outer bevel darkening border
    d.rounded_rectangle([24, 24, S - 24, S - 24], radius=56, outline=(128, 132, 138), width=14)
    d.rounded_rectangle([42, 42, S - 42, S - 42], radius=44, outline=(212, 215, 222), width=5)

    etch = (52, 55, 62)
    etch_mid = (78, 82, 90)
    # Laser-etched ISOBOX processor typography
    d.text((S // 2, 286), "ISOBOX", fill=etch, font=font(FONT_DJ_BOLD, 128), anchor="mm")
    d.line([(208, 378), (816, 378)], fill=etch_mid, width=6)
    d.text((S // 2, 456), "x86_64  ·  64-BIT", fill=etch, font=font(FONT_MONO_BOLD, 56), anchor="mm")
    d.text((S // 2, 548), "PRO SERIES  ·  Q35", fill=etch_mid, font=font(FONT_SANS_BOLD, 42), anchor="mm")
    d.text((S // 2, 636), "4.8 GHz  ·  16C / 32T", fill=etch_mid, font=font(FONT_MONO_BOLD, 38), anchor="mm")
    d.text((S // 2, 728), "IBX-6400X   SN 2648A921", fill=(94, 98, 108), font=font(FONT_MONO_REG, 28), anchor="mm")

    # Small etched 2D data matrix square (bottom-right)
    mx, my, cell = 720, 790, 9
    mrng = random.Random(909)
    for r in range(10):
        for c in range(10):
            if r == 0 or c == 0 or mrng.random() > 0.45:
                d.rectangle([mx + c * cell, my + r * cell, mx + c * cell + cell - 1, my + r * cell + cell - 1], fill=etch_mid)

    # Crisp gold-tinted triangle alignment mark (pin-1 corner, bottom-left)
    d.polygon([(112, 896), (112, 808), (200, 896)], fill=(196, 152, 54), outline=(120, 88, 28), width=3)

    img.save(os.path.join(CACHE_OUT, "cpu_ihs.png"), optimize=True)


# Exact 65% mechanical keyboard layout shared conceptually with generate_workshop_models.py!
KEY_ROWS = [
    # (y_loc, list of (width_units, primary_legend, shift_legend, style))
    (0.28, [
        (1.0, "Esc", "", "accent"),
        (1.0, "1", "!", "alpha"), (1.0, "2", "@", "alpha"), (1.0, "3", "#", "alpha"),
        (1.0, "4", "$", "alpha"), (1.0, "5", "%", "alpha"), (1.0, "6", "^", "alpha"),
        (1.0, "7", "&", "alpha"), (1.0, "8", "*", "alpha"), (1.0, "9", "(", "alpha"),
        (1.0, "0", ")", "alpha"), (1.0, "-", "_", "alpha"), (1.0, "=", "+", "alpha"),
        (1.8, "Bksp", "", "mod"),
    ]),
    (0.14, [
        (1.4, "Tab", "", "mod"),
        (1.0, "Q", "", "alpha"), (1.0, "W", "", "alpha"), (1.0, "E", "", "alpha"),
        (1.0, "R", "", "alpha"), (1.0, "T", "", "alpha"), (1.0, "Y", "", "alpha"),
        (1.0, "U", "", "alpha"), (1.0, "I", "", "alpha"), (1.0, "O", "", "alpha"),
        (1.0, "P", "", "alpha"), (1.0, "[", "{", "alpha"), (1.0, "]", "}", "alpha"),
        (1.4, "\\", "|", "mod"),
    ]),
    (0.00, [
        (1.7, "Caps", "", "mod"),
        (1.0, "A", "", "alpha"), (1.0, "S", "", "alpha"), (1.0, "D", "", "alpha"),
        (1.0, "F", "", "alpha"), (1.0, "G", "", "alpha"), (1.0, "H", "", "alpha"),
        (1.0, "J", "", "alpha"), (1.0, "K", "", "alpha"), (1.0, "L", "", "alpha"),
        (1.0, ";", ":", "alpha"), (1.0, "'", "\"", "alpha"),
        (2.1, "Enter", "", "accent"),
        (1.0, "PgUp", "", "mod"),
    ]),
    (-0.14, [
        (2.1, "Shift", "", "mod"),
        (1.0, "Z", "", "alpha"), (1.0, "X", "", "alpha"), (1.0, "C", "", "alpha"),
        (1.0, "V", "", "alpha"), (1.0, "B", "", "alpha"), (1.0, "N", "", "alpha"),
        (1.0, "M", "", "alpha"), (1.0, ",", "<", "alpha"), (1.0, ".", ">", "alpha"),
        (1.0, "/", "?", "alpha"),
        (1.7, "Shift", "", "mod"),
        (1.0, "▲", "", "mod"),
        (1.0, "PgDn", "", "mod"),
    ]),
    (-0.28, [
        (1.25, "Ctrl", "", "mod"), (1.25, "Super", "", "mod"), (1.25, "Alt", "", "mod"),
        (6.05, "", "", "space"),
        (1.0, "Alt", "", "mod"), (1.0, "Fn", "", "mod"),
        (1.0, "◄", "", "mod"), (1.0, "▼", "", "mod"), (1.0, "►", "", "mod"),
        (1.0, "Del", "", "mod"),
    ]),
]


def make_keycap_atlas():
    """2048x1024 grid atlas: 5 rows x 14 cols = 70 cells with aspect-compensated crisp legends."""
    W, H = 2048, 1024
    COLS, ROWS = 14, 5
    cw = W / COLS
    ch = H / ROWS
    rng = random.Random(88)

    img = Image.new("RGB", (W, H), (24, 26, 33))
    d = ImageDraw.Draw(img)

    # Deep refined GMK-inspired colorway calibrated for ACESFilmic studio lighting
    palette = {
        "alpha": ((34, 36, 46), (228, 230, 238), (156, 160, 174)),
        "mod": ((20, 22, 29), (186, 180, 208), (132, 126, 154)),
        "accent": ((162, 56, 32), (250, 244, 238), (246, 220, 206)),
        "space": ((38, 40, 51), (228, 230, 238), (156, 160, 174)),
    }

    def draw_legend_compensated(x0, y0, x1, y1, bg, fg, sub, legend, shift_leg, style, wu):
        # Render into an aspect-correct square-pixel temp image, then squeeze X by (1/wu) so
        # UV mapping onto a wide (wu > 1) keycap restores 1:1 circular undistorted typography!
        tw = int(max(1, round((x1 - x0) * wu)))
        th = y1 - y0
        tmp = Image.new("RGBA", (tw, th), (0, 0, 0, 0))
        td = ImageDraw.Draw(tmp)
        cx, cy = tw // 2, th // 2
        if style == "space":
            td.rounded_rectangle([cx - 56, cy - 4, cx + 56, cy + 4], radius=4, fill=(142, 126, 198, 255))
        elif shift_leg:
            td.text((cx - 24, cy - 30), shift_leg, fill=sub + (255,), font=font(FONT_SANS_BOLD, 30), anchor="mm")
            td.text((cx - 10, cy + 28), legend, fill=fg + (255,), font=font(FONT_SANS_BOLD, 44), anchor="mm")
        elif len(legend) == 1:
            if legend in "▲▼◄►":
                td.text((cx, cy), legend, fill=fg + (255,), font=font(FONT_DJ_BOLD, 48), anchor="mm")
            else:
                td.text((cx - 16, cy - 16), legend, fill=fg + (255,), font=font(FONT_SANS_BOLD, 50), anchor="mm")
        else:
            sz = 28 if len(legend) >= 5 else 34
            td.text((cx, cy), legend, fill=fg + (255,), font=font(FONT_SANS_BOLD, sz), anchor="mm")
        if abs(wu - 1.0) > 0.05:
            tmp = tmp.resize((x1 - x0, th), Image.Resampling.LANCZOS)
        img.paste(tmp, (x0, y0), tmp)

    for r_idx, (_, keys) in enumerate(KEY_ROWS):
        for c_idx, (wu, legend, shift_leg, style) in enumerate(keys):
            x0 = int(round(c_idx * cw))
            y0 = int(round(r_idx * ch))
            x1 = int(round((c_idx + 1) * cw))
            y1 = int(round((r_idx + 1) * ch))
            bg, fg, sub = palette[style]
            d.rectangle([x0, y0, x1, y1], fill=bg)
            d.rounded_rectangle([x0 + 6, y0 + 6, x1 - 6, y1 - 6], radius=18,
                                fill=(min(255, bg[0] + 5), min(255, bg[1] + 5), min(255, bg[2] + 6)))
            for _ in range(90):
                px = rng.randint(x0 + 4, x1 - 4)
                py = rng.randint(y0 + 4, y1 - 4)
                delta = rng.randint(-5, 5)
                d.point((px, py), fill=(max(0, min(255, bg[0] + delta)), max(0, min(255, bg[1] + delta)), max(0, min(255, bg[2] + delta))))

            draw_legend_compensated(x0, y0, x1, y1, bg, fg, sub, legend, shift_leg, style, wu)

    img.save(os.path.join(CACHE_OUT, "keycap_atlas.png"), optimize=True)


if __name__ == "__main__":
    make_motherboard_pcb()
    make_gpu_backplate()
    make_cooler_top()
    make_psu_label()
    make_nvme_label()
    make_sata_label()
    make_ram_label()
    make_cpu_ihs()
    make_keycap_atlas()
    total = sum(os.path.getsize(os.path.join(CACHE_OUT, f)) for f in os.listdir(CACHE_OUT))
    print(f"[Tex] Generated 8 packed decal atlases in tex_cache/ ({total//1024} KB total)")
