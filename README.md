# Bento Sort

Gives items of the same kind one region of three cells and lets nothing else
inside it, so they stay together instead of spreading across a row.

Press `R` to sort the whole container, `Ctrl+R` for just the region under your
pointer. Bento Sort works on the client alone.

## Categories

A container is cut into three-cell regions, filled column by column. The layout
can leave a gap to keep a group together in one column. When a container cannot
hold every item type at one region each, the whole container compresses one
level at a time: items of one family share a region, then items on one of the
game's category pages share one. Order is never shuffled to make room.

Configured tags and family tables take priority. With name-based grouping on,
built-in families such as maps, banners and workstations are checked before the
item's name. At the tightest setting, creative inventory categories can group
items such as grass blocks and dirt.

Screens this mod does not recognise are sorted too, since a mod's machine is
usually a container. A crafting table, a furnace, an anvil and the rest of the
screens whose slot order carries a recipe are left alone.

## Managed deposit

Turn on managed deposit to put items in their regions when transferring them
from your inventory into storage. Shift-click, Shift-drag with Mouse Tweaks and
wheel pushes use the same layout. See [modes and server support](docs/managed-deposit.md).

## Dependencies

Fabric API is required. Cloth Config backs the settings screen and Mod Menu the
button that opens it; both are optional. Mouse Tweaks is also optional.

On a dedicated server, Bento Sort answers direct deposit requests.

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
