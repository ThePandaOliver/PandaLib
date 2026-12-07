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

## UI (Compose runtime)

The UI API is built on the real Compose runtime, with its own node tree and rendering. Mods that write UI need the
Compose compiler plugin, at the same version as Kotlin:

```kotlin
plugins {
	id("org.jetbrains.kotlin.jvm") version "2.4.21"
	id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
}
```

```kotlin
class CounterState {
	var count by mutableStateOf(0)
}

@Composable
fun UiScope.Counter(state: CounterState) {
	Button(text = "Count: ${state.count}", onClick = { state.count++ })
}

val screen = ComposableScreen(Component.literal("Counter")) { Counter(state) }
```

Keep state in objects like `CounterState`, owned outside the composition. It then survives closing the screen and a
hot reload; `remember`ed values do not.

## Hot reload

Save a file and see the change in the running game, without a debugger. This is for development only: nothing is active
in a normal client run or in a published mod.

### Setup

Apply the Gradle plugin next to Fabric Loom or ModDevGradle. It is resolved from the same Maven repository as PandaLib,
which therefore has to be listed under `pluginManagement.repositories` too.

```kotlin
plugins {
	id("dev.pandasystems.pandalib.hotreload") version "1.0.0-SNAPSHOT"
}
```

The project's `main` source set is watched. Multi-loader projects list every source set that should reload:

```kotlin
pandalibHotReload {
	watch(sourceSets["main"])
	watch(project(":common").extensions.getByType<SourceSetContainer>()["main"])
}
```

The plugin adds a run called `clientHotReload`, which can be configured in `loom.runs` / `neoForge.runs` like any other
(run directory, source set, arguments). Your other runs are not touched.

### Running

In IntelliJ, run the **Hot Reload** configuration, written to `.run/` when the project is imported (or by the
`hotReloadRunConfigurations` task). It starts the game and the continuous compilation together. From a terminal, use two:

```shell
./gradlew runClientHotReload --configuration-cache
./gradlew hotReloadClasses --continuous --configuration-cache
```

