# Managed deposit

Managed deposit chooses where items moved from the player's inventory into
storage land. Transfers back to the player keep their original behavior.

## Modes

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
