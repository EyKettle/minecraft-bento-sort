# Bento Sort

Gives items of the same kind one region of three cells and lets nothing else
inside it, so they stay together instead of spreading across a row.

Press `R` to sort the whole container, `Ctrl+R` for just the region under your
pointer. It runs on the client alone, and a server with the mod lets a
shift-click land in the right region instead of the first free cell.

## Categories

A container is cut into three-cell regions, filled column by column, so items
of one family land on a square. With managed deposit on, a shift-clicked stack
goes straight to the region its item belongs to. When a container cannot hold
every item type at one region each, the whole container steps down one level at
a time: items of one family share a region, then items on one of the game's
category pages share one. Order is never shuffled to make room.

A family is named by a tag, by a hand-written table, or by the item's own name,
in that order; which of the three answers first is yours to set. A category page
is whatever page of the creative inventory the game puts the item on, so grass
blocks and dirt fold together without anyone writing it down.

Screens this mod does not recognise are sorted too, since a mod's machine is
usually a container. A crafting table, a furnace, an anvil and the rest of the
screens whose slot order carries a recipe are left alone.

## Dependencies

Fabric API is required. Cloth Config backs the settings screen and Mod Menu the
button that opens it; both are optional.

The mod loads on a dedicated server as well, where it only answers deposit
requests. A server without it still works: a shift-click is then followed by a
sort instead.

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
