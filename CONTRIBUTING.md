# Contributing

## Branches
`main` always builds and works. Do every change on a short-lived branch, then open a pull request into `main`.

| Prefix | Use it for |
|---|---|
| `feat/` | new features (`feat/mcp-timelapse-tool`) |
| `fix/` | bug fixes (`fix/recorder-resize`) |
| `docs/` | README, docs, images |
| `chore/` | build, CI, dependencies |
| `refactor/` | code changes that don't change behaviour |

## Worktrees
Keep `main` clean by giving each branch its own folder:

```bash
git worktree add ../campfire-director-wt/feat-xyz -b feat/xyz
cd ../campfire-director-wt/feat-xyz
# ...work, commit, push, open a PR...
git worktree remove ../campfire-director-wt/feat-xyz   # after merge
```

## Commits
Follow [Conventional Commits](https://www.conventionalcommits.org/): `type(scope): summary`, using the scopes `mod`, `mcp` or `docs`.

```
feat(mcp): add timelapse tool
fix(mod): keep recorder running after a window resize
```

## Building and testing
```bash
./gradlew build                 # mod jar in build/libs/
cd mcp && pip install -e .      # MCP server
```
Start Minecraft with the mod, then point an MCP client at `campfire-director-mcp` with `MC_GAME_DIR` set.
