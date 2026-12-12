<p align="center">
  <img src="art/demo.webp" alt="An AI chat asks for a drone shot down a valley to a village; the tool calls run and the Minecraft view starts filming" width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-26.2--26.4-62B47A?style=flat-square" alt="Minecraft 26.2-26.4">
  <img src="https://img.shields.io/badge/loader-Fabric-DBD0B4?style=flat-square" alt="Fabric">
  <img src="https://img.shields.io/badge/Java-25-E76F00?style=flat-square" alt="Java 25">
  <img src="https://img.shields.io/badge/MCP-ready-7C83FD?style=flat-square" alt="MCP ready">
  <img src="https://img.shields.io/badge/license-MIT-F0A050?style=flat-square" alt="MIT license">
</p>

<p align="center"><b>Tell your AI "fly the camera down the valley to the village and record it", and Minecraft does it.</b></p>

**Campfire Director** is a client-side Fabric mod plus a small MCP server. Together they let an AI assistant (Claude, Gemini, Cursor or any other MCP client), or your own scripts, **film, screenshot and benchmark Minecraft for you**.

| 🎥 Film | 🎬 Direct | 📊 Measure |
|---|---|---|
| Spline camera paths, orbits, fixed shots and a chase cam | Scripted, human-looking player performances on a timeline | fps, 5% lows and server tick time |
| MP4 recording through ffmpeg | Open or create worlds, run commands, hide the HUD | CPU/GPU temperature, power and fan speed on Apple Silicon |
| Screenshots sent straight back to the AI | Toggle Iris shaders and Distant Horizons | Repeatable flights through fresh or pre-generated terrain, optionally with bot players |

## Download

