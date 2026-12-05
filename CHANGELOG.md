# Changelog

Every release has a heading here, and the release workflow refuses to build a tag
that does not have one. The section under a heading is what the GitHub Release
shows, so it is written for a player deciding whether to update rather than as a
list of commits.

## [0.1.0] — 2026-12-05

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

### Notes

- Cloth Config and Mod Menu are optional. Without them the mod sorts and the
  commands work; the settings screen and the mod-list button are what they add.
