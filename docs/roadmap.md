# Roadmap

What the mod does not do yet, and what each addition rests on. Order is
dependency order, not preference.

## Compact mode

A choice of `AUTO`, `FAMILY`, `ALL`; default `AUTO`.

`AUTO` is the behaviour now: step down a compression level only when the
container cannot hold every item type at one region each. `FAMILY` collapses
items of one family into a shared region even when there is room. `ALL`
collapses to tag groups even when there is room.

`LayoutPlanner.arrange` already walks `SEPARATE → FAMILY → TAG_GROUP` and stops
at the first level that fits. The change is to start the walk at the chosen
level; the walk still steps down when the chosen level does not fit.

Reachable from `/bentosort compact`, the settings screen, and `compact` in
`bento-sort.json`.

## Sort on open

A toggle. When on, opening a container sorts it once.

The container is sorted, never the player inventory: the inventory is the
player's own space, and reordering it on every container open would move
things the player did not point at.

`ScreenEvents.AFTER_INIT` already runs for every container screen and is where
the key handlers attach.

## Families in the settings screen

Families are edited in Cloth Config rather than only in `bento-sort.json`.

Each family is a subcategory holding one string list of members — the same
shape the JSON file uses. Cloth Config has no entry for adding an item to a
list, so members are typed as text. A picker widget would need a GUI component
of our own; the text list ships first.

## Managed deposit

With this on, a shift-click lands in the region its item belongs to instead of
the first free slot, so a deposit no longer needs a sort afterwards.

`ChestMenu.quickMoveStack` calls `moveItemStackTo(stack, 0, containerSize, false)`
and the destination is decided on the side that handles the click. The client
sends only `ContainerInput.QUICK_MOVE`, so it cannot choose the destination.

The destination is therefore chosen where the click is handled: a server half.
A single-player world has an integrated server, so this needs the mod on the
server side of the session, not a dedicated server.

## One message per sort

When both sides have the mod, a sort is sent as one message instead of a click
per stack.

`PayloadTypeRegistry.serverboundPlay()` and `clientboundPlay()` register the
channels; `ServerPlayNetworking.canSend` answers whether the other side has the
mod, which decides between the message and the click path.

## Environment metadata

A version is published as `client_only_server_optional` once a server half
exists, and as `client_only` until then. Until a server half exists, `client_only`
is the truth: nothing in the mod runs on a server.

## Order

Compact mode, sort on open and family editing are independent and need no
server. Managed deposit and one-message sorting share the server half, and the
environment metadata follows them.
