<p align="center">
  <img src="https://i.imgur.com/wrzXhK4.png" width="200px">
</p>

A fork of Schematica for 1.8.9 to bring it up to speed with modern requirements.

> Because not everyone should have to use a client

## Download
Releases are available on [Modrinth](https://modrinth.com/mod/schematica).

There is one jar per mod loader:
- **Forge**: `schematica-mc1.8.9-<version>-forge.jar`
- **[Ornithe](https://ornithemc.net/)**: `schematica-mc1.8.9-<version>-ornithe.jar`
  - Requires [Ornithe Standard Libraries](https://modrinth.com/mod/osl) (OSL)
  - Client only
  - Open the configuration GUI with `/schematicaConfig`

## Ethos
This fork aims to bridge the gap between the original mod and the versions often found built into modern clients.

This is achieved by adding many of the same features and improvements while still being distributed as a standalone mod.

## Changes
- New "Change State" option
  - When enabled, printer will automatically interact with certain blocks to change their state if necessary
  - This works for: Repeaters, Comparators, Levers, Doors, Trap Doors, Fence Gates
- New "Arrow Key Move" option
  - When enabled, the arrow keys can be pressed to horizontally move the current schematic
  - While sneaking, the up and down arrow will move the schematic vertically
- New "Persist Schematic" option
  - When enabled, disconnecting will not unload the current schematic
- New custom configuration GUI
  - Data is now stored as `.json` instead of `.cfg`
- New `/schematicaConfig` command
  - Opens the configuration GUI without needing to go through the FML mod list
- All changes up until 1.12.2 (the final version) backported to 1.8.9
- `LunatriusCore` is now built-in
- The no longer functional version checking has been removed

## Building
Requires JDK 25 to run Gradle. The Java 8 and 21 toolchains used to run and compile the mod are downloaded if missing.

```bash
./gradlew build                     # jars end up in versions/<minecraft>/build/libs/
./gradlew :1.8.9:forgeRunClient     # launch a development client with Forge
./gradlew :1.8.9:ornitheRunClient   # launch a development client with Ornithe
```

The jars ending in `-dev` are not meant for playing. The development clients use `run/<loader>` as their game directory.

The Forge client starts offline by default. To log in with [DevAuth](https://github.com/DJtheRedstoner/DevAuth), pass the name of an account from its config: `-Pdevauth.account=main`