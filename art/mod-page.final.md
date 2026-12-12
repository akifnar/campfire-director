![An AI chat asks for a drone shot; the tool calls run and Minecraft starts filming](https://raw.githubusercontent.com/akifnar/campfire-director/main/art/demo.webp)

**Campfire Director** lets an AI assistant, or your own scripts, **film, screenshot and benchmark Minecraft for you.** Ask in plain words, for example *"orbit the village at sunset for 20 seconds and record it"*, and it moves the camera, hides the HUD and records the clip.

It works with any **MCP** client, including Claude (Code and Desktop), Gemini CLI and Cursor, through a small companion program. It also works on its own over a simple local protocol.

## What it can do
- **Cinematic cameras:** smooth spline paths, orbits, fixed shots and a chase cam
- **Scripted performances:** a timeline of looks, walking, attacks and commands that look human
- **Screenshots** sent straight back to the AI, plus **MP4 recording** through ffmpeg
- **Benchmarks:** fps, 5% lows and server tick time; on Apple Silicon also CPU/GPU temperature, power and fan speed
- **World control:** open or create worlds, run commands, toggle Iris shaders and Distant Horizons

## Safe by design
- **Local only:** listens only on `127.0.0.1`, so other computers cannot connect.
- **Token protected:** a random token is created on first launch and checked on every connection.
- **Contained files:** reads and writes stay inside your instance's `director/` folder.
- **Easy to switch off:** set `"enabled": false` in the config.

## Setup
1. Put the mod in your `mods` folder (it needs Fabric API) and start the game once.
2. Install the companion program: `pipx install "git+https://github.com/akifnar/campfire-director#subdirectory=mcp"`
3. Point your AI client at it. The README has copy-paste setup for Claude Code, Claude Desktop and Gemini CLI.

Full documentation and source code: **[github.com/akifnar/campfire-director](https://github.com/akifnar/campfire-director)**

## Made for Campfire Chronicles
[![Campfire Chronicles](https://media.forgecdn.net/attachments/2370/59/hero-gif.gif)](https://modrinth.com/modpack/campfire-chronicles)

I built this tool to shoot the trailer and tune the performance of **[Campfire Chronicles](https://modrinth.com/modpack/campfire-chronicles)**, a cozy, cinematic Vanilla+ modpack for Fabric 1.21.1. The gameplay clips on that page were filmed with Campfire Director, and the Mac benchmarks came from its `benchmark` tool.

Fabric 1.21.1 · client-side · MIT
