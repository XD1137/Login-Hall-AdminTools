# Login-Hall-AdminTools

Standalone command extension for Login-Hall's embedded Minestom server. It does not patch Login-Hall or the NekoGate core.

## Requirements

- Login-Hall with its extension loader
- NekoGate with extension API 1.6
- The separate [NekoGate-LobbyBridge](https://github.com/XD1137/NekoGate-LobbyBridge) extension
- Java 25 runtime (same as Login-Hall)

## Build

Publish the Login-Hall SPI API 1.1.0 artifact to Maven local from the current `Login-Hall` checkout:

```sh
gradle -p ../Login-Hall publishToMavenLocal
```

Then build this extension:

```sh
gradle clean build
```

The extension compiles against `cn.mits:login-hall-api:1.1.0`; the parent Login-Hall classloader supplies the API at runtime, and the API classes are not bundled in this JAR.

## Installation

1. Build with `gradle clean build`.
2. Copy `build/libs/Login-Hall-AdminTools.jar` to `plugins/Login-Hall/extensions/`.
3. Install NekoGate-LobbyBridge as described in its README and restart ViaProxy.
4. Restart Login-Hall so it loads this extension.

The bridge credentials are read from `plugins/NekoGate/lobby-bridge.properties`. If the file is absent or the bridge cannot be reached, privileged commands are denied. The path can be overridden with the JVM property `-Dnekogate.lobbyBridge.config=/absolute/path/to/lobby-bridge.properties`.

## Commands

| Command | Permission | Description |
|---|---|---|
| `/back` | Everyone | Return to the player's configured Login-Hall respawn point |
| `/pgamemode <mode> [player]` | NekoGate authenticated OP | Change own or another online player's game mode |
| `/psay <message>` | NekoGate authenticated OP | Broadcast a message to the lobby |
| `/ptell <player> <message>` | NekoGate authenticated OP | Send a private administrative message |
| `/pkick <player> [reason]` | NekoGate authenticated OP | Kick an online player |
| `/pkill <player>` | NekoGate authenticated OP | Kill an online player |

Game mode values are `SURVIVAL`, `CREATIVE`, `ADVENTURE`, and `SPECTATOR`. Online player arguments provide live tab completion.

## Security model

Every privileged command performs a fresh request to NekoGate-LobbyBridge. The bridge checks both the player's active NekoGate authentication session and the `loginhall.admintools` permission. Existing NekoGate `op <player>` and `deop <player>` operations therefore grant/revoke access without a second operator list. Authorization fails closed when the bridge is missing, unavailable, or misconfigured.

Commands are registered directly with Login-Hall's Minestom command manager, so they execute in the lobby and are not forwarded to the game backend. Audit entries are appended to `plugins/Login-Hall-AdminTools/audit.log`.
