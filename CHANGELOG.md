# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/2.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Fixed

- Creative catalogue tabs are excluded from sorting; the creative inventory tab still sorts the player's main inventory.
- Manual sorting from known crafting screens now targets the player's main inventory and leaves the work slots alone.
- Sorting ignores shortcuts while a text field has focus and uses the correct
  inventory slots on the creative inventory tab.
- Repeated sorts keep named and damaged variants in place across columns.
  Merging partial stacks skips stacks that are already full.
- Sorting skips grids that expose one cell twice or report incompatible stack
  limits. Direct deposits leave excess items in the source.
- Differential deposits recover from missed confirmations without repeating
  transfers. Failed slot writes attempt to restore the original stacks before
  the chest publishes its changes.

## [0.3.1] - 2026-12-15

### Added

- Opt-in differential sorting for Shift deposits into a supported native chest,
  using the same whole-box layout settings as manual sorting.
- An independent Always deposit option that uses the original Shift transfer
  when the complete incoming stack does not fit. Both options default to off.

### Fixed

- More consistent paced click timing and grouping for stacks with equal item data.
- Container selection handles reordered slot layouts and distinguishes the player
  inventory from unknown modded menus.
- Bundles can be moved with the guard off while keeping their contents.
- When saving a setting fails, commands and the settings screen report the error;
  the new choice remains usable for that session.

## [0.3.0] - 2026-12-08

### Added

- Managed deposit now supports Shift-drag and wheel pushes with the optional
  Mouse Tweaks mod, as well as vanilla Shift-double-click. Wheel pushes can land
  directly without server support.
- Built-in families for maps, banners, workstations, beds, candles, dyes, wool,
  and carpets. The family table also accepts `*` and `?` in item and tag names.

### Changed

- Sorting keeps related stacks together across columns when space allows,
  without increasing the compression level just to avoid a split.
- Setting choices now appear in English and Chinese. Managed deposit distinguishes
  direct placement from follow-up sorting; existing configuration values and
  commands still work.

### Fixed

- Direct deposits use the container's current regions rather than the positions
  of a hypothetical full sort. A supporting server checks that destination
  regions have not changed before moving items.
- Furnace, blast furnace, and smoker items can be sorted while the bundle and
  shulker-box guard is on.
- Tags in the family table now match their items, with the first matching family
  taking precedence.

## [0.2.3] - 2026-12-06

### Fixed

- Sorting a container that held a bundle could lose items: the game hands a bundle
  whatever stack is clicked onto it instead of swapping, so the sort put stacks
  inside the bundle and left the cells they were meant for empty. A slot holding a
  bundle or a shulker box now stays where it is, and the rest of the container is
  arranged around it. On by default; turn it off with `guardBundles` in
  `config/bento-sort.json`, `/bentosort guard-bundles off`, or the settings screen.
- A family's members kept the order they were written in. Listing an item before a
  tag was rewritten to put the tag first the next time the settings screen saved,
  so a player's own line came back changed.

## [0.2.2] - 2026-12-06

### Fixed

- A shift-click did nothing. Minecraft 26.3 renumbered the mouse buttons,
  and the click this mod takes over was still recognised by the old number,
  so no click ever reached it and every shift-click went to the game instead.
  Managed deposit works again, in any of its three modes.

## [0.2.1] - 2026-12-06

### Fixed

- The player's own inventory screen could not be sorted. A screen's kind is now
  read from the menu it declares rather than from a list of names that treated
  every unrecognised screen as off limits; the inventory screen declares no type
  at all, which read as "not storage" and locked the player's own grid.
- Opening a chest and then working in the player's own inventory rearranged that
  chest once per click. The gate that decides when an opened container has settled
  belonged to the client rather than to the screen, so picking a stack up and
  putting it back re-armed it.
- The tightest compressing level did nothing on a fresh install. It read the same
  tag-prefix list the family resolver does, which is empty until a player writes
  one; it now falls back to the game's own category pages.
- A sort that starts by opening a container no longer says "already arranged"
  every time. Only a failed sort the player asked for reports anything.

### Added

