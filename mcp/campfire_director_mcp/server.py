"""MCP server for Campfire Director: lets Claude, Gemini or any MCP client drive Minecraft.

Run:  campfire-director-mcp            (stdio transport)
No setup needed: the mod writes ~/.campfire-director/active.json while the game runs.
Env (optional): MC_GAME_DIR  game/instance folder, to pin one instance (reads config/campfire_director.json)
                DIRECTOR_TOKEN / DIRECTOR_PORT  connect with an explicit token and port
"""
from __future__ import annotations
import math

import json
import os
import re
import shutil
import socket
import statistics
import subprocess
import threading
import time
from pathlib import Path

try:  # MCP Python SDK 2.x
    from mcp.server.mcpserver import Image, MCPServer as _Server
    from mcp.server.mcpserver.exceptions import ToolError
except ImportError:  # 1.x
    from mcp.server.fastmcp import FastMCP as _Server, Image
    from mcp.server.fastmcp.exceptions import ToolError

mcp = _Server("campfire-director")


class Director:
    def __init__(self) -> None:
        self.sock: socket.socket | None = None
        self.file = None
        self.lock = threading.Lock()

    def _settings(self) -> tuple[int, str]:
        token, port = os.environ.get("DIRECTOR_TOKEN", ""), int(os.environ.get("DIRECTOR_PORT", "0") or 0)
        game = os.environ.get("MC_GAME_DIR")
        if game:
            cfg = Path(game).expanduser() / "config" / "campfire_director.json"
            if cfg.exists():
                data = json.loads(cfg.read_text())
                token = token or data.get("token", "")
                port = port or int(data.get("port", 25599))
        if not token and not game:
            active = Path.home() / ".campfire-director" / "active.json"
            if active.exists():
                data = json.loads(active.read_text())
                token = data.get("token", "")
                port = port or int(data.get("port", 25599))
        if not token:
            raise ToolError("Cannot find Minecraft: start the game with the Campfire Director mod installed. "
                            "(If it runs, set MC_GAME_DIR to the instance folder that contains config/.)")
        return port or 25599, token

    def _connect(self) -> None:
        port, token = self._settings()
        self.sock = socket.create_connection(("127.0.0.1", port), timeout=30)
        self.file = self.sock.makefile("rw", encoding="utf-8", newline="\n")
        reply = self._send(f"auth {token}")
        if not reply.startswith("OK"):
            self.close()
            raise ToolError(f"Campfire Director refused the token ({reply}). Restart the game, or check MC_GAME_DIR points at this instance.")

    def _send(self, line: str) -> str:
        self.file.write(line.replace("\n", " ") + "\n")
        self.file.flush()
        reply = self.file.readline()
        if not reply:
            raise ConnectionError("connection closed")
        return reply.strip()

    def close(self) -> None:
        try:
            if self.sock:
                self.sock.close()
        finally:
            self.sock, self.file = None, None

    def __call__(self, line: str) -> str:
        with self.lock:
            for attempt in (1, 2):
                try:
                    if self.sock is None:
                        self._connect()
                    return self._send(line)
                except socket.timeout:
                    # The game may still run the command, so never resend it.
                    self.close()
                    raise ToolError("Minecraft did not answer within 30 s (loading screen or paused?). "
                                    "Check status before retrying.")
                except (OSError, ConnectionError) as e:
                    # A stale connection (game restarted) fails before the command is read: safe to retry once.
                    self.close()
                    if attempt == 2:
                        raise ToolError(f"Cannot reach Minecraft with Campfire Director on localhost: {e}. "
                                        "Is the game running with the mod?")
        raise AssertionError


d = Director()


def ok(reply: str) -> str:
    if reply.startswith("ERR"):
        raise ToolError(reply[4:])
    return reply[3:] if reply.startswith("OK ") else reply


def num(v: float) -> str:
    """A number for the protocol, without float noise."""
    return format(float(v), ".12g")


