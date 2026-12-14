# Managed deposit

Managed deposit chooses where items moved from the player's inventory into
storage land. Transfers back to the player keep their original behavior.

## Modes

The table describes the default behavior, with **Differential sorting on deposit**
turned off. The opt-in whole-box path below leaves these fallback modes intact.

| Mode | Shift-click and Shift-drag into storage | Mouse Tweaks wheel push into storage |
| --- | --- | --- |
| Off (`OFF`, default) | Unchanged | Unchanged |
| Direct placement only (`PERFORMANCE`) | Direct placement with a supporting server; otherwise unchanged | Direct placement without needing server support |
| Allow follow-up sorting (`ALWAYS`) | Direct placement with a supporting server; otherwise sort once after the transfer gesture ends and the cursor is empty | Direct placement without needing server support |

Direct placement reads the current regions. It refills matching stacks, then
uses free cells in regions holding the same group. Only after that can it claim
an empty region. It does not rearrange existing items or compact groups just
because a stack is arriving. Without a suitable destination, the original
transfer runs.

## Transfer boundaries

Minecraft and Mouse Tweaks both send `QUICK_MOVE` through the container screen
for Shift transfers. Bento Sort intercepts that action, not the physical mouse
press, so the screen retains its normal click and double-click handling.

Mouse Tweaks decides how many items to push with the wheel and issues the clicks
itself. Bento Sort replaces only the target list, and only when the planned slots
can take the whole requested amount. Withdrawals, crafting output and custom
Mouse Tweaks slot rules are left alone. The layout excludes guarded cells.

Both hooks are client-side. The wheel hook applies only when Mouse Tweaks is
installed and exposes the expected method signature.

## Server authority

A server accepting a direct Shift deposit checks the current menu, source
ownership, and the slots that can accept the stack. A partial move leaves the
remainder at its source.

Peers that support prediction let each transfer see the slots updated by the
previous one without a round trip. A server with region verification checks the
source and the full contents of each destination region, including empty cells.
It refuses a stale region and syncs the menu without applying the move. Older
peers use their existing channels without region verification.

## Differential sorting on deposit

**Differential sorting on deposit** (`differentialSort`) is off by default.
Enable it with a non-Off managed-deposit mode to arrange a supported native
27/54-cell chest for each eligible Shift deposit. The client and server both need
the new capability. An old server or a client-only connection keeps the modes
above; unsupported menus also keep their existing route.

One operation reads the whole storage area and the complete incoming stack,
then uses the same family, compression, width and compact rules as a whole-box
sort. It changes only cells that differ from that target and empties the source
only when the complete stack fits. It does not first insert items into a buffer.

With **Bundles and shulker boxes stay where they are** enabled, cells already
holding those items stay fixed. A protected item arriving from the inventory is
not a frozen storage cell before it lands. Frozen cells, empty cells and cells
without changes still belong to the server's validation read set.

Wheel pushes, withdrawals, manual sorting and sort-on-open retain their own
entrypoints. Shift-click, double-click and supported Mouse Tweaks Shift-drag use
the same `QUICK_MOVE` path. Before a capability offer arrives, an unclaimed input
uses the existing mode rather than pretending to be a whole-box transfer.

### Capacity and Always deposit

**Always deposit** (`alwaysDeposit`) is also off by default. It is considered only
when the complete-stack layout confirms that the stack does not fit:

| Always deposit | Confirmed insufficient capacity |
| --- | --- |
| Off | Move nothing and show a capacity notice. |
| On | Run the original Shift transfer once, with no capacity notice or follow-up sort. Minecraft may accept part of the stack or none of it. |

An unsupported scope, unresolved family, busy cursor, stale snapshot, server
rejection or timeout is not a capacity result. A rejected or unconfirmed custom
request never sends another original transfer. If the result is unconfirmed,
reopen the container before trying the whole-box path again.

The client serializes its owned inputs and waits for both the matching receipt
and actual native inventory synchronization. A capacity-only original transfer
renews the menu offer after native full synchronization before admitting the
next queued input. Switching menus or disconnecting cancels the old scope.

## First-player checks

Use a spare test container and retain the items' original counts. These checks
provide real input, compatibility and network evidence; internal core tests and
API inspection do not establish a measured packet or latency improvement.

- With both new options off, compare the three existing modes, wheel pushes and
  withdrawals with the previous version. Also check a server without the mod.
- With differential sorting enabled on both ends, compare the final 27/54-cell
  layout with a manual whole-box sort using the same settings and complete cargo.
- Deposit two different inventory slots rapidly. Check both sources, final cargo,
  actual synchronized layout and absence of repeated transfers.
- Leave room for only part of a stack. With Always deposit off, nothing moves and
  a capacity notice appears; with it on, exactly one original partial transfer
  runs with no notice or follow-up sort. Also try a completely full container.
- Check existing guarded bags/boxes and bags/boxes as incoming items. Verify
  their positions, contents, cursor and total cargo, not just the visible layout.
- Switch containers, interrupt the connection or let another player change the
  chest. A stale or unconfirmed custom operation must not replay the original.
