![banner.png](assets/banner.png)

> [![Discord](https://img.shields.io/discord/1021703635178115122?style=for-the-badge&logo=discord&label=Discord&labelColor=black&color=lightblue)](https://discord.gg/wjPt4vEfXb)
> [![Modrinth](https://img.shields.io/modrinth/dt/mEEGbEIu?style=for-the-badge&logo=modrinth&label=Modrinth&labelColor=black&color=green)](https://modrinth.com/mod/pandalib)
> [![Curseforge](https://img.shields.io/curseforge/dt/975460?style=for-the-badge&logo=curseforge&label=Curseforge&labelColor=black&color=red)](https://www.curseforge.com/minecraft/mc-mods/pandalib)
> [![GitHub](https://img.shields.io/github/downloads/PandaDap2006/PandaLib/total?style=for-the-badge&logo=github&label=Github&labelColor=black&color=white)](https://github.com/PandaDap2006/PandaLib)
>
> [![Fabric API](https://img.shields.io/badge/Fabric%20API-REQUIRED%20for%20Fabric-1?style=for-the-badge&labelColor=black&color=gold)](https://www.curseforge.com/minecraft/mc-mods/fabric-api)

## About:

PandaLib is a library mod for Minecraft that provides various APIs and utilities to simplify mod development.

The library is written in Kotlin, and some APIs might not be fully supported by Java.

### Current Features:

- Config API
  - Premade formats: JSON
- Jetpack Compose like UI API (Experimental)
- Networking API
  - Play phase support
  - Configuration phase support
- Embedded libraries
	- Embedded Kotlin libraries
		- Kotlin Standard Library v2.4.21
		- Reflect v2.4.21
		- Coroutines v1.11.0
		- Serialization v1.13.0
          - Json
          - Cbor
		- IO v0.9.3
          - Bytestring
		- DateTime v0.8.0

### Future Features:

- Config Serializers (TOML, YAML, XML, Properties)
- Config Menu API
- Common Config Synchronization
- Wiki / Docs

---

## Supported Versions

| Support tier     | Game version | Updates                           | Release policy                                                                                                |
|------------------|-------------:|-----------------------------------|---------------------------------------------------------------------------------------------------------------|
| **Current**      |         26.2 | New features and bug fixes        | Updated whenever releases are ready. Builds may contain issues, which will be addressed in later updates.     |
| **Stable (LTS)** |       1.21.1 | Bug fixes and stabilised features | Bug fixes are prioritised. New features are added only after they have been tested and stabilised in Current. |
| **Maintenance**  |       1.20.1 | Bug fixes only                    | No new features. Updates are limited to important bug fixes and compatibility fixes.                          |

Support moves from **Current** → **Stable** → **Maintenance** as newer game versions become established.

- **Current** targets the latest Minecraft version.
- **Stable** targets the most widely adopted older Minecraft version.
- **Maintenance** targets the previously widely adopted Minecraft version.
- Support is not tied to a fixed release schedule; updates are published when they are ready.

---

## UI hot reload (development only)

UI code can be reloaded while the game runs: save a `.kt` file and the open UI is rebuilt from freshly compiled
code. It is off unless you opt in, and it never turns on outside a development environment.

1. In your mod's client init call `HotReloadUi.init(MyMod::class.java)` (or `HotReloadUi.init()`), or start with
   `-Dpandalib.ui.dev=true`. The sources next to that class are watched.
2. Add `kotlin-compiler-embeddable` to your dev runtime classpath (the test mod runs already have it).
   If your sources use `@Serializable`, also add `kotlin-serialization-compiler-plugin-embeddable`.
3. To pass lambdas as screen or HUD content (`ComposableScreen(title) { MyContent() }`), compile your mod with
   `-Xlambdas=class`:

   ```kotlin
   kotlin {
       compilerOptions.freeCompilerArgs.add("-Xlambdas=class")
   }
   ```

   Without it a lambda cannot be found again after a recompile and is left as it is (the log says so); a function
   reference, `ComposableScreen(title, content = UiScope::MyContent)`, works either way.

Only whitelisted packages (and their subpackages) are recompiled and swapped. Set them with
`-Dpandalib.ui.dev.packages=com.example.mymod.ui,com.example.mymod.screens` or `HotReloadUi.include(...)`; without
either, it is the `ui` package next to the anchor class. In this repository the Gradle property
`pandalib.ui.dev.packages` (see `gradle.properties`) is passed to the runs, and defaults to
`<group>.<archive name>.ui`. To do the same in your own build, add that system property to your run configurations.

Changed files are compiled in-process and loaded in a fresh class loader; `remember`ed values survive. State in
`object`s survives only if they are outside the whitelisted packages. Only Kotlin files are recompiled.

While it works, the dev indicator shows a spinner (on screens, and on the HUD only while busy or after an error).
On PandaLib screens, click it for the dev menu: recompile all, restart, reset state, **inspect element**
(click a component to open its source line in your IDE, Shift-click to copy it, Alt-click for the caller),
layout bounds and auto-reload. While inspecting, the UI ignores clicks, keys, scrolling and hover; Esc or a
right-click leaves inspect mode. A compile error turns the indicator red and shows up under "Last error" in the
menu. Jumping to a line works with a running IntelliJ IDEA without any setup. For another editor, set the Gradle
property `pandalib.ui.dev.editor` (outside this repository, pass it as a system property) to a command with
`{file}` and `{line}` placeholders, for example `code.cmd -g {file}:{line}`. The `file:line` is also copied to the
clipboard and logged.

## Advertisement:

> ### Thanks to **Kinetic Hosting** for supporting this project
> [![Partner Banner](https://github.com/ThePandaOliver/ThePandaOliver/blob/main/assets_for_readme/Support/kinetic_hosting_banner.png?raw=true)](https://billing.kinetichosting.com/aff.php?aff=476)
>
> Every purchased server via my [affiliate link](https://billing.kinetichosting.com/aff.php?aff=476) will help support me and my work.

## License

The project is licensed under the GNU LGPLv3