def kf(points: list[list[float]]) -> str:
    return " ".join(",".join(format(float(v), ".12g") for v in p) for p in points)


# ---------------------------------------------------------------- basics

@mcp.tool()
def status() -> dict:
    """Game state: screen, fps, player position/rotation, dimension, time, camera mode, server mspt."""
    return json.loads(ok(d("status")))


@mcp.tool()
def director(command: str) -> str:
    """Send a raw Campfire Director command line (see 'help'). Escape hatch for anything not wrapped."""
    return ok(d(command))


@mcp.tool()
def minecraft_command(command: str) -> str:
    """Run a Minecraft chat command as the player, e.g. 'time set noon' or 'tp @s 0 100 0'. Needs cheats on."""
    ok(d("cmd " + command))
    time.sleep(0.4)
    return ok(d("chatlog")) or "sent"


@mcp.tool()
def chat_log() -> str:
    """Return and clear recent chat/system messages (command feedback appears here)."""
    return ok(d("chatlog"))


@mcp.tool()
def list_worlds() -> list[str]:
    """Folder names of saved worlds."""
    return ok(d("levels")).split()


@mcp.tool()
def open_world(name: str, wait_seconds: int = 180) -> dict:
    """Open a saved world by folder name and wait until the player is in it."""
    ok(d("openworld " + name))
    return _wait_in_world(wait_seconds)


@mcp.tool()
def new_world(name: str, seed: str = "", wait_seconds: int = 300) -> dict:
    """Create a creative/peaceful world with cheats on (must be on the title screen) and wait for it to load."""
    ok(d(f"newworld {name} {seed}".strip()))
    return _wait_in_world(wait_seconds)


def _wait_in_world(limit: int) -> dict:
    end = time.time() + limit
    while time.time() < end:
        time.sleep(3)
        try:
            s = json.loads(ok(d("status")))
            if s.get("inWorld") and s.get("screen") == "none":
                return s
        except RuntimeError:
            pass
    raise RuntimeError("world did not finish loading in time")


# ---------------------------------------------------------------- camera

@mcp.tool()
def camera_path(keyframes: list[list[float]], seconds: float, ease: bool = True, loop: bool = False,
                look_at: list[float] | None = None) -> str:
    """Fly a free camera through keyframes [[x,y,z,yaw,pitch], ...] (Catmull-Rom spline).
    If look_at=[x,y,z] is given, the camera always aims at that point and yaw/pitch are ignored."""
    if look_at:
        return ok(d(f"pathlook {seconds} {int(ease)} {kf([look_at])} {kf(keyframes)}"))
    return ok(d(f"{'pathloop' if loop else 'path'} {seconds} {int(ease)} {kf(keyframes)}"))


@mcp.tool()
def camera_orbit(center: list[float], radius: float, height: float, seconds: float,
                 start_deg: float = 0, end_deg: float = 360, ease: bool = False) -> str:
    """Orbit the camera around center=[x,y,z] at a radius and height above it."""
    x, y, z = center
    return ok(d(f"orbit {x} {y} {z} {radius} {height} {seconds} {start_deg} {end_deg} {int(ease)}"))


@mcp.tool()
def camera_fixed(x: float, y: float, z: float, yaw: float, pitch: float) -> str:
    """Hold the camera still at a position and rotation."""
    return ok(d(f"fixed {x},{y},{z},{yaw},{pitch}"))


@mcp.tool()
def camera_follow(right: float = 1.5, up: float = 1.8, forward: float = -4, look_up: float = 1.4, look_ahead: float = 3) -> str:
    """Chase camera relative to the player (offsets in blocks, player's frame)."""
    return ok(d(f"follow {right} {up} {forward} {look_up} {look_ahead}"))


@mcp.tool()
def camera_off() -> str:
    """Return the camera to the player."""
    return ok(d("camoff"))


