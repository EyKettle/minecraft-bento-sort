# Bento Sort

Keeps related items together in vertical regions. Press one key to arrange a
container, or use managed deposit to put incoming items where they belong.

[Configuration][config] · [Container scope][containers] · [Managed deposit][deposit] · [Changelog][changes]

[config]: docs/configuration.md
[containers]: docs/menu-kinds.md
[deposit]: docs/managed-deposit.md
[changes]: CHANGELOG.md
[downloads]: https://github.com/EyKettle/minecraft-bento-sort/releases
[modrinth]: https://modrinth.com/project/iJTD58tC
[fabric]: https://docs.fabricmc.net/players/installing-mods
[fabric-api]: https://modrinth.com/mod/fabric-api
[issues]: https://github.com/EyKettle/minecraft-bento-sort/issues
[license]: LICENSE

## Install

Download a release from [GitHub Releases][downloads] or [Modrinth][modrinth] that
matches your Minecraft version. This branch targets **Minecraft Java Edition
26.3**, **Fabric Loader 0.20.1 or later**, and the matching **Fabric API**.

Put the regular Bento Sort JAR and [Fabric API][fabric-api] in your instance's
`mods` folder, then launch its Fabric profile. See the [Fabric installation
guide][fabric] if you need to set up that profile. Use one Bento Sort version at a
time; a sources JAR is for developers, not installation.

Container sorting works with Bento Sort on the client alone. Installing it on a
server also supplies managed-deposit capabilities to compatible clients.

Cloth Config supplies the settings screen; Mod Menu supplies its mod-list button.
Both are optional, and commands or the configuration file remain available
without them. Mouse Tweaks is optional and adds supported Shift-drag and wheel
integration.

Bento Sort 0.3.1 includes differential sorting on deposit and Always deposit.
See the [changelog][changes] for version-specific changes.

## Start sorting

- Press `R` to sort the selected container.
- Press `Ctrl+R` to sort the region under the pointer.
- Change both bindings in Minecraft's Controls screen.

The layout fills regions vertically. By default it keeps item kinds apart while
space allows, then folds related kinds into families or category groups when
necessary. [Configuration][config] controls the region widths, compacting and
family rules.

The bundle and shulker-box guard keeps those items in place by default.
[Container scope][containers] explains working slots, the player's inventory and
modded menus.

## Managed deposit

Managed deposit is off by default. Choose direct placement or follow-up sorting
when you want to arrange incoming items. Differential sorting on deposit in 0.3.1
can arrange a supported chest as each Shift deposit arrives.

Use the [managed-deposit guide][deposit] to choose a mode for your client/server
setup and understand the capacity option.

## Build from source

Use Java 25 and the included Gradle wrapper:

```sh
./gradlew assemble
```

On Windows, use `gradlew.bat assemble`. The installable JAR is in `build/libs/`;
choose the regular JAR rather than the `-sources` JAR.

## Help and license

Report a problem through [GitHub Issues][issues], including your Minecraft,
loader and mod versions and the action that produced it. Remove private details
from any logs you choose to share.

Bento Sort is distributed under the [MIT License][license].
