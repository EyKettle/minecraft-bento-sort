# Managed deposit

Where a shift-click puts a stack, and the two paths that decide it.

## What the player gets

With managed deposit on, shift-clicking a stack from the player's inventory
into a container puts it in the region its item belongs to instead of the first
free cell. A deposit then needs no sort afterwards.

The other direction is left to the game. A shift-click on a container slot moves
a stack towards the player, where vanilla fills the hotbar before the main
grid; taking that over would change which cells a player has learned to expect.

## Why the destination is not the client's to choose

The client sends `ContainerInput.QUICK_MOVE` and nothing else;
`AbstractContainerMenu.clicked` calls `quickMoveStack`, and that answer is the
destination. So a plain client cannot choose where a shift-click lands.

It can choose in two other ways: send a different message that the server acts
on, or move the stack again once it has landed.

Only deposits are redirected. A withdrawal is still placed by vanilla.

## The decision

`DepositRoute` answers which of the three a shift-click takes, from two facts:
whether the other side has this mod, and whether the player turned managed
deposit on.

- `SERVER` — the other side has the mod. The client sends `DepositRequest`,
  naming the container, the stack's slot and the cells to try in order; the
  server places it in one step. No second pass and no visible intermediate.
- `CLIENT` — the other side does not have the mod. The vanilla click happens,
  then a sort of the region moves the stack to where it belongs. A moment of
  wrong position is the price of working on a server without the mod.
- `VANILLA` — managed deposit is off. Nothing about the click changes.

## Why the server needs no patch

The server does not have to make `quickMoveStack` smarter, because the client
never sends `QUICK_MOVE` on the `SERVER` route. It sends a request naming the
cells, and the server puts the stack in them. `ChestMenu.quickMoveStack` is
never called, so there is nothing to patch and no Mixin in the mod at all.

## What the server checks

The request crosses a trust boundary: it is a client asserting what should
happen to a container. Before acting the server requires that

- the container id is the one the player currently has open, and
- every named cell is a slot of that container's own slot range, and
- the named stack is still in the slot the client named it from.

A request that fails any of these is dropped without a reply. Failing closed
means a client that is confused, out of date or hostile cannot move an item the
player did not put there.

## What must not change

- Vanilla shift-click behaviour on the `VANILLA` route.
- The R and Ctrl+R paths, which do not depend on how a shift-click lands.
- The direction a managed shift-click works in. Only a stack leaving the
  player's own inventory is managed. A shift-click on a container slot moves a
  stack *towards* the player, and vanilla fills the hotbar first; arranging the
  player's inventory would break that habit, so that direction stays vanilla.
