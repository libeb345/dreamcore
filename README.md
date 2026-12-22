# Dream Crucible Core

[![Build](https://github.com/libeb345/dreamcore/actions/workflows/build.yml/badge.svg)](https://github.com/libeb345/dreamcore/actions/workflows/build.yml)

Framework for **Dream Crucible**: daytime experience is tagged as memories, sleeping turns them into a text dream, and waking up pays out knowledge (blueprints, coordinates, intel) instead of resources.

`dreamcore` is the required base mod. It ships no content of its own: it provides the memory registry, capture API, drowsiness economy, text-dream narrator and settlement, the dream screen, the pre-sleep memory picker, the knowledge codex, dream shards, the unlock tree, and configuration. Content comes from add-on mods.

- Minecraft 1.21.1 / NeoForge 21.1.248+ / Java 21
- Mod ID: `dreamcore`
- Version: `0.1.0`
- Author: libeb345
- License: GPL-3.0-only

## Related repositories

| Repository | Mod ID | Role |
|---|---|---|
| **dreamcore** (this repository) | `dreamcore` | Framework: registry, API, narration, settlement, UI, config |
| [dreamcrucible](https://github.com/libeb345/dreamcrucible) | `dreamcrucible` | Content pack: 36 memories, 6 dream places, 31 reactions, 17 blueprints, 18 lures, dream dimension, 10 relics, trauma boss |
| [dreamcrucible-kubejs](https://github.com/libeb345/dreamcrucible-kubejs) | `dreamcrucible_kubejs` | KubeJS binding (`DreamCrucible`) |
| [dreamcrucible-crt](https://github.com/libeb345/dreamcrucible-crt) | `dreamcrucible_crt` | CraftTweaker (ZenScript) integration |

```
dreamcore  <-  dreamcrucible  <-  dreamcrucible_kubejs
                              <-  dreamcrucible_crt
```

The core starts cleanly on its own (`/dream` works, the memory library is empty). The content pack and both script layers require `dreamcore`.

## Installation

1. Install NeoForge 1.21.1 (21.1.248 or newer).
2. Put `dreamcore-0.1.0.jar` into `mods/`.
3. Add a content pack such as [dreamcrucible](https://github.com/libeb345/dreamcrucible); without content, no memories or dreams trigger.

## Commands

| Command | Permission | Purpose |
|---|---|---|
| `/dream list` | player | Show memory library, residue, drowsiness, and each memory's strength and dream count |
| `/dream journal` | player | Show recent dream journal lines |
| `/dream choose` | player | Open the pre-sleep memory picker |
| `/dream codex` | player | Open the knowledge codex (solved reactions, masked unknown ones, shard progress) |
| `/dream shards` | player | Show shard and knowledge progress in chat |
| `/dream now [deep\|nap]` | player | Open a dream immediately, ignoring the dreamer buff |
| `/dream buff [seconds]` | player | Apply the Dreamer buff; sleeping while it lasts opens the dream screen |
| `/dream unlocks` / `/dream unlock <key>` | player | View and buy unlocks with residue |
| `/dream grant <id>` | OP | Grant a memory |
| `/dream reset` | OP | Clear dream data |

## Configuration

`config/dreamcore-common.toml` holds the server-side rules (capture, drowsiness, settlement, pacing, logging) and `config/dreamcore-client.toml` holds the client text settings. Both are generated with defaults on first launch and can be edited without recompiling; restart the game after changes.

## Building

```bash
./gradlew build        # produces build/libs/dreamcore-0.1.0.jar
./gradlew test         # runs the unit tests
```

Gradle runs on JDK 21 (`gradle/gradle-daemon-jvm.properties` discovers an installed JDK 21 automatically). Dependencies come from `maven.neoforged.net` and Maven Central. If a local mirror exists at `~/.gradle/dreamworld-offline-repo/`, the build script detects and uses it; otherwise it uses the official repositories.

## License

GPL-3.0-only. See [LICENSE](LICENSE).