| Your Minecraft version | Get it |
|---|---|
| **26.2, 26.3, 26.4** | [Latest 26.x release](https://github.com/akifnar/campfire-director/releases?q=mc26) · [Modrinth](https://modrinth.com/mod/campfire-director) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/campfire-director) |
| **1.21.1** | [Latest 1.21.1 release](https://github.com/akifnar/campfire-director/releases?q=1.21.1) · [Modrinth](https://modrinth.com/mod/campfire-director) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/campfire-director) |

Modrinth and CurseForge pick the right file for your version automatically. On GitHub, pick the release whose title matches your Minecraft version.

## Quick start

1. **Install the mod.** Put the jar in your `mods` folder next to Fabric API and start Minecraft. A short guide appears in chat the first time.
2. **Press `J` in a world.** Pick a template (Drone reveal, Dolly zoom, Orbit, …) or fly around and press `K` to drop camera keys.
3. **Press `H` to play, `Y` to record.** The MP4 lands in `<instance>/director/recordings`.
4. **Optional: let your AI direct.** Run `pipx install "git+https://github.com/akifnar/campfire-director#subdirectory=mcp"`, then `claude mcp add minecraft -- campfire-director-mcp`. No paths to configure; the panel has a button that copies this for you.

## New in 2.0

<p align="center"><img src="art/preview-2.0.webp" alt="The J panel with tabs, the slim timeline with a key card, and a drone reveal over a village" width="100%"></p>

- **Cinematic keys:** every key has its own time, zoom (field of view), tilt (roll) and speed curve. Shots can look at a point or at you, and get a gentle handheld shake.
- **Seven templates:** Drone reveal, Push in, Flyby, Crane up, Dolly zoom (the Vertigo effect), Orbit and Top down. They frame the block you look at and keep the camera out of the terrain.
- **Timeline:** a slim Replay-style strip with a time ruler. Click to preview any moment, drag keys to retime them, and click a key for a small card with zoom, tilt, speed and exact coordinates.
- **The path in the world:** a thin line with a box on every key, hidden in recordings unless you want it there.
- **A cleaner panel:** tabs for Shot, Templates, Recording and Settings, with help text for every row.
- **Hotkeys:** all of these can be changed in Controls.

| Key | Action |
|---|---|
| `J` | Camera panel |
| `K` | Set a camera key here (at the timeline playhead) |
| `H` | Play / stop the shot |
| `Y` | Record / stop |
| `U` | Timeline |

- **Saved shots:** shots are saved as JSON in `director/shots` and can be reloaded and reused.
- **Run in background:** a setting that keeps the game running when you click into another window.

## Shot with Campfire Director

<p align="center"><img src="art/shot-endcity.webp" alt="Orbit around an End City tower, filmed with Campfire Director" width="100%"></p>

The gameplay clips on the **[Campfire Chronicles](https://modrinth.com/modpack/campfire-chronicles)** modpack page were filmed with this mod, and an early version of the `benchmark` tool was used to tune that pack for Macs.

## How it fits together

```
Your AI client ──MCP (stdio)──► campfire-director-mcp ──127.0.0.1 + token──► Minecraft with the Campfire Director mod
```

- **The mod** listens on `127.0.0.1` and accepts only clients that know the random token in `config/campfire_director.json`.
- **The MCP server** is a small Python program that your AI client starts. It turns tool calls into mod commands.

## Requirements

| | |
|---|---|
| **Minecraft** | 26.2, 26.3 or 26.4 with Fabric Loader 0.16+ and Fabric API (for 1.21.1, use the main branch) |
| **Java** | 25 (the version Minecraft 26.x already uses) |
| **Python** | 3.10+ for the MCP server |
| **Optional** | [ffmpeg](https://ffmpeg.org/) for recording, [macmon](https://github.com/vladkens/macmon) for Apple Silicon metrics, [Carpet](https://modrinth.com/mod/carpet) for bot players in benchmarks, Iris and Distant Horizons for the render toggles |

## 1. Install the mod

Download `campfire-director-<version>.jar` from [Releases](https://github.com/akifnar/campfire-director/releases), drop it into your instance's `mods` folder and start the game once. That creates `config/campfire_director.json`:

```json
{ "enabled": true, "port": 25599, "token": "<random>", "ffmpeg": "", "encoder": "" }
```

- **`ffmpeg`:** Leave it empty to use the one on your PATH, or set a full path.
- **`encoder`:** Defaults to `h264_videotoolbox` on macOS and `libx264` elsewhere.
- **`enabled`:** Set to `false` to switch the socket off completely.

## 2. Connect your AI

Install the MCP server with [pipx](https://pipx.pypa.io/), which keeps it in its own environment:

```bash
pipx install "git+https://github.com/akifnar/campfire-director#subdirectory=mcp"
```

The mod writes `~/.campfire-director/active.json` while the game runs, so the server connects to it automatically. Only if you run several instances at once, pin one with `MC_GAME_DIR` (the folder that contains `config/`).

**Claude Code**
```bash
claude mcp add minecraft -- campfire-director-mcp
```

**Claude Desktop** (`claude_desktop_config.json`), **Gemini CLI** (`~/.gemini/settings.json`), **Cursor** (`.cursor/mcp.json`)
```json
{
  "mcpServers": {
    "minecraft": {
      "command": "campfire-director-mcp"
    }
  }
}
```

Start Minecraft, then try:

- *"Open my world 'Valley', set the time to sunset and orbit the village at 120 64 -300 for 20 seconds. Record it."*
- *"Take a screenshot from 200 blocks up, looking down at spawn."*
- *"Benchmark 60 seconds at elytra speed with shaders on, then with shaders off, and compare."*

## Tools

| Tool | What it does |
|---|---|
| `status` | Screen, fps, position, rotation, dimension, time of day, server tick time |
| `list_worlds`, `open_world`, `new_world` | World management (new worlds are creative and peaceful, with cheats on) |
| `minecraft_command`, `chat_log` | Run commands and read their feedback |
| `camera_path`, `camera_orbit`, `camera_fixed`, `camera_follow`, `camera_off`, `wait_camera` | Free camera |
| `clean_view` | Hide the HUD, chat and toasts |
| `screenshot` | Takes a screenshot and returns the image to the AI |
| `record_start`, `record_stop` | MP4 recording to `<instance>/director/recordings` |
| `perform` | A timeline of looks, key presses and commands |
| `set_render` | Shaders on or off, shader pack, Distant Horizons on or off |
| `benchmark` | fps, tick time, temperature, power and fan run, optionally with Carpet bots |
| `shot_template` | Build a template shot (drone, pushin, flyby, crane, dolly, orbit, topdown) and optionally play or record it |
| `shot_keyframe` | List, add (from the camera or from coordinates), edit (zoom, tilt, speed, time, position) and delete keys |
| `shot_settings` | Look-at target, shake, ease in/out, total length, path preview |
| `shot_run` | Play, record, save, load or list shots |
| `director` | Raw command escape hatch (`help` lists every command) |

## Troubleshooting

| Problem | Fix |
|---|---|
| *Cannot find Minecraft* | Start the game with the mod installed and open a world. If you run several instances, set `MC_GAME_DIR` to the one you want. |
| *auth required* | The game was restarted with a new token. Restart your AI client. |
| *ffmpeg not found* | The mod shows the install command in chat (for example `brew install ffmpeg`). Or set its full path in `config/campfire_director.json`. |
| *timeout* | The game is on a loading screen. Wait for the world to load and try again. |
| No temperature or power numbers | They need Apple Silicon and `macmon`; other machines report fps and tick time only. |

## Using it without AI

The protocol is plain text, one command per line, with one `OK ...` or `ERR ...` reply per line:

```python
import json, socket
cfg = json.load(open("/path/to/instance/config/campfire_director.json"))
s = socket.create_connection(("127.0.0.1", cfg["port"])); f = s.makefile("rw")
def send(line): f.write(line + "\n"); f.flush(); return f.readline().strip()
print(send("auth " + cfg["token"]))
print(send("status"))
print(send("orbit 0 80 0 40 20 15 0 360 1"))   # cx cy cz radius height secs startDeg endDeg ease
```

Shot commands work the same way: `template drone 8`, `kf add <x> <y> <z> [yaw] [pitch] [secs]`, `kf set 1 fov=40 roll=15 ease=smooth`, `shotcfg lookat me`, `shot record`, `shot save intro`. Send `help` for the full list.

## Security

- **Local only:** The mod binds to `127.0.0.1`, so other machines can't connect.
- **Token protected:** Every connection must send the token first; it is compared in constant time, and at most 4 clients can connect at once.
- **Contained files:** Reads and writes stay inside `<instance>/director/` and `screenshots/`.
- **Your player, your token:** Anyone with the token can run commands as your player, so keep it private.

## Building from source

```bash
./gradlew build                 # mod jar in build/libs/
cd mcp && pip install -e .      # MCP server in a virtualenv
```

Contributions are welcome; see [CONTRIBUTING.md](CONTRIBUTING.md) for the branch and commit conventions.

## License

[MIT](LICENSE)

<sub>Not affiliated with or endorsed by Anthropic, Google, OpenAI or Mojang.</sub>
