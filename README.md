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

## UI preview (development only)

See a UI without starting the game. Mark a function with `@UiPreview` and open the preview window:

```kotlin
@UiPreview("Config screen", width = 480, height = 270)
fun UiScope.ConfigScreenPreview() { ConfigScreenContent(sampleConfig) }
```

In this repository: `./gradlew :pandalib-common:uiPreview`. The window redraws the UI whenever you save a file
(recompiled in-process) and keeps `remember`ed values. Lambdas passed as content survive an edit if the code is
compiled with `-Xlambdas=class`.

**The previewed UI must not use game code.** The UI library is split so that this is natural:

- `pandalib-ui-core` has no Minecraft at all: layout, state, components and drawing through an interface. It has its own
  `UiText` (colours and bold), `UiId` (resource names), `UiItem` and `UiCursor` where the game would use `Component`,
  `Identifier`, `ItemStack` and cursor types.
- `pandalib-ui-common` and the loader modules are the Minecraft platform: screens, HUD, container slots and the game's
  renderer. `import dev.pandasystems.pandalib.ui.minecraft.*` gives `Component.toUiText()`, `Identifier.toUiId()` and
  `ItemStack.toUiItem()` for the game side.
- `pandalib-ui-preview` draws the same UI with Java2D.

Nothing is filtered out: game classes compile and load in the preview, so game code that needs no running game, such as
`Mth`, just works. Code that does need one (`Minecraft.getInstance()`, registries, a level) fails, and the error card says
which game call it was and where in your UI it came from. To leave such parts out on purpose, check `isPreview` (from
`dev.pandasystems.pandalib.ui.preview`) and draw a placeholder. Keep game access in a view model that the UI only knows as
an interface, and pass a mock one in the preview. `-Dpandalib.ui.preview.hideGame=true` makes the preview refuse game
classes outright. Put the code that builds the
real screen in a separate file, as the test mod does (`UiShowcaseScreenFactory.kt`).

Hot reload inside the running game was removed in favour of this; it lives on the `feature/ingame-hot-reload` branch.

The preview is its own dependency, `pandalib-ui-preview`, so it is not part of the mods you ship. It brings
`kotlin-compiler-embeddable` and the serialization compiler plugin with it. Only `@UiPreview` itself lives in
`pandalib-ui`. Add it to a dev-only configuration and a task that runs it:

```kotlin
val uiPreview by configurations.creating { extendsFrom(configurations.runtimeClasspath.get()) }
dependencies { uiPreview("dev.pandasystems.pandalib:pandalib-ui-preview:<version>") }

tasks.register<JavaExec>("uiPreview") {
    classpath = sourceSets["main"].output + uiPreview
    mainClass.set("dev.pandasystems.pandalib.ui.preview.window.UiPreviewMain")
    jvmArgs("--sun-misc-unsafe-memory-access=allow") // silences a warning from the embedded Kotlin compiler on Java 24+
}
```

`--args="--preview Name"` opens a given preview first; `--args="--png out.png"` draws it into a file without a window,
which also works in CI.

In the window:
- **Size, zoom and background** can be changed; a preview can set its own size.
- **Interact** on: clicks, drags, scrolling and typing reach the UI. Off: hover and click an element to inspect it.
- **Inspector**: the element tree with sizes and where each was written; double-click an element (or "Open in IDE")
  to jump to its source line. "Layout bounds" outlines every element.
- **Simulated input**: select an element, then Hover, Press, Release or Click act on it; "Let go" stops holding
  the pointer.
- **Animations**: Pause, Step one frame, Speed from 0.1x to 2x, and Restart to replay from the beginning.
  This controls animations built on `animate*AsState`; timers inside `LaunchedEffect` use real time.
- **Screenshot** saves a PNG and copies it.

It draws with Minecraft's own font and textures, so it is close to the game but not pixel-identical: only ASCII text,
no text effects other than colour and bold, item icons are the flat item textures (blocks show a stand-in), and item
tooltips and sounds are not shown.

## Advertisement:

> ### Thanks to **Kinetic Hosting** for supporting this project
> [![Partner Banner](https://github.com/ThePandaOliver/ThePandaOliver/blob/main/assets_for_readme/Support/kinetic_hosting_banner.png?raw=true)](https://billing.kinetichosting.com/aff.php?aff=476)
>
> Every purchased server via my [affiliate link](https://billing.kinetichosting.com/aff.php?aff=476) will help support me and my work.

## License

The project is licensed under the GNU LGPLv3