- Sort-on-open, managed deposit and the tightest compressing level can be switched
  off or changed in the settings screen, with `/bentosort`, or in
  `config/bento-sort.json`.
- A setting for screens this mod does not recognise. On by default, so another
  mod's container works without configuration.

### Changed

- Managed deposit answers one of three modes instead of on and off: `always`
  places a stack where it belongs or sorts after the game placed it,
  `performance` only places it directly and never leaves an intermediate
  position, `off` never touches a transfer. The default is `off`.
- Managed deposit works in one direction only: from the player's inventory into a
  container. The reverse is left to the game, which fills the hotbar before the
  main grid.

## [0.2.0] - 2026-12-06

### Added

- Managed deposit. With it on, a shift-clicked stack goes straight to the region
  its item belongs to instead of the first free cell, so a deposit no longer
  needs a sort afterwards. Off by default; change it in the settings screen, with
  `/bentosort managed-deposit`, or under `managedDeposit` in `config/bento-sort.json`.
- A server half. The mod now loads on a dedicated server, where it answers the
  deposit request a client sends. On a server without it a shift-click still works:
  the vanilla click runs and a sort follows it.
- Compacting, sort-on-open, width policy and click pace join the settings screen,
  alongside the family table that was already there.

### Fixed

- A shift-click inside a crafting table sorted the grid mid-recipe. Every path
  that acts on a container now asks one gate what the open screen allows, rather
  than each path deciding for itself.

## [0.1.1] - 2026-12-05

### Changed

- Sorting finishes in one frame instead of one click per tick. A click is applied
  by the server in order and is never refused for arriving before the previous
  one's reply, so the wait between clicks bought nothing but latency.
- Click timing is yours to set: `instant` sends the whole plan at once and is the
  default, `paced` waits for each click's result. Change it in the settings screen,
  with `/bentosort pace`, or under `pace` in `config/bento-sort.json`.

### Fixed

- The settings screen no longer closes the moment it opens. The chat screen clears
  whatever screen was set while the command ran, so the screen now waits for the
  chat to close first.
- A sort no longer cancels itself on its first click.
- The strip binding reads `Ctrl+R` instead of a bare `R`, which is the key it is
  actually pressed with. A strip sort given a key of its own shows that key alone.

## [0.1.0] - 2026-12-05

### Added

- Sorting a container into three-cell regions, filled down each column before
  moving to the next, so an item never drifts to the far side of a row.
- Families: iron blocks, ingots and nuggets fold into one region when space is
  short, in an order the player writes down.
- Two width cuts: greedy leaves a one-cell leftover column, even trades a three
  for two twos so no column is narrower than two cells.
- Press `R` to sort the whole container, and `Ctrl` with it to sort only the
  strip under the pointer.
- A settings screen for the width cut, reached from the mod list or from
  `/bentosort config`.
- `/bentosort` commands for the family table: `list`, `add`, `remove`, `member`,
  and `reload`.
- A layout configuration file at `config/bento-sort.json`, which is read as far
  as it goes and reports what it could not read instead of failing.
- English and Chinese text.
- Cloth Config and Mod Menu are optional. Without them the mod sorts and the
  commands work; the settings screen and the mod-list button are what they add.

[Unreleased]: https://github.com/EyKettle/minecraft-bento-sort/compare/v0.3.1...HEAD
[0.3.1]: https://github.com/EyKettle/minecraft-bento-sort/compare/v0.3.0...v0.3.1
[0.3.0]: https://github.com/EyKettle/minecraft-bento-sort/compare/v0.2.3...v0.3.0
[0.2.3]: https://github.com/EyKettle/minecraft-bento-sort/compare/v0.2.2...v0.2.3
[0.2.2]: https://github.com/EyKettle/minecraft-bento-sort/compare/v0.2.1...v0.2.2
[0.2.1]: https://github.com/EyKettle/minecraft-bento-sort/compare/v0.2.0...v0.2.1
[0.2.0]: https://github.com/EyKettle/minecraft-bento-sort/compare/v0.1.1...v0.2.0
[0.1.1]: https://github.com/EyKettle/minecraft-bento-sort/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/EyKettle/minecraft-bento-sort/releases/tag/v0.1.0