@mcp.tool()
def wait_camera(timeout: float = 120) -> str:
    """Block until the current camera path/orbit finishes."""
    end = time.time() + timeout
    while time.time() < end:
        if ok(d("camdone")).startswith("done"):
            return "done"
        time.sleep(0.5)
    return "timeout"


@mcp.tool()
def shot_template(name: str, seconds: float = 10, scale: float = 1.0, action: str = "load") -> str:
    """Build a ready-made cinematic move around the block the player looks at (or the player when looking
    at the sky). name: drone (rise and pull back), pushin (slow approach), flyby (sweep past), crane (lift up),
    dolly (Vertigo zoom), orbit (circle once), topdown (drop from above). scale: 1 frames a house or a player,
    3 a big build. action: load (just build it, edit with shot_keyframe), play, or record (MP4)."""
    if action not in ("load", "play", "record"):
        raise ToolError("action must be load, play or record")
    extra = "" if action == "load" else f" {action}"
    return ok(d(f"template {name} {num(seconds)} {num(scale)}{extra}"))


@mcp.tool()
def shot_keyframe(action: str, index: int = -1, at_seconds: float = -1, fov: float = -1, roll: float | None = None,
                  ease: str = "", time: float = -1, x: float | None = None, y: float | None = None, z: float | None = None,
                  yaw: float | None = None, pitch: float | None = None) -> str:
    """Edit the current shot (the one the J panel and timeline show).
    action: list (show keys) | add (a key at x, y, z [yaw, pitch] when given, else from the current camera;
    at at_seconds, or after the last key) |
    set (change key `index`: fov in degrees, 0 = normal; roll = tilt in degrees; ease = linear|smooth|in|out;
    time = new time in seconds) | delete (key `index`) | clear."""
    if action == "list":
        return ok(d("kf list"))
    if action == "add":
        if x is not None and y is not None and z is not None:
            parts = [num(x), num(y), num(z)]
            if yaw is not None or pitch is not None or at_seconds >= 0:
                parts += [num(yaw) if yaw is not None else "_", num(pitch) if pitch is not None else "_"]
            if at_seconds >= 0:
                parts.append(num(at_seconds))
            return ok(d("kf add " + " ".join(parts)))
        return ok(d(f"kf at {num(at_seconds)}" if at_seconds >= 0 else "point add"))
    if action == "delete":
        return ok(d(f"kf del {index}"))
    if action == "clear":
        return ok(d("point clear"))
    if action == "set":
        parts = []
        if fov >= 0: parts.append(f"fov={num(fov)}")
        if roll is not None: parts.append(f"roll={num(roll)}")
        if ease: parts.append(f"ease={ease}")
        if time >= 0: parts.append(f"t={num(time)}")
        for name, v in (("x", x), ("y", y), ("z", z), ("yaw", yaw), ("pitch", pitch)):
            if v is not None: parts.append(f"{name}={num(v)}")
        if not parts:
            raise ToolError("set needs at least one of fov, roll, ease, time, x, y, z, yaw, pitch")
        return ok(d(f"kf set {index} " + " ".join(parts)))
    raise ToolError("action must be list, add, set, delete or clear")


@mcp.tool()
def shot_settings(look_at: str = "", shake: float = -1, ease_ends: int = -1, length_seconds: float = -1,
                  path_preview: int = -1, path_in_video: int = -1) -> str:
    """Shot-wide settings. look_at: none | me (the player) | here (the block you look at) | a player name |
    "x,y,z". shake: handheld wobble 0..1. ease_ends: 1 to start and end gently, 0 for constant speed.
    length_seconds: stretch or squeeze the whole shot to this length. path_preview: 1/0 shows or hides the
    cyan path line in the world. path_in_video: 1 keeps that line visible in recordings (off by default)."""
    out = ""
    if path_preview in (0, 1): out = ok(d(f"point preview {path_preview}"))
    if path_in_video in (0, 1): out = ok(d(f"point invideo {path_in_video}"))
    if look_at: out = ok(d(f"shotcfg lookat {look_at}"))
    if shake >= 0: out = ok(d(f"shotcfg shake {num(shake)}"))
    if ease_ends in (0, 1): out = ok(d(f"shotcfg smooth {ease_ends}"))
    if length_seconds > 0: out = ok(d(f"shotcfg length {num(length_seconds)}"))
    return out or ok(d("kf list"))


