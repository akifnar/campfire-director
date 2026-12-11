"""README hero: an AI chat on the left drives real Minecraft footage on the right.
usage: make_demo.py <footage.mp4> <ui_font.ttf> <mono_font.ttf> <out.webp>"""
import os, subprocess, sys, tempfile
from PIL import Image, ImageDraw, ImageFont

CLIP, UI, MONO, OUT = sys.argv[1:5]
W, H, FPS, SECS = 1200, 560, 12, 11
BG, PANEL, BUBBLE_U, BUBBLE_A = (13, 15, 21), (24, 27, 36), (47, 111, 235), (36, 40, 52)
TEXT, DIM, OK, CHIP = (236, 238, 244), (140, 146, 162), (88, 214, 141), (30, 34, 45)

ui = ImageFont.truetype(UI, 19)
ui_small = ImageFont.truetype(UI, 15)
ui_bold = ImageFont.truetype(UI, 17)
mono = ImageFont.truetype(MONO, 15)

PROMPT = "Fly the camera down the valley to the village, then record it."
REPLY = "On it. Setting up the shot:"
TOOLS = [("open_world", "\"Valley\""), ("clean_view", "hide HUD + chat"),
         ("camera_path", "4 keyframes, 12 s"), ("record_start", "\"village\"")]
DONE = "Recording: director/recordings/village.mp4"

T_TYPE_END, T_SEND, T_REPLY = 2.2, 2.4, 3.0
T_TOOLS = [3.5, 4.1, 4.7, 5.3]
T_PLAY, T_DONE = 5.6, 8.0

# footage frames
tmp = tempfile.mkdtemp()
VW, VH = 720, 405
subprocess.run(["ffmpeg", "-loglevel", "error", "-ss", "1", "-t", str(SECS - T_PLAY + 0.5), "-i", CLIP,
                "-vf", f"fps={FPS},scale={VW}:{VH}:force_original_aspect_ratio=increase,crop={VW}:{VH}",
                f"{tmp}/f%03d.png"], check=True)
clip = [Image.open(f"{tmp}/{n}").convert("RGB") for n in sorted(os.listdir(tmp))]


def wrap(d, text, font, width):
    words, lines, cur = text.split(), [], ""
    for w in words:
        t = (cur + " " + w).strip()
        if d.textlength(t, font=font) > width and cur:
            lines.append(cur); cur = w
        else:
            cur = t
    return lines + [cur]


def rounded_mask(size, r):
    m = Image.new("L", size, 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, size[0] - 1, size[1] - 1), r, fill=255)
    return m


def frame(t):
    img = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(img)
    # ---------------- chat panel
    px0, py0, px1, py1 = 24, 24, 432, H - 24
    d.rounded_rectangle((px0, py0, px1, py1), 18, fill=PANEL)
    d.ellipse((px0 + 18, py0 + 18, px0 + 30, py0 + 30), fill=OK)
    d.text((px0 + 40, py0 + 14), "AI assistant", font=ui_bold, fill=TEXT)
    d.text((px0 + 40, py0 + 34), "connected to Minecraft via MCP", font=ui_small, fill=DIM)
    d.line((px0 + 16, py0 + 62, px1 - 16, py0 + 62), fill=(40, 44, 58))
    y = py0 + 80
    if t >= T_SEND:  # user bubble
        lines = wrap(d, PROMPT, ui, 290)
        bh = 16 + 26 * len(lines)
        d.rounded_rectangle((px1 - 18 - 316, y, px1 - 18, y + bh), 14, fill=BUBBLE_U)
        for i, ln in enumerate(lines):
            d.text((px1 - 18 - 302, y + 8 + 26 * i), ln, font=ui, fill=(255, 255, 255))
        y += bh + 16
    if t >= T_REPLY:  # assistant reply + tool calls
        d.rounded_rectangle((px0 + 18, y, px0 + 18 + 280, y + 40), 14, fill=BUBBLE_A)
        d.text((px0 + 32, y + 9), REPLY, font=ui, fill=TEXT)
        y += 54
        for (name, arg), t0 in zip(TOOLS, T_TOOLS):
            if t < t0:
                break
            done = t >= t0 + 0.45
            d.rounded_rectangle((px0 + 18, y, px1 - 18, y + 34), 10, fill=CHIP, outline=(48, 54, 70))
            if done:
                d.line((px0 + 30, y + 17, px0 + 35, y + 22, px0 + 44, y + 11), fill=OK, width=3)
            else:  # little spinner
                a = int(t * 720) % 360
                d.arc((px0 + 28, y + 8, px0 + 46, y + 26), a, a + 270, fill=DIM, width=3)
            d.text((px0 + 56, y + 8), name, font=mono, fill=TEXT)
            d.text((px0 + 56 + d.textlength(name, font=mono) + 10, y + 8), arg, font=mono, fill=DIM)
            y += 42
        if t >= T_DONE:
            y += 6
            lines = wrap(d, DONE, ui_small, 340)
            for i, ln in enumerate(lines):
                d.text((px0 + 20, y + 20 * i), ln, font=ui_small, fill=OK)
    # input box with typing
    d.rounded_rectangle((px0 + 16, py1 - 58, px1 - 16, py1 - 16), 12, fill=(18, 20, 28), outline=(48, 54, 70))
    if t < T_SEND:
        n = int(len(PROMPT) * min(1, t / T_TYPE_END))
        shown = PROMPT[:n]
        while d.textlength(shown, font=ui) > 330:
            shown = shown[1:]
        d.text((px0 + 30, py1 - 48), shown, font=ui, fill=TEXT)
        if int(t * 3) % 2 == 0:
            cx = px0 + 30 + d.textlength(shown, font=ui) + 2
            d.line((cx, py1 - 48, cx, py1 - 26), fill=TEXT, width=2)
    else:
        d.text((px0 + 30, py1 - 48), "Ask anything...", font=ui, fill=(90, 96, 112))
    # ---------------- game view
    vx, vy = 456, (H - VH) // 2 + 14
    d.text((vx, vy - 30), "Minecraft", font=ui_bold, fill=TEXT)
    k = int((t - T_PLAY) * FPS)
    if t < T_PLAY:
        shot = clip[0].point(lambda v: int(v * 0.35))
        sd = ImageDraw.Draw(shot)
        msg = "waiting for a shot..."
        sd.text(((VW - sd.textlength(msg, font=ui)) / 2, VH / 2 - 10), msg, font=ui, fill=DIM)
    else:
        shot = clip[min(k, len(clip) - 1)].copy()
        sd = ImageDraw.Draw(shot)
        pill = f"recording  0:{min(59, int(t - T_PLAY)):02d}"
        pw = sd.textlength(pill, font=ui_small) + 26
        sd.rounded_rectangle((14, 14, 14 + pw, 42), 12, fill=(14, 16, 22))
        sd.rectangle((24, 24, 31, 31), fill=(240, 240, 240))
        sd.text((38, 19), pill, font=ui_small, fill=TEXT)
    img.paste(shot, (vx, vy), rounded_mask(shot.size, 16))
    return img


frames = [frame(i / FPS) for i in range(SECS * FPS)]
frames[0].save(OUT, save_all=True, append_images=frames[1:], duration=int(1000 / FPS), loop=0, quality=70, method=6)
frames[int(7 * FPS)].save(OUT.rsplit(".", 1)[0] + ".png")
print(len(frames), "frames")
