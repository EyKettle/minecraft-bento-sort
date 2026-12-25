# Managed deposit

Managed deposit chooses where items transferred from the player's inventory
into storage land. Choose a mode for your client/server setup; wheel integration
also depends on Mouse Tweaks.

[Configuration][config] · [Container scope][containers] · [Project and installation][readme]

[config]: configuration.md
[containers]: menu-kinds.md
[readme]: ../README.md
[changes]: ../CHANGELOG.md

## Choose a mode

With differential sorting off, these modes apply:

| Mode | Shift-click, double-click and supported Shift-drag into storage | Mouse Tweaks wheel push |
| --- | --- | --- |
| Off (`OFF`, default) | Original behavior | Original behavior |
| Direct placement only (`PERFORMANCE`) | Direct placement with a supporting server; original transfer without it | Direct placement without server support |
| Allow follow-up sorting (`ALWAYS`) | Direct placement with a supporting server; one follow-up sort after the gesture ends and the cursor is empty without it | Direct placement without server support |

Direct placement refills matching stacks, then uses free cells in regions holding
the same group, and then an empty region. It uses the current regions rather than
rearranging the existing items. If it cannot find a suitable destination, the
original transfer handles the input.

Mouse Tweaks controls the amount pushed by its wheel. Bento Sort supplies a target
list when the planned slots accept that amount. See [container scope][containers]
for working slots and the guard.

## Differential sorting on deposit

This option is available in [Bento Sort 0.3.1][changes].

Enable **Differential sorting on deposit** (`differentialSort`) to arrange the
whole chest as each Shift deposit arrives. It is off by default and needs a
non-Off managed-deposit mode plus compatible client/server support.

One layout uses the chest's contents and the complete incoming stack. It follows
the same family, compression and width settings as manual whole-box sorting,
and applies only the cells that differ. A successful complete-stack deposit
empties its source.

The bundle/shulker-box guard fixes cells already holding protected items. The
region still participates in the layout. An incoming protected item gets its
position when it lands; with the guard off, these items participate as movable
cargo.

### Capacity and Always deposit

**Always deposit** (`alwaysDeposit`) is off by default. It selects the behavior
when the whole incoming stack does not fit:

| Always deposit | Result |
| --- | --- |
| Off | Keep the items in place and show insufficient capacity. |
| On | Use the original Shift transfer once. Minecraft chooses how much fits and where it lands. |

That original transfer handles the operation rather than starting a further
Bento Sort rearrangement. It may accept part of the stack or none of it.

A changed chest or a rejected/unconfirmed transfer is not a capacity decision.
The game updates the actual contents; Bento Sort does not add another Shift
transfer.

## Capabilities and input scope

Manual sorting works on the client alone. Basic direct Shift placement uses a
supporting server's existing deposit capability. Differential sorting requires
the new capability on both ends and a supported native 27/54-cell chest.

On older servers or in unsupported containers, the modes above still apply.
They also apply while Bento Sort checks server support or when you are
carrying an item on the cursor. Differential sorting requires an empty cursor.

Shift-click, vanilla double-click and supported Mouse Tweaks Shift-drag share the
quick-transfer entrypoint. Wheel pushes use direct placement rather than the
whole-box differential option. Transfers back to the inventory retain their
usual route.

Each differential deposit uses the contents after the previous one finishes and
the game updates the menu. Switching containers ends the previous chest's
sequence. The server checks the items and available space before applying a
layout; changed contents cancel the old plan.

If a transfer cannot be confirmed within 100 client ticks, Bento Sort drops
the pending inputs and requests a fresh view of the chest. It never repeats
the original transfer on a timeout.
