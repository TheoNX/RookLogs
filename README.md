<h1 align="center">
  <img src=".github/assets/avatar.png" width="44" height="44" align="absmiddle" alt=""> RookLogs
</h1>

RookLogs is a Paper and Folia plugin that saves the flags and punishments from [Rook](https://github.com/Bram1903/Rook)
and [Polar](https://polar.top/) to a database. Staff can look them up in game, even if the player is offline, and bans can
be posted to Discord. It works with either anticheat or both, and several servers can share one database.

## Requirements

- Paper or Folia 1.21.11 or newer
- Java 25
- Rook, Polar or both

## Installation

Put the jar in `plugins` and restart the server.

To post to Discord, add your webhooks to `plugins/RookLogs/config.yml`. Bans include the recording if you use Rook.

If you used PolarLogs before, `/ac logs import polarlogs` copies its history from MySQL or MariaDB.

## Commands

`/ac logs` shows both anticheats. `/rook logs` and `/polar logs` only show their own.

| Command | Permission | |
|---|---|---|
| `/ac logs <player> [filters] [page]` | `rooklogs.rook`, `rooklogs.polar` | Flags and punishments, newest first |
| `/ac logs info <player>` | `rooklogs.rook`, `rooklogs.polar` | Last punishments and flags per check |
| `/ac logs status` | `rooklogs.status` | State of the database, Polar and Discord |
| `/ac logs reload` | `rooklogs.reload` | Reloads messages, Discord and Polar settings |
| `/ac logs webhook check` | `rooklogs.webhook` | Tests how big a file each webhook accepts |
| `/ac logs import polarlogs` | `rooklogs.import` | Copies the history of PolarLogs |

`rooklogs.rook` shows entries from Rook and `rooklogs.polar` entries from Polar.

### Filters

You can combine these, for example `/ac logs Steve time:7d type:ban,kick`.

| Filter | |
|---|---|
| `from:polar` | Only Rook or only Polar |
| `check:reach`, `check:"Fake Lag"` | Checks with this in their name |
| `time:7d`, `time:30d-7d` | The last 7 days, or from 30 to 7 days ago. Also takes `m`, `h` and `w` |
| `server:lobby` | One server |
| `level:5` | Violation level 5 and up |
| `type:ban,kick` | Only bans and kicks |
| `flags:all` | Includes flags that didn't alert staff |
| `-v` | Every entry on its own line |

## Building

```bash
./gradlew build
```

The jar ends up in `build/libs`. `./gradlew databaseTest` runs the database tests and needs Docker.
See [CONTRIBUTING.md](CONTRIBUTING.md) if you want to help.

## License

[MIT](LICENSE). The licenses of the bundled MariaDB and PostgreSQL drivers are in `META-INF/licenses` in the jar.
