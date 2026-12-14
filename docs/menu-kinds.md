# Containers and sorting

Bento Sort chooses an eligible storage or inventory area, so a recipe's working
slots keep their purpose.

[Configuration][config] · [Managed deposit][deposit]

[config]: configuration.md
[deposit]: managed-deposit.md

## Eligible areas

| Area | Behavior |
| --- | --- |
| Storage, such as a chest, barrel, shulker box, hopper, dispenser or dropper | Sort the storage area. |
| Player inventory | Sort the twenty-seven main inventory cells; the hotbar, armor and offhand keep their positions. |
| Known crafting and working interfaces | Leave their recipe, input and output layout to Minecraft. |
| Unknown modded menu | Sort an eligible area when `sortUnknownMenus` is enabled; otherwise leave it to the menu. |

Minecraft's known crafting tables, crafters, furnaces, anvils, smithing, brewing,
trading and other working interfaces are outside the rearrangement area. A
furnace item stored in a chest is ordinary cargo; it is different from the
furnace's working screen.

The creative item palette is not the player's storage. Sorting the player's
inventory uses its eligible inventory cells, not the palette or crafting grid.

## Choose the target

Point at storage or the player's inventory to select that container for `R`.
With the pointer over no slot, an external storage screen defaults to storage.
`Ctrl+R` selects the region under the pointer.

On the player's own inventory screen, the target is the main inventory grid.
Pointing at its crafting cells does not turn them into storage.

## Modded containers

The unknown-menu option is permission to consider an eligible area, not a promise
that every custom menu is supported. Bento Sort needs identifiable storage and
slot layout. A custom menu's name does not establish which of its slots are safe
to rearrange.

The optional differential-deposit path has a narrower native 27/54-cell chest
scope than manual sorting. See [managed deposit][deposit] for its capabilities
and fallback modes.

The bundle/shulker-box guard fixes occupied cells rather than removing their
regions from the layout. Other items can still use the region's remaining
eligible cells.
