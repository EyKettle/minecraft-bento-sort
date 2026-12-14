# Configure Bento Sort

Client settings control the layout and incoming-item behavior. Use the settings
screen, client commands, or `config/bento-sort.json` in your Minecraft instance.

[Project and installation][readme] · [Container scope][containers] · [Managed deposit][deposit]

[readme]: ../README.md
[containers]: menu-kinds.md
[deposit]: managed-deposit.md
[changes]: ../CHANGELOG.md

## Choose an entrypoint

- With Cloth Config installed, `/bentosort config` opens the settings screen.
  Mod Menu also provides a button when installed.
- `/bentosort` client commands change individual settings. Use command completion
  to see the available commands and values.
- Edit the JSON file for resolver, tag and ordered-family configuration, then use
  `/bentosort reload` to read it. Close the settings screen before editing the
  file externally so its selections do not replace your edits on save.

Settings apply to the current client session. Saving also attempts to persist
them; if persistence fails, the current session can still use the choices while
the previous file is retained. Correct the reported file problem before relying
on the new choices after a restart.

## Layout and behavior settings

| JSON key | Default | Effect and values |
| --- | --- | --- |
| `widthPolicy` | `GREEDY` | `GREEDY` uses full three-column regions and a leftover; `EVEN` trades a three-plus-one remainder for two two-column regions. |
| `pace` | `INSTANT` | `INSTANT` sends the plan's clicks in one game tick; `PACED` spreads them at one per tick. |
| `compact` | `AUTO` | `AUTO` folds only when needed for space; `FAMILY` starts with family grouping; `ALL` starts with the tightest tag/category grouping. These are starting levels, not a limit on folding when space is short. |
| `sortOnOpen` | `false` | Sort a container on a genuine opening. |
| `depositMode` | `OFF` | `OFF`, `PERFORMANCE` or `ALWAYS`; choose the incoming-item behavior in the [managed-deposit guide][deposit]. |
| `sortUnknownMenus` | `true` | Allow eligible unknown modded menus; working/recipe areas remain governed by [container scope][containers]. |
| `guardBundles` | `true` | Keep occupied bundle and shulker-box cells fixed. With it off, they participate as movable items. |
| `resolvers` | `["name"]` | Enable `tag`, `table` and/or `name` family resolution. |
| `tagPrefixes` | `[]` | Ordered prefixes used by enabled tag resolution. |
| `families` | `[]` | Ordered named families and their ordered item/tag selectors. |
| `differentialSort` | `false` | **Unreleased:** arrange the whole supported chest for Shift deposits. |
| `alwaysDeposit` | `false` | **Unreleased:** use the original Shift transfer when the complete incoming stack does not fit. |

The last two options describe the [unreleased branch][changes]. They take effect
through managed deposit, not the Off mode.

For region widths, a seven-column container is `3/3/1` with `GREEDY` and `3/2/2`
with `EVEN`. Grouping does not make distinct item data merge: differently named,
colored or otherwise different stacks can share a family while remaining
separate stacks.

## Common commands

Values are case-insensitive; boolean arguments use `true` or `false`.

```text
/bentosort width even
/bentosort pace paced
/bentosort compact family
/bentosort sort-on-open true
/bentosort deposit-mode always
/bentosort config
/bentosort reload
```

The unreleased branch also accepts:

```text
/bentosort differential-sort true
/bentosort always-deposit true
```

## Define families

Enabled resolution has fixed priority: tags, the written table, then built-in
and name-based families. The `resolvers` array selects the enabled sources; its
written order does not change that priority. Name resolution includes built-in
families such as maps, banners and workstations before its name fallback.

To use your written families directly, enable `table` and place earlier
families and selectors first. An item matching several entries uses the first
matching entry. Item and tag selectors can use `*` and `?`; a tag selector
starts with `#` and depends on the tags loaded by your instance.

This example starts at family grouping and puts iron and copper ingots in the
written `metals` family:

```json
{
  "compact": "FAMILY",
  "resolvers": ["table", "name"],
  "families": [
    {
      "id": "metals",
      "members": ["minecraft:iron_ingot", "minecraft:copper_ingot"]
    }
  ]
}
```

Missing settings keep their defaults. Invalid settings or family entries are
reported while readable parts remain usable; fix the reported parts and reload.
The saved file uses the JSON keys above.
