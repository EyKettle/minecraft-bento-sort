# What a screen is

A screen with slots in it is one of four things, and only one of them is something
this mod may rearrange. Deciding which is the first thing every path asks, so the
answer comes from one place.

## The four

| Kind | What it is | What this mod does |
| --- | --- | --- |
| Storage | A chest, barrel, shulker box, hopper, dispenser, dropper | Sort it |
| Crafting | A grid or a set of inputs whose order means something | Leave it alone |
| Player's own | The inventory screen, and the creative item picker | Sort it, hotbar and offhand excepted |
| Unknown | A menu from another mod that names no type | Sort it if the player allowed that, otherwise leave it alone |

## Where the answer comes from

A menu declares its type, and the type is a registry entry, so its name is data the
game itself publishes. `MenuType` holds twenty-five of them, and each one is already
classified by what the game does with it:

- Storage: `generic_9x1` through `generic_9x6`, `generic_3x3`, `shulker_box`, `hopper`.
- Crafting: `crafting`, `crafter_3x3`, `anvil`, `smithing`, `grindstone`, `loom`,
  `cartography_table`, `stonecutter`, `enchantment`, `merchant`, `beacon`,
  `brewing_stand`, `furnace`, `blast_furnace`, `smoker`, `lectern`.

That list is not a copy of a decision made elsewhere: it is the registry's own
membership, and a menu this mod has never seen cannot join it by accident. What the
table adds is the classification, which the registry does not carry.

Two menus name no type at all — the player's inventory screen and the creative item
picker. Both build with a null `MenuType`, and asking either one for its type throws.
They are also the only two that do, so "no type" is not a shrug: it identifies the
player's own inventory, which the player may sort but which no other screen in the
game is.

A menu whose type is not in the table belongs to another mod. Its slots are usually a
container, since that is what a mod's machine mostly is, and it is sorted on that
assumption — but the assumption is the player's to make, which is why the setting
exists and why it is on by default.

## Which container of a screen

A storage screen holds two containers: the block's, and the player's. A player
sorting a chest means the chest, so the container is the one under the pointer, or —
with the pointer over nothing — the one that is not the player's.

The player's own inventory screen holds two containers as well, and one of them is a
crafting grid. Pointing at that grid does not make it the target: the screen is the
player's inventory, so the inventory is what gets sorted.

The slots that take part in a player's inventory are the twenty-seven main cells. The
hotbar is left out: its order is muscle memory, and rearranging it deletes a position
the player had learned. The offhand slot is left out because it is drawn beside the
armour slots rather than in the grid; including it would turn a rectangle into
something that is not one.

## What ordering the slots means

Some screens hold a container whose slot order is itself an instruction: a crafting
grid, a smithing template, the three input slots of a loom. Those screens are already
excluded by kind, so this mod never has to ask the question a second time. The kind
is the answer, and the slot order is why the kind matters.
