# Contributing

Bug reports and pull requests are welcome. For anything bigger than a small fix, open an
[issue](https://github.com/TheoNX/RookLogs/issues) first, so we can agree on it before you put time into it.

## Reporting a bug

Say what happened, what you expected and how to get there. Add the versions of RookLogs, the server and Rook or Polar,
which database you use, and the error from the console if there is one. Remove passwords, webhook addresses and IP
addresses first.

RookLogs only saves what Rook and Polar flag. A false flag belongs to the anticheat it came from.

Please don't open an issue for a security problem. Report it
[in private](https://github.com/TheoNX/RookLogs/security/advisories/new) instead.

## Building

```bash
./gradlew build         # the jar and the tests
./gradlew databaseTest  # MariaDB, MySQL and PostgreSQL, needs Docker
./gradlew runServer     # a local Paper server with RookLogs
```

Gradle needs Java 25.

## Code

- Keep classes and methods small, with names that explain themselves.
- Only comment what the code can't show, such as the quirk of a driver.
- Only the `rook` and `polar` packages use the API of an anticheat.
- Never log a password or the address of a webhook.
- A change to the tables is a new migration for SQLite, MySQL and PostgreSQL. Released migrations never change.
- Don't copy code from Rook, PolarLogs or any project whose license doesn't allow it.

## Pull requests

Keep a pull request to one subject, add a test where it makes sense and say how you tried it out.

Commit titles are lowercase and look like `fix(database): keep the queue after a lost connection`. They end up in the
changelog, so write them for server owners.

Your contribution is released under the [MIT license](LICENSE).