`hotReloadClasses` only compiles and processes resources. The generated run configurations pass the same flags. Without
the [configuration cache](#configuration-cache) every cycle configures the whole build again, which takes seconds, and
the plugin says so in one line.

The run uses [JetBrains Runtime](https://github.com/JetBrains/JetBrainsRuntime), found or downloaded through Gradle
toolchains, so that classes, methods and fields can be added and removed. Downloading needs a toolchain repository such
as the `org.gradle.toolchains.foojay-resolver-convention` settings plugin. Without it the game still starts, but only
changes inside method bodies apply.

### What happens on a reload

- Classes whose bytes changed are redefined in one step, and every UI is created again from the same root content. A
  build that rewrote files without changing them does nothing.
- A toast reports the result and the time from the first changed file to the new UI, such as
  `Reloaded 1 class · 400 ms`. The log has the parts, with the classes redefined out of the class files rewritten:
  `Hot reload: 1/3 classes, detect 120 ms, redefine 220 ms, reinit 0 ms, recompose 60 ms`.
- If UI code then throws, the surface shows the stack trace instead of crashing, and tries again on the next reload.
- Changed files under `src/main/resources/assets` of watched source sets reload the game's resources.
- `HotReload.onReload { }` runs your own setup again, such as reading config or clearing caches. It must be safe to
  repeat.

### Restart-only changes

The toast says "Restart needed" for:

- static initializers: top-level and `companion object` / `object` property initializers
- added or removed enum constants
- changed superclass or interfaces (such a class is not reloaded at all)
- Mixin targets, injection points and new Mixins; Mixin method bodies too, unless Mixin hotswap is on
- anything the JVM refuses to redefine

These are also restart-only, without a warning:

- anything registered once at startup: registries, HUD layers, key bindings, event listeners, commands
- code that already ran, such as initializers of existing objects
- a lambda that is not composable and was handed to a long-living object, if lambdas are added or reordered before it in
  the same file. Reopen the screen, or restart.

### Mixin hotswap

Off by default. Turn it on with the `mixinHotSwap` option below.

### Options

Set in the build script, or with the Gradle property in `gradle.properties` or as `-P`. **The Gradle property wins** when
both are set.

```kotlin
pandalibHotReload {
	disableBuildCacheForReload.set(false)
}
```

| Option | Default | Gradle property | Effect |
|---|---|---|---|
| `configurationCache` | `true` | `pandalib.hotreload.configurationCache` | The generated run configurations pass `--configuration-cache`, and a hot reload build without the cache logs one line. `false` drops both. It does not turn off a cache you enabled yourself |
| `disableBuildCacheForReload` | `true` | `pandalib.hotreload.disableBuildCache` | In builds started with `hotReloadClasses` or `runClientHotReload`, compile, KSP and resource tasks do not use the build cache. Restoring from it rewrites every output file and can cost Kotlin its incremental state. Other builds use the cache as before |
| `verboseTimings` | `false` | `pandalib.hotreload.verboseTimings` | The game logs what happened to each rewritten class file, with timings. Read when the client starts |
| `mixinHotSwap` | `false` | `pandalib.hotreload.mixin` | Also hotswaps Mixin method bodies, with Mixin's agent. Read when the client starts |
| `inspectorView` | `"auto"` | `pandalib.inspector.view` | Where the [UI inspector](#ui-inspector) shows its tree and properties: `auto`, `swing` (a window) or `ingame` |
| `inspectorMode` | as last left | `pandalib.inspector.mode` | How the inspector's window starts: `docked` or `detached` |

The two inspector options set system properties of the same names on the hot reload client. For other runs, set
`-Dpandalib.inspector.view=...` and `-Dpandalib.inspector.mode=...` yourself.

The build cache option covers the watched source sets and `main` of each project that owns one. It applies according to
the requested task names, so write them in full: abbreviations such as `hRC` are not recognised. After changing
`configurationCache`, run `hotReloadRunConfigurations` (or import the project again) to rewrite the run configurations.

### Configuration cache

Hot reload is only fast with Gradle's
[configuration cache](https://docs.gradle.org/current/userguide/configuration_cache.html). A plugin cannot switch it on,
so pass `--configuration-cache` or add this to `gradle.properties`:

```properties
org.gradle.configuration-cache=true
```

The plugin is compatible with it, and your build scripts have to be too. A common failure is a lambda in a build script,
for example in `processResources`, that refers to the script or to `project`, neither of which can be stored. Compute
plain values first and let the lambda use only those, ideally in a convention plugin:

```kotlin
tasks.named<ProcessResources>("processResources") {
	val metadata = mapOf("mod_version" to project.property("mod_version").toString())
	inputs.properties(metadata)
	filesMatching("fabric.mod.json") {
		expand(metadata) // uses a map of strings, nothing else
	}
}
```

## UI inspector

An in-game inspector for PandaLib UI, similar to a browser's developer tools. It works in development environments only,
and must not ship with your mod. Add it to the runtime of your development runs:

```kotlin
val localRuntime by configurations.creating
configurations.runtimeClasspath { extendsFrom(localRuntime) }

dependencies {
	// or pandalib-ui-inspector-neoforge
	localRuntime("dev.pandasystems:pandalib-ui-inspector-fabric:1.0.0-SNAPSHOT") { isTransitive = false }
}
```

### Controls

| Input | Effect |
|---|---|
| F8 (rebindable, under Debug) | Open or close |
| Hover | Highlight the topmost node |
| Click | Pin it |
| Scroll wheel up / left Alt | Go to the parent |
| Scroll wheel down | Go back down |
| Escape | Unpin, then close |
| F9 (rebindable) | Switch between the window and the in-game panel |

F8, F9, Escape and Alt work in the inspector's window too. Opened without a screen, the inspector inspects the HUD and
frees the mouse. While it is open, clicks and scrolling in the game pick nodes instead of reaching the UI.

### The window and the panel

Highlights are always drawn in the game. The tree and properties are in a separate window that docks beside the game
window and follows it. It docks on the right unless you choose another side in the window. While that side has no room
it uses another (right, left, below, above), then the largest free area of any monitor, and as a last resort lies over
the game's edge. It returns to the chosen side once there is room. A side counts as having room if the window is wholly on screen there,
even across two monitors. Using it does not pause the game.

- **Detach** turns it into an ordinary window, and **Dock** brings it back. Closing the detached window closes the
  inspector.
- Mode, chosen side, detached position and docked width are kept in `config/pandalib-inspector.properties` in the run directory.
  Edit `width` there to change the docked width (default 380).
- The in-game panel is used instead on macOS, when AWT is not available, and in exclusive fullscreen with one monitor.
- On Wayland the window is always detached.

Both views have:

- **Boxes:** outlines every node, shading content and padding. Nodes that overflow their parent are red.
- **Flash:** briefly tints nodes that a recomposition touched.
- **Nodes / Calls:** shows the tree as nodes or as composable calls.
- **Pause, Step, Slow:** controls the clock that animations run on, in every UI.
- The timings of the latest hot reloads.
- For the selected node: source line, bounds, constraints, size, padding, update counts, modifiers and parameters.
- **Open in IDE:** opens the line in a running IntelliJ through its built-in server. If IntelliJ rejects the request,
  allow unsigned requests under Settings, Build, Execution, Deployment, Debugger.

After a hot reload the pinned node stays selected, and nodes from the reloaded files are outlined in orange for a moment.

Source lines need the Compose compiler's source information, which the compiler includes by default and the hot reload
Gradle plugin keeps to development builds. Put your UI code outside `dev.pandasystems.pandalib.ui` packages, which the
inspector treats as library code.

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

## Advertisement:

> ### Thanks to **Kinetic Hosting** for supporting this project
> [![Partner Banner](https://github.com/ThePandaOliver/ThePandaOliver/blob/main/assets_for_readme/Support/kinetic_hosting_banner.png?raw=true)](https://billing.kinetichosting.com/aff.php?aff=476)
>
> Every purchased server via my [affiliate link](https://billing.kinetichosting.com/aff.php?aff=476) will help support me and my work.

## License

The project is licensed under the GNU LGPLv3
