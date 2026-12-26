<picture>
<source media="(prefers-color-scheme: dark) and (max-width: 500px)" srcset="art/hero-dark-narrow.svg">
<source media="(max-width: 500px)" srcset="art/hero-light-narrow.svg">
<source media="(prefers-color-scheme: dark)" srcset="art/hero-dark.svg">
<img src="art/hero-light.svg" alt="Campfire Director. A camera flies its path round a player at a campfire in Minecraft; a monitor shows the shot and a timeline keeps time." width="100%">
</picture>

Set a few camera keys and press play, or tell your AI *"fly the camera down the valley to the village and record it"*. You get an MP4 either way.

**[Modrinth](https://modrinth.com/mod/campfire-director)** &nbsp;·&nbsp; **[CurseForge](https://www.curseforge.com/minecraft/mc-mods/campfire-director)** &nbsp;·&nbsp; **[GitHub releases](https://github.com/akifnar/campfire-director/releases)** &nbsp;·&nbsp; [Connect your AI](#connect-your-ai) &nbsp;·&nbsp; [Help](#help)

For Fabric, NeoForge and Forge on Minecraft 1.20.1, 1.21.1 and 26.2 – 26.4.

## Film it yourself

<img src="art/demo-2.1.webp" alt="The panel, the templates and the timeline, then the finished shot over a cherry forest" width="100%">

1. Put the jar for your loader in your `mods` folder. On Fabric, add Fabric API too.
2. Press `J` in a world and pick a template, or fly around and press `K` wherever the camera should pass.
3. Press `H` to watch the shot and `Y` to record it. The MP4 lands in `<instance>/director/recordings`. Recording needs [ffmpeg](https://ffmpeg.org/).

| Key | Action |
|---|---|
| `J` | Camera panel |
| `K` | Set a camera key here |
| `H` | Play or stop |
| `Y` | Record or stop |
| `U` | Timeline |

Every key has its own time, zoom, tilt and speed. A shot can keep looking at one point or at you, and shake a little like a handheld camera. The seven templates are Drone reveal, Push in, Flyby, Crane up, Dolly zoom, Orbit and Top down. You can change the hotkeys in Controls.

## Let your AI film it

<img src="art/demo.webp" alt="An AI chat asks for a shot down a valley to a village; the tool calls run and Minecraft starts filming" width="100%">

Works with Claude, Gemini, Cursor and any other MCP client. Ask in your own words:

- *"Open my world 'Valley', set the time to sunset and orbit the village at 120 64 -300 for 20 seconds. Record it."*
- *"Take a screenshot from 200 blocks up, looking down at spawn."*
- *"Benchmark 60 seconds at elytra speed with shaders on, then with shaders off, and compare."*

### Connect your AI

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

Then start Minecraft and ask for a shot.

## Shot with Campfire Director

<img src="art/shot-endcity.webp" alt="Orbit around an End City tower, filmed with Campfire Director" width="100%">

The gameplay clips on the **[Campfire Chronicles](https://modrinth.com/modpack/campfire-chronicles)** page were filmed with it too.

## Help

<details>
<summary><b>Which file do I download?</b></summary>

| Your Minecraft version | Get it |
|---|---|
| **26.2, 26.3, 26.4** | [Latest 26.x release](https://github.com/akifnar/campfire-director/releases?q=mc26) · [Modrinth](https://modrinth.com/mod/campfire-director) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/campfire-director) |
| **1.21.1** | [Latest 1.21.1 release](https://github.com/akifnar/campfire-director/releases?q=1.21.1) · [Modrinth](https://modrinth.com/mod/campfire-director) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/campfire-director) |
| **1.20.1** | [Latest 1.20.1 release](https://github.com/akifnar/campfire-director/releases?q=1.20.1) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/campfire-director) |

Every release has a jar for **Fabric, NeoForge and Forge** (on 1.20.1 the Forge jar also runs on NeoForge). Modrinth and CurseForge pick the right file for your version and loader automatically. On GitHub, pick the release whose title matches your Minecraft version, then the jar named after your loader.

</details>

<details>
<summary><b>Requirements</b></summary>

| | |
|---|---|
| **Minecraft** | 1.20.1, 1.21.1 or 26.2 – 26.4 |
| **Loader** | Fabric (with Fabric API), NeoForge or Forge |
| **Java** | The version your Minecraft already uses (17 for 1.20.1, 21 for 1.21.1, 25 for 26.x) |
| **Python** | 3.10+ for the MCP server |
| **Optional** | [ffmpeg](https://ffmpeg.org/) for recording, [macmon](https://github.com/vladkens/macmon) for Apple Silicon metrics, [Carpet](https://modrinth.com/mod/carpet) for bot players in benchmarks, Iris and Distant Horizons for the render toggles |

</details>

<details>
<summary><b>Settings file</b></summary>

Download `campfire-director-<loader>-<minecraft>-<version>.jar` from [Releases](https://github.com/akifnar/campfire-director/releases), drop it into your instance's `mods` folder and start the game once. That creates `config/campfire_director.json`:

```json
{ "enabled": true, "port": 25599, "token": "<random>", "ffmpeg": "", "encoder": "" }
```

- **`ffmpeg`:** Leave it empty to use the one on your PATH, or set a full path.
- **`encoder`:** Defaults to `h264_videotoolbox` on macOS and `libx264` elsewhere.
- **`enabled`:** Set to `false` to switch the socket off completely.

</details>

<details>
<summary><b>Every tool your AI gets</b></summary>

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

</details>

<details>
<summary><b>Something doesn’t work</b></summary>

| Problem | Fix |
|---|---|
| *Cannot find Minecraft* | Start the game with the mod installed and open a world. If you run several instances, set `MC_GAME_DIR` to the one you want. |
| *auth required* | The game was restarted with a new token. Restart your AI client. |
| *ffmpeg not found* | The mod shows the install command in chat (for example `brew install ffmpeg`). Or set its full path in `config/campfire_director.json`. |
| *timeout* | The game is on a loading screen. Wait for the world to load and try again. |
| No temperature or power numbers | They need Apple Silicon and `macmon`; other machines report fps and tick time only. |

</details>

<details>
<summary><b>Use it from your own scripts</b></summary>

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

</details>

<details>
<summary><b>How it works, and what keeps it safe</b></summary>

```
Your AI client ──MCP (stdio)──► campfire-director-mcp ──127.0.0.1 + token──► Minecraft with the Campfire Director mod
```

- **The mod** listens on `127.0.0.1` and accepts only clients that know the random token in `config/campfire_director.json`.
- **The MCP server** is a small Python program that your AI client starts. It turns tool calls into mod commands.

- **Local only:** The mod binds to `127.0.0.1`, so other machines can't connect.
- **Token protected:** Every connection must send the token first; it is compared in constant time, and at most 4 clients can connect at once.
- **Contained files:** Reads and writes stay inside `<instance>/director/` and `screenshots/`.
- **Your player, your token:** Anyone with the token can run commands as your player, so keep it private.

</details>

<details>
<summary><b>Build it from source</b></summary>

```bash
./gradlew build                 # jars in fabric/, neoforge/ and forge/ build/libs/
cd mcp && pip install -e .      # MCP server in a virtualenv
```

Contributions are welcome; see [CONTRIBUTING.md](CONTRIBUTING.md) for the branch and commit conventions.

</details>

[MIT](LICENSE)

<sub>Not affiliated with or endorsed by Anthropic, Google, OpenAI or Mojang.</sub>
