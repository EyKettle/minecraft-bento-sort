# Bento Sort

Gives items of the same kind one region of three cells and lets nothing else
inside it, so they stay together instead of spreading across a row.

Press `R` to sort the whole container, `Ctrl+R` for just the region under your
pointer. Client-side only, so it works on any server.

## Categories

A container is cut into three-cell regions, filled column by column, so items
of one family land on a square. When a container cannot hold every item type at
one region each, the whole container steps down one level at a time: items of
one family share a region, then groups of a tag share one. Order is never
shuffled to make room.

## Dependencies

Fabric API is required. Cloth Config backs the settings screen and Mod Menu the
button that opens it; both are optional.

## Development

Tests run before a push leaves the machine. Enable the hook once per clone:

```sh
# The hook is checked in but Git does not run it until it is pointed at.
git config core.hooksPath .githooks
```

Build and test:

```sh
./gradlew build
```

A version tag publishes to GitHub and Modrinth. Nothing else starts CI.

The roadmap is in [docs/roadmap.md](docs/roadmap.md).