@mcp.tool()
def shot_run(action: str = "play", name: str = "") -> str:
    """Play, record, save or load the current shot. action: play | record (MP4 in director/recordings) |
    save (to director/shots/<name>.json) | load <name> | list (saved shots) | stop."""
    if action in ("play", "record", "list", "stop"):
        return ok(d(f"shot {action}"))
    if action in ("save", "load"):
        if not name and action == "load":
            raise ToolError("load needs a name; see shot_run(action='list')")
        return ok(d(f"shot {action} {name}".strip()))
    raise ToolError("action must be play, record, save, load, list or stop")


@mcp.tool()
def clean_view(hide_hud: bool = True, hide_chat: bool = True) -> str:
    """Hide the HUD and chat/toasts for clean shots."""
    ok(d(f"hud {0 if hide_hud else 1}"))
    return ok(d(f"nochat {1 if hide_chat else 0}"))


# ---------------------------------------------------------------- capture

@mcp.tool()
def screenshot(name: str = "") -> Image:
    """Take a screenshot and return it as an image (also saved in the game's screenshots folder)."""
    path = Path(ok(d("screenshot " + name if name else "screenshot")))
    for _ in range(40):
        if path.exists() and path.stat().st_size > 0:
            time.sleep(0.2)
            return Image(path=str(path))
        time.sleep(0.25)
    raise RuntimeError(f"screenshot not written: {path}")


@mcp.tool()
def record_start(name: str, fps: int = 60) -> str:
    """Start recording the game view to <game>/director/recordings/<name>.mp4 (needs ffmpeg)."""
    return ok(d(f"rec start {name} {fps}"))


@mcp.tool()
def record_stop() -> str:
    """Stop recording; the file finishes writing in the background."""
    return ok(d("rec stop"))


@mcp.tool()
def perform(timeline: dict) -> str:
    """Play a scripted, human-looking performance. Timeline JSON:
    {"duration":12, "humanize":1,
     "look":[[t,yaw,pitch] or [t,"at",x,y,z], ...],
     "keys":[[t,"forward",1],[t,"forward",0],[t,"attack","click"]],
     "cmds":[[t,"cmd time set 1000"], ...]}   (cmds are director command lines)"""
    return ok(d("perform " + json.dumps(timeline, separators=(",", ":"))))


@mcp.tool()
def set_render(shaders: bool | None = None, distant_horizons: bool | None = None, shaderpack: str = "") -> str:
    """Toggle Iris shaders, Distant Horizons rendering, or switch shader pack (when those mods are installed)."""
    out = []
    if shaderpack:
        out.append(ok(d("shaderpack " + shaderpack)))
    if shaders is not None:
        out.append(ok(d(f"shaders {int(shaders)}")))
    if distant_horizons is not None:
        out.append(ok(d(f"dh {int(distant_horizons)}")))
    return " ".join(out) or "nothing changed"


# ---------------------------------------------------------------- benchmark

def _macmon(samples: list, stop: threading.Event) -> None:
    exe = shutil.which("macmon")
    if not exe:
        return
    p = subprocess.Popen([exe, "pipe", "-i", "1000"], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True)
    try:
        for line in p.stdout:
            if stop.is_set():
                break
            try:
                samples.append(json.loads(line))
            except ValueError:
                pass
    finally:
        p.kill()


