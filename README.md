<p align="center">
  <img src="art/demo.webp" alt="An AI chat asks for a drone shot down a valley to a village; the tool calls run and the Minecraft view starts filming" width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-1.21.1-62B47A?style=flat-square" alt="Minecraft 1.21.1">
  <img src="https://img.shields.io/badge/loader-Fabric-DBD0B4?style=flat-square" alt="Fabric">
  <img src="https://img.shields.io/badge/MCP-ready-7C83FD?style=flat-square" alt="MCP ready">
  <img src="https://img.shields.io/badge/license-MIT-F0A050?style=flat-square" alt="MIT license">
</p>

<p align="center"><b>Tell an AI "orbit the village at sunset and record it", and Minecraft does it.</b></p>

**Campfire Director** is a Fabric mod plus a small MCP server. Together they let an AI assistant (Claude, Gemini, Cursor or any MCP client), or your own scripts, **film, screenshot and benchmark Minecraft for you**.


| 🎥 Film | 🎬 Direct | 📊 Measure |
|---|---|---|
| Spline camera paths, orbits, fixed shots and a chase cam | Scripted, human-looking player performances on a timeline | fps, 5% lows and server tick time, plus CPU/GPU temperature, power and fan speed on Apple Silicon |
| MP4 recording through ffmpeg | Open or create worlds, run commands, hide the HUD | Fly at elytra speed through fresh terrain, with or without bot players |
| Screenshots sent straight back to the AI | Toggle Iris shaders and Distant Horizons | Compare settings and get the numbers as JSON |

## Shot with Campfire Director

<p align="center"><img src="art/shot-endcity.webp" alt="Orbit around an End City tower, filmed with Campfire Director" width="100%"></p>

Every gameplay clip on the **[Campfire Chronicles](https://modrinth.com/modpack/campfire-chronicles)** modpack page was filmed with this mod. Its Mac performance tuning came from the `benchmark` tool: the same 70 fps went from 45 W to 22 W, and CPU temperature from 79 °C to 69 °C.

Fabric 1.21.1 · client-side · MIT

## How it fits together

```
Claude / Gemini / Cursor ──MCP──► campfire-director-mcp ──localhost + token──► Minecraft + Campfire Director mod
```

The **mod** opens a socket on `127.0.0.1` that only accepts clients knowing the random token in
`config/campfire_director.json`. The **MCP server** is a small Python program that your AI client starts.
It turns tool calls into mod commands.

## 1. Install the mod

Drop `campfire-director-<version>.jar` into your instance's `mods` folder (it needs Fabric API) and start the game once.
That creates `config/campfire_director.json`:

```json
{ "enabled": true, "port": 25599, "token": "<random>", "ffmpeg": "", "encoder": "" }
```

- Video recording needs [ffmpeg](https://ffmpeg.org/) on your PATH, or set its path in `ffmpeg`.
- `encoder` defaults to `h264_videotoolbox` on macOS and `libx264` elsewhere.
- Hardware metrics on Apple Silicon need [`macmon`](https://github.com/vladkens/macmon) (`brew install macmon`).

## 2. Install the MCP server

```bash
pip install "git+https://github.com/akifnar/campfire-director#subdirectory=mcp"
```

Point it at your instance folder (the one that contains `mods/` and `config/`) with `MC_GAME_DIR`.

**Claude Code**
```bash
claude mcp add minecraft -e MC_GAME_DIR="/path/to/instance" -- campfire-director-mcp
```

**Claude Desktop** (`claude_desktop_config.json`) and **Gemini CLI** (`~/.gemini/settings.json`) use the same block:
```json
{
  "mcpServers": {
    "minecraft": {
      "command": "campfire-director-mcp",
      "env": { "MC_GAME_DIR": "/path/to/instance" }
    }
  }
}
```

Start Minecraft, then ask things like:

- *"Open my world 'Valley', set time to sunset and do a 20 second orbit around the village at 120 64 -300. Record it."*
- *"Take a screenshot from 200 blocks up looking at spawn."*
- *"Benchmark 60 seconds flying at elytra speed with shaders on, then again with shaders off, and compare."*

## Tools

| Tool | What it does |
|---|---|
| `status` | Screen, fps, position, rotation, dimension, time, MSPT |
| `list_worlds`, `open_world`, `new_world` | World management (new worlds are creative, peaceful, cheats on) |
| `minecraft_command`, `chat_log` | Run commands and read their feedback |
| `camera_path`, `camera_orbit`, `camera_fixed`, `camera_follow`, `camera_off`, `wait_camera` | Free camera |
| `clean_view` | Hide the HUD, chat and toasts |
| `screenshot` | Returns the image to the AI |
| `record_start`, `record_stop` | MP4 recording to `<instance>/director/recordings` |
| `perform` | Timeline of looks, key presses and commands |
| `set_render` | Shaders on/off, shader pack, Distant Horizons on/off |
| `benchmark` | fps / MSPT / temperature / power / fan run, optionally with Carpet bots |
| `director` | Raw command escape hatch (`help` lists them) |

## Using it without AI

The protocol is one line per command, one `OK ...` / `ERR ...` reply per line:

```python
import json, socket
cfg = json.load(open("/path/to/instance/config/campfire_director.json"))
s = socket.create_connection(("127.0.0.1", cfg["port"])); f = s.makefile("rw")
def send(line): f.write(line + "\n"); f.flush(); return f.readline().strip()
print(send("auth " + cfg["token"]))
print(send("status"))
print(send("orbit 0 80 0 40 20 15 0 360 1"))   # cx cy cz radius height secs start end ease
```

## Security

- **Network:** Binds to `127.0.0.1` only; other machines can't connect.
- **Authentication:** Every connection must authenticate with the token first, which is compared in constant time. At most 4 clients at once.
- **Files:** Reading and writing is confined to `<instance>/director/` (timelines, recordings) and `screenshots/`.
- **Commands:** Anyone with the token can run commands as your player. Keep the token private, and set `"enabled": false` to switch the socket off.

## Building

```bash
./gradlew build                 # mod -> build/libs/
cd mcp && pip install -e .      # MCP server
```

## License

MIT

<sub>Not affiliated with or endorsed by Anthropic, Google, OpenAI or Mojang.</sub>
