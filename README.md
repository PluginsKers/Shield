<p align="center">
  <img src="assets/brand.svg" alt="Shield" width="294" height="80">
</p>

<p align="center">
  <strong>Behavior-based anti-cheat for Paper, Folia, Canvas and Purpur</strong>
</p>

<p align="center">
  <a href="https://github.com/PluginsKers/Shield/releases">Download</a>&nbsp;&nbsp;
  <a href="#getting-started">Install</a>&nbsp;&nbsp;
  <a href="https://shield.i5res.com">Website</a>&nbsp;&nbsp;
  <a href="https://github.com/PluginsKers/Shield/issues">Report an issue</a>
</p>

<p align="center">
  English&nbsp;&nbsp;<a href="README.zh-CN.md">简体中文</a>
</p>

Shield records how players move, fight and interact, and checks each action against what a vanilla client can do. Once enough of a player's actions fail the check, the player is queued for review in the [dashboard](https://shield.i5res.com/dashboard), where you replay each moment and decide whether to ban.

This repository contains the server plugin. It collects events, uploads them to the Shield service and carries out the warnings and kicks you allow. It never bans players. Detection runs on the service, so your server needs network access to it.

The dashboard, command output and default messages are in Chinese.

## Getting started

1. Create an account on the [website](https://shield.i5res.com/register). Once a Shield administrator has activated your subscription, add your server in the [dashboard](https://shield.i5res.com/dashboard#servers) and copy its key.
2. Install the ProtocolLib build listed for your Minecraft version under [Compatibility](#compatibility).
3. Download `shield-<version>-mc<minecraft-version>.jar` from [Releases](https://github.com/PluginsKers/Shield/releases) and place it in the `plugins` directory. If your Minecraft version has no package of its own, use `shield-<version>.jar`. Every JAR in a release contains the same plugin, so install only one.
4. Create `plugins/shield/config.yml` with your key:

   ```yaml
   server-key: "paste-your-server-key"
   ```

5. Restart the server and run `/shield`. The server is connected once the number of sent batches (`已发送`) goes up.

To upgrade, replace the JAR and restart the server. Keep the `plugins/shield` directory, which holds your configuration, events waiting to be uploaded and the record of past warnings and kicks.

## Compatibility

Shield supports Minecraft 1.21.7 and later. Tested with Shield 0.1.35:

| Minecraft | Java | ProtocolLib (Jenkins build) | Tested server builds |
| --- | --- | --- | --- |
| 26.4.1 | 25 | `ProtocolLib.jar` ([781][pl781]) | Canvas 1068 (alpha) |
| 26.4 | 25 | `ProtocolLib.jar` ([781][pl781]) | — |
| 26.3 | 25 | `ProtocolLib.jar` ([781][pl781]) | Paper 190, Folia 6, Canvas 1001, Purpur 2651 |
| 26.2 | 25 | `ProtocolLib.jar` ([781][pl781]) | Folia 7, Canvas 994 |
| 26.1.2 | 25 | `ProtocolLib-Spigot.jar` ([769][pl769]) | Folia 8, Canvas 876 |
| 26.1, 26.1.1 | 25 | `ProtocolLib-Spigot.jar` ([769][pl769]) | — |
| 1.21.11 | 21 | `ProtocolLib-Spigot.jar` ([769][pl769]) | Folia 14, Canvas 794 |
| 1.21.9, 1.21.10 | 21 | `ProtocolLib-Spigot.jar` ([769][pl769]) | — |
| 1.21.8 | 21 | `ProtocolLib-Spigot.jar` ([769][pl769]) | Folia 6 |
| 1.21.7 | 21 | `ProtocolLib-Spigot.jar` ([769][pl769]) | Paper 32 |

`ProtocolLib.jar` requires Minecraft 26.2 or later. Older versions need `ProtocolLib-Spigot.jar`, on Folia and Canvas as well.

Shield depends on the Paper API and does not run on Spigot, Fabric or Forge. If you use Velocity or BungeeCord, install it on the backend servers.

## Configuration

Only `server-key` is required.

| Setting | Default | Description |
| --- | --- | --- |
| `server-key` | none | Key copied from the dashboard |
| `endpoint` | `https://api.i5res.com/shield/v1/events` | Address events are uploaded to |
| `enabled` | `true` | Turns Shield on or off |
| `interventions.enabled` | `true` | Allows warnings and kicks |
| `interventions.warning.enabled` | `true` | Warns the player with a red chat message |
| `interventions.warning.windows` | `3` | Consecutive windows with abnormal behavior before a warning, 1–100 |
| `interventions.warning.message` | `行为异常` | Warning text, a single line of 1–256 characters |
| `interventions.kick.enabled` | `false` | Kicks the player |
| `interventions.kick.windows` | `3` | Consecutive windows with strong evidence before a kick, 1–100 |
| `interventions.kick.message` | `异常行为持续发生` | Kick text, a single line of 1–256 characters |

Each window is 8 seconds long.

Run `/shield reload` after editing [`config.yml`](src/main/resources/config.yml). Changes to `server-key` or `endpoint` need a restart, and commands that change settings are refused until then.

The plugin does not start if the file contains an unknown setting, a wrong type or an out-of-range value. A reload rejects such a file and keeps the running configuration.

## Commands

| Command | Purpose |
| --- | --- |
| `/shield` | Show whether Shield is running, what it has sent and what is still queued |
| `/shield enable`<br>`/shield disable` | Turn Shield on or off. While it is off, collection, warnings and kicks stop, and queued events stay on the server |
| `/shield interventions enable`<br>`/shield interventions disable` | Allow or stop warnings and kicks. Collection continues either way |
| `/shield reload` | Apply changes made to `config.yml` |

Commands work from the console. Players need the `shield.admin` permission, which operators have by default. The enable and disable commands save their setting to `config.yml`.

## Data

The plugin uploads:

- player UUID, name, client version, world, game mode and position
- movement, combat, block and inventory actions, with latency, potion effects and movement attributes
- server version, TPS, tick time and collection status
- results of warnings and kicks

It does not collect chat messages or player IP addresses. [`PacketSample`](src/main/kotlin/com/eyreland/shield/capture/PacketSample.kt) lists the event fields.

When the service cannot be reached, events wait in `plugins/shield/inference-spool` and are uploaded later. The queue holds up to 6 hours, 256 MiB or 4096 batches, and drops the oldest events beyond that. `/shield` shows how much is queued and dropped.

The [website FAQ](https://shield.i5res.com/#faq) explains how long the service keeps uploaded events and what it uses them for.

## Building from source

Building requires JDK 25.

```bash
./gradlew build
```

On Windows, run `.\gradlew.bat build`. The JARs are written to `build/distributions`: a universal `shield-<version>.jar` and a copy for each Minecraft version listed in [`build.gradle.kts`](build.gradle.kts). Use `-Pversion=<version>` to set the plugin version.

[GitHub Actions](https://github.com/PluginsKers/Shield/actions/workflows/build.yml) builds every pull request and attaches the JARs to the run.

## Contributing

When reporting a bug, include your server software and build, your Minecraft, Java, ProtocolLib and Shield versions, the steps to reproduce it and the relevant log. Remove server keys and player information from the log first.

Fixes and compatibility improvements are welcome. English is recommended for issues and pull requests, and other languages are accepted. Keep each pull request to one problem, and start commit and PR titles with a Conventional Commits prefix such as `fix:`, `feat:` or `docs:`.

## License

Copyright (C) 2026 PluginsKers.

Shield is licensed under [AGPL-3.0-only](LICENSE), with an additional permission to link with Minecraft servers and ProtocolLib. [NOTICE](NOTICE) contains that permission and the notices for third-party components included in the JAR.

[pl769]: https://ci.dmulloy2.net/job/ProtocolLib/769/
[pl781]: https://ci.dmulloy2.net/job/ProtocolLib/781/