@mcp.tool()
def benchmark(seconds: int = 60, speed: float = 24, bots: int = 0, start_z: int | None = None,
              look_around: bool = False, ground: bool = False) -> dict:
    """Fly the player in spectator mode in a straight line (speed blocks/s; 24 = elytra, 2 = walking,
    0 = standing) and measure fps, server mspt and, on Apple Silicon with `macmon` installed,
    CPU/GPU temperature, power and fan speed. ground=True follows the terrain 2 blocks above the surface (like walking or riding) instead of flying at
    y=160. look_around=True sweeps the view left/right and up/down like a
    player looking around (more terrain to draw). bots>0 spawns Carpet fake players exploring nearby
    (needs the Carpet mod). Use a fresh start_z for 'new terrain', the same one for 'pre-generated'."""
    import random
    z = start_z if start_z is not None else random.randrange(20000, 200000, 1000) * random.choice((1, -1))
    ok(d("awake 1"))  # keep running while the window is in the background
    for c in ("gamemode spectator", "time set 6000", "weather clear", f"tp @s 0 160 {z} -90 10"):
        ok(d("cmd " + c))
    d("cmd gamerule doDaylightCycle false")  # renamed in 26.x; best effort
    for i in range(bots):
        ok(d(f"cmd player bench{i} spawn at 0 140 {z + 150 * (i + 1)} facing 0 0 in minecraft:overworld in spectator"))
    time.sleep(15)
    samples, stop = [], threading.Event()
    threading.Thread(target=_macmon, args=(samples, stop), daemon=True).start()
    fps, mspt, x, t0, paused = [], [], 0.0, time.time(), 0
    while time.time() - t0 < seconds:
        x += speed
        el = time.time() - t0
        yaw = -90 + (70 * math.sin(el * 0.9) if look_around else 0)
        pitch = 10 + (18 * math.sin(el * 0.55) if look_around else 0)
        if ground:
            ok(d(f"cmd execute positioned {x:.1f} 0 {z} positioned over motion_blocking_no_leaves run tp @s ~ ~2 ~ {yaw:.1f} {pitch:.1f}"))
        else:
            ok(d(f"cmd tp @s {x:.1f} 160 {z} {yaw:.1f} {pitch:.1f}"))
        for i in range(bots):
            if ground:  # bots move with the player on the surface, a few blocks to the side
                ok(d(f"cmd execute positioned {x:.1f} 0 {z + 6 * (i + 1)} positioned over motion_blocking_no_leaves run tp bench{i} ~ ~ ~"))
            else:
                ok(d(f"cmd tp bench{i} {x:.1f} 140 {z + 150 * (i + 1)}"))
        s = json.loads(ok(d("status")))
        if s.get("screen") != "none":
            ok(d("esc"))
            paused += 1
        else:
            fps.append(s["fps"])
            if "mspt" in s:
                mspt.append(s["mspt"])
        time.sleep(max(0.0, 1 - (time.time() - t0) % 1))
    stop.set()
    d("awake 0")
    for i in range(bots):
        d(f"cmd player bench{i} kill")
    fs = sorted(fps)

    def avg(f):
        v = [f(m) for m in samples if f(m) is not None]
        return round(statistics.mean(v), 1) if v else None

    return {
        "seconds": seconds, "speed": speed, "bots": bots, "start_z": z, "paused_seconds": paused,
        "fps_avg": round(statistics.mean(fps), 1) if fps else None,
        "fps_low5": fs[len(fs) // 20] if fs else None, "fps_min": fs[0] if fs else None,
        "mspt_avg": round(statistics.mean(mspt), 1) if mspt else None,
        "mspt_max": round(max(mspt), 1) if mspt else None,
        "cpu_temp_c": avg(lambda m: m.get("temp", {}).get("cpu_temp_avg")),
        "gpu_temp_c": avg(lambda m: m.get("temp", {}).get("gpu_temp_avg")),
        "power_w": avg(lambda m: m.get("all_power")),
        "fan_rpm_max": max((max(f["rpm"] for f in m["fans"]) for m in samples if m.get("fans")), default=None),
        "hardware_metrics": "macmon" if samples else "unavailable (install macmon on Apple Silicon)",
    }


def main() -> None:
    mcp.run()


if __name__ == "__main__":
    main()
