# UI rewrite on the Compose runtime: working notes

## Conflicts between the brief and the repository

Each of these was resolved with the option judged safest. Please check them.

1. **Branch point.** The brief says to branch from the default branch (`master`). `master` has no Swing preview and no
   Minecraft-free core: both exist only in the 6 commits of `feature/ui-core-split`, which has `master` as its direct
   ancestor. `rewrite/compose-runtime` was therefore branched from `feature/ui-core-split`. Merging into `master`
   brings those 6 commits with it.
2. **"The library" is one part of the repository.** PandaLib also has config, networking and core modules. Only the UI
   modules are rewritten.
3. **Module names.** `core` in the brief is `pandalib-ui-core` (`ui/core`). `minecraft` is `pandalib-ui-common` plus
   `pandalib-ui-fabric` and `pandalib-ui-neoforge`. `:pandalib-core-*` is an unrelated module and keeps its name.
4. **No `remapJar`.** Minecraft 26.x is unobfuscated and the build uses the non-remapping `net.fabricmc.fabric-loom`
   plugin. The rule "continuous build never packages" applies to `jar`/`shadowJar` instead.
5. **Kotlin is not provided by anything today.** Neither Fabric Language Kotlin nor KotlinForForge is declared, and no
   Kotlin library is bundled (the README's "Embedded Kotlin libraries" claim does not match the built jars). Kotlin and
   coroutines are still not bundled. Whether to declare a hard dependency on FLK/KFF is left open (see Open issues).
6. **Existing Fabric packaging bug.** The published (shadow) Fabric jars contain `META-INF/jars/` but their
   `fabric.mod.json` has no `jars` list, so Fabric Loader would ignore the nested jars. Only the `-dev` jar declares
   them. This has to be fixed for the Compose runtime to ship as jar-in-jar.
7. **Build environment.** There is no `java` on `PATH`; builds were run with `JAVA_HOME` set to a local Temurin 25.

## Project facts

| Item | Value |
|---|---|
| Minecraft | 26.2 (unobfuscated, official names) |
| Loaders | Fabric (loader 0.19.3, API 0.155.2+26.2), NeoForge 26.2.0.59 |
| Gradle plugins | `net.fabricmc.fabric-loom` 1.19-SNAPSHOT (common + Fabric), `net.neoforged.moddev` 2.0.146, `com.gradleup.shadow` 9.6.1, KSP 2.3.14 |
| Gradle / Kotlin / Java | 9.9.2 / 2.4.21 / 25 |
| Convention plugins | `buildSrc`: `pandalib.kotlin`, `.common`, `.fabric`, `.neoforge` |

## Existing public API (before the rewrite)

- **UI functions** are `fun UiScope.X(...)`, plain Kotlin with a custom runtime. `UiScope` offers `remember`, `key`,
  `DisposableEffect`, `LaunchedEffect`, `SideEffect`, `CompositionLocalProvider`, `CompositionLocal.current`,
  `emitNode`, `emitGroup`.
- **Layout:** `Box`, `Row`, `Column`, `Spacer`, `ScrollableColumn`, `LazyColumn`; `MeasurePolicy`, `Measurable`,
  `Placeable`, `Constraints`, `Alignment`, `Arrangement`.
- **Widgets:** `Text`, `Button`, `Checkbox`, `Slider`, `TextField`, `Sprite`, `TextureImage`, `ItemIcon`,
  `LinearProgressIndicator`, dividers, `SlotBox`/`SlotGrid`/`PlayerInventoryGrid`.
- **Modifiers:** padding, size, fill, wrapContent, offset, background, border, clip, drawBehind, drawWithContent,
  pointerInput, clickable, hoverable, cursor, tooltip, focusable, onKeyEvent, onCharEvent, weight, align.
- **State:** own `State`/`MutableState`/`mutableStateOf`/`derivedStateOf`/mutation policies.
- **Rendering:** `DrawScope`/`ContentDrawScope`/`SizedDrawScope`, `renderUiTree`, game-free `UiId`, `UiText`, `UiItem`,
  `UiCursor`; `UiPlatform` globals for font, clipboard and click sound.
- **Surfaces:** `ComposableScreen`, `ComposableContainerScreen`, `ComposableHudHost`, `HudOverlayRegistry`.

### Recomposition before the rewrite

Each `emitGroup` is a `RecomposeScope` that subscribes to the states read while it ran. Invalidated scopes are queued and
re-run top-down in `CompositionHost.recomposeIfNeeded()`, called from layout every frame. Children are matched by
position or `key`, `remember` slots by position plus the calculation's class. No skipping: re-running a scope re-runs
every non-group function in it.

### The preview and what depends on it

- Module `ui/preview` (`pandalib-ui-preview`): Swing window, Java2D renderer, in-process Kotlin recompiler, tests.
- `buildSrc/UiReloadExt.kt` (`uiPreview` task), used by `pandalib/common/build.gradle.kts` along with
  `testmodRuntimeOnly(pandalib-ui-preview)` and `-Xlambdas=class`.
- Version catalog: `kotlin-compiler-embeddable`, `kotlin-serialization-compiler-plugin`.
- Core hooks that exist only for it: `ui/preview/{UiPreview,IsPreview}.kt`, `ui/dev/*` (error card, source traces,
  dev tools), `UiPlatform.isPreview`, `RememberSnapshot` and state carry-over, the guarded mode of
  `ManagedComposition`, `CompositionHost.invalidateAll`.
- Test mod: `UiShowcasePreview`, and a comment in `UiShowcaseScreenFactory.kt`. README section.

## Mapping to the new architecture

| Existing | New |
|---|---|
| `fun UiScope.X()` | `@Composable fun UiScope.X()`. `UiScope` stays as an empty, stable receiver |
| `UiScope.remember/key/DisposableEffect/LaunchedEffect/SideEffect` | `androidx.compose.runtime` functions |
| `UiScope.CompositionLocalProvider`, own `CompositionLocal` | Compose `CompositionLocalProvider`, `compositionLocalOf`, `.current` |
| Own `State`, `mutableStateOf`, `derivedStateOf`, policies | Compose snapshot state |
| `RememberObserver`, `DisposableEffectScope` | Compose's |
| `emitNode` / `emitGroup` | Kept, as `@Composable` wrappers around `ReusableComposeNode` |
| `UiNode`, reconciliation in `UiScopeImpl` | `UiNode` kept; the Compose runtime reconciles through a `UiApplier` |
| `RecomposeScope`, `SlotStorage` | Removed (Compose runtime) |
| `CompositionHost` | Owns a `Recomposer`, `Composition`, dispatcher and frame clock; still does layout |
| `UiFrameClock` + frame listeners | A `MonotonicFrameClock`; animations use `withFrameNanos` |
| `UiPlatform` globals | `CompositionLocal`s (`LocalTextMeasurer`, `LocalTextClipboard`, `LocalTranslator`, `LocalTextures`, `LocalItemRenderer`) defaulting to `UiPlatform` |
| Layout, modifiers, drawing, input, focus | Unchanged library code on the node tree |
| `ComposableScreen` and friends | Same names and constructors, content becomes `@Composable` |
| Preview module and its hooks | Removed, no replacement |

### What cannot be mapped

- **State carried across a code reload for values `remember`ed inside UI code.** Recreating a composition loses them.
  State held outside the composition (owned by the screen) survives; that is the recommended pattern.
- **`recomposeIfNeeded` per-scope semantics.** Compose skips composable calls whose parameters did not change, so a
  non-composable side effect in such a function no longer re-runs with its parent.

## Breaking changes

1. Every UI function and content lambda must be `@Composable`; consumers must apply the Compose compiler plugin.
2. State, effects, `remember`, `key` and composition locals come from `androidx.compose.runtime` (import changes).
   `MutationPolicy` is now `SnapshotMutationPolicy`.
3. `CompositionLocalProvider` and `.current` are no longer members of `UiScope`.
4. Composable functions cannot be used as function references (`UiScope::MyHud`); pass `{ MyHud() }`.
5. `HudContent`, the Java-facing HUD overload, is removed (a Java API is out of scope).
6. `UiFrameClock.advanceFrame` and the frame listener are removed.
7. `@UiPreview`, `isPreview`, `UiDevTools`, `SourceFrame`, `RememberSnapshot`, `isSameSite` and
   `pandalib-ui-preview` are removed.
8. State writes from other threads become visible to the UI on the next frame, not synchronously.
9. `emitNode`/`emitGroup` are extension functions (import them) and no longer return the node.
10. Animations start on the first frame after their target changes, one frame later than before.

## Phases

1. Preview removal
2. Runtime, applier, module split, widgets ported
3. Gradle plugin, agent, hot reload
4. Inspector hooks
5. Inspector overlay

## API verification results

(Filled in as each phase checks them.)

| Item | Result |
|---|---|
| `org.jetbrains.kotlin.plugin.compose` 2.4.21 | Published, matches the Kotlin version |
| Runtime artifact | `androidx.compose.runtime:runtime:1.13.1` from Google's Maven; resolves to `runtime-desktop` on the JVM. `org.jetbrains.compose.runtime:runtime` only redirects to it, so the androidx one is used |
| JetBrains Runtime 25 | Installed locally (`~/.jdks/jbr-25.0.5.1`) |
| `Applier.apply` | Default method that every `Updater.set` and `reconcile` goes through |
| `Updater.reconcile` | Exists; runs a node's `update` block on each recomposition |
| `Recomposer.pauseCompositionFrameClock` | Exists; pauses animation frames while recomposition continues |
| `compositionLocalWithComputedDefaultOf` | Exists; defaults follow what the platform installs |
| Split packages | `runtime-desktop` and `runtime-annotation-jvm` both contain `androidx.compose.runtime`. Harmless: FancyModLoader 11 loads nested libraries without `FMLModType` in a plain `URLClassLoader`, not the module layer; Knot does not care |
| `ComposableSingletons$` classes | Lambdas without captures live in static fields assigned in `<clinit>`. Keys are stable across edits, but an added lambda adds a field that redefinition leaves null. The agent re-runs the assignments |
| `JvmVendorSpec.JETBRAINS` | Works with Gradle 9.9.2; finds the locally installed JBR. Downloading through foojay was not exercised |
| `-XX:+AllowEnhancedClassRedefinition` | JBR 25 accepts it; adding methods, lambdas and classes at runtime worked |
| Mixin hotswap | sponge-mixin 0.17.3 has `Premain-Class: org.spongepowered.tools.agent.MixinAgent`. With the flag, "Attempting to load Hot-Swap agent" appears on both loaders without errors. **Not verified** that an edited Mixin body takes effect: the test mod has no Mixin of its own |
| Configuration cache | Loom 1.19 and ModDevGradle 2.0.146: `hotReloadClasses` stores and reuses it; `runClientHotReload` stores it on NeoForge |
| `java.lang.classfile` | Final in Java 25, so the agent needs no bytecode library |
| `composeCompiler.includeSourceInformation` | `Property<Boolean>`. Source information is emitted by default in this setup |
| `CompositionData` / `CompositionGroup` | Public in runtime 1.13.1; `currentComposer.compositionData` after `collectParameterInformation()` records source information for every group |
| Source information parser | The runtime has its own: `parseSourceInformation` (opt-in `ComposeToolingApi`), 1-based lines. No own parser and no `ui-tooling-data` needed |
| Package hash in source information | `abs(packageName.hashCode()).toString(36)`, verified against three packages |
| `collectParameterInformation()` | Exists, but does not expose argument values. They are read by reflection from the restart lambda in `RecomposeScopeImpl.block` (captures: receiver, arguments in order, bit masks). Best effort: anything of another shape shows no parameters |
| Recording of group-less source markers | Not recorded for content that first appears in a recomposition. Calls that emit nodes therefore skip argument locations (see `Locations.take`) |
| `CompositionObserver` | Present but not used: per-node counts from the applier, layout and draw were enough |
| IntelliJ built-in server | Answers on port 63342. **Opening a file was not verified end to end** (nothing was opened in the IDE), nor whether it asks for unsigned requests |
| Key mapping registration | Fabric `KeyMappingHelper.registerKeyMapping`, NeoForge `RegisterKeyMappingsEvent` |

## Phase 2 decisions

- **One `Recomposer` per composition.** A `Recomposer` that has seen an exception stops for good, so sharing one would
  let a single broken screen take down the HUD. Each is driven from its surface's render call.
- **`UiScope` stays** as a stable singleton receiver, so `fun UiScope.X()` only gains `@Composable`.
- **State reads during measure are observed** (`SnapshotStateObserver`), replacing the manual relayout request of
  `ScrollState`. `markNeedsLayout` now always walks to the root.
- **Pointer hover and capture are tracked by (node, position of the modifier).** Recomposition creates new modifier
  instances; tracking instances would fire exit and enter after every recomposition, forever.
- **`dispose()` during a frame is deferred** to the end of the frame, so UI code can close its own screen.
- `delay` in effects uses real time. The time controls only affect the frame clock.
- **Packaging:** `runtime-desktop`, `runtime-annotation-jvm`, `collection-jvm` and `annotation-jvm` are nested
  (`include` on Fabric, `jarJar` on NeoForge). The Fabric convention plugin copies the `jars` list into the published
  jar's `fabric.mod.json`.

## Phase 3 decisions

- **Agent** (`ui/hotreload-agent`) is plain Java without dependencies. It polls modification times every 50 ms and applies a
  batch after 100 ms of quiet; a watch service loses directories the build deletes and recreates.
- **Restart-only changes are judged against the class as first loaded**, so the warning stays until the change is undone.
  A hierarchy change skips that class; initializer and enum changes are applied and reported.
- **All compositions are recreated** after a reload (the first version of the brief). `androidx.compose.runtime.HotReloader`
  was not evaluated further.
- **The Gradle plugin** (included build `gradle-plugin`) creates its run through Loom's and ModDevGradle's DSL
  dynamically, so it has no compile dependency on either and does not pin their versions.
- **Continuous compilation** is a task (`hotReloadClasses`) plus a generated compound run configuration. The plugin does
  not start a second Gradle build by itself.
- **IDE run configurations** of Loom/ModDevGradle are disabled for this run: they start the game without Gradle.
- **Resources:** the source resource directories are added as required packs on top, on the first change, through an
  accessor Mixin on `PackRepository.sources`.
- In this repository the test mod consumes sibling modules as projects, so `hotReloadClasses` also runs `jar` for two
  library modules when they changed. No `shadowJar` runs, and consumers of published jars get no packaging at all.
- Library code is not reloaded in this repository (it reaches the test mod as jars).

## Phase 4 decisions

- **Every `Modifier.Element` is a `DebugInfo`** with defaults, so modifiers written by others keep compiling.
- **`InspectorHooks.current`** is one global. Each report site is a null check.
- **An uninspectable composition** (`CompositionHost(inspectable = false)`) hides the hooks while it works.
- **Source data is recorded only by compositions created while hooks are installed**; the inspector installs at start.
- **User code is told from library code by package hash.** UI code placed in a `dev.pandasystems.pandalib.ui` package
  counts as library code.
- **Source information in consumer builds:** the Gradle plugin turns it on when a `run*` or `hotReloadClasses` task is
  requested and off otherwise, so switching between the two recompiles. The library's own jars keep it (as AndroidX's
  do): without it, calls cannot be matched to their lines. The setting only reaches projects that apply the plugin.

## Phase 5 decisions

- **Modules** `pandalib-ui-inspector-{common,fabric,neoforge}`. Nothing depends on them and the umbrella jars do not
  contain them; the overlay also stays off outside a development environment.
- **One set of Mixins for both loaders** (GUI extraction, mouse, keyboard): the hook points are identical. The loader
  modules only register the key mapping.
- **Picking** reuses the traversal of pointer input (`InputDispatcher.nodesAt`).
- **`UiNode.visualBoundsInRoot`** was added: `offset` moves a node without changing its `boundsInRoot`.
- **Selection across reloads** matches source line and position, then file and position, then line.
- **Reloaded outlines** are chosen by mapping reloaded class names to source files.
- Update, relayout and redraw counts are only collected while the inspector is open.
- The Calls tree leaves out calls without nodes and gives no line numbers for library-internal calls.

## Verification in a running client

`./gradlew :pandalib-fabric:runTestmodClient -PselfTest` (or `:pandalib-neoforge:`) opens the test mod's showcase,
clicks through it, saves screenshots to `.runs/selftest-<loader>/screenshots` and quits. For the HUD checks it needs a
world at `.runs/selftest-<loader>/saves/selftest`; without one it runs on the title screen.

- Phase 2: passed on Fabric and NeoForge (screen, click reaching state, disposal, HUD).

`runClientHotReload -PselfTest` keeps the showcase open and screenshots after every reload, until a file `selftest-stop`
appears in the game directory. Sources are edited by hand (or script) while it runs.

- Phase 3, Fabric with JBR: method body change; added lambda and composable function; crash shown in the overlay and
  recovery; static initializer change reported in a toast; lang file added and edited. State held outside the composition
  survived every reload.
- Phase 3, NeoForge with JBR: added lambda reloaded.
- Phase 3, without JBR (Temurin only): one warning line, game ran, an added method reported as restart-needed.
- The normal `runTestmodClient -PselfTest` still passes on both loaders, with no hot reload activity.
- The IntelliJ run configurations were generated but **not opened in IntelliJ**.
- Phase 5, Fabric and NeoForge: toggle key through the game's keyboard handler, click pins without reaching the UI,
  source line resolved, boundaries and call tree, HUD inspection, closing. Screenshots checked by eye.
- Phase 5, Fabric hot reload: a pinned node stayed selected when its line moved, and reloaded nodes were outlined.
- **Not exercised with real input:** mouse clicks and scrolling through the mouse Mixin, Alt, Escape, the panel's
  buttons and scrolling, and Open in IDE. The self-test calls the overlay's functions for clicks.

## Faster hot reload by default

Starting point: a one-line edit took 4-5 s in Gradle, because the configuration cache was off and, on repeated contents,
outputs came from the build cache, rewriting every class file.

### Where this differs from the request

- **The `processResources` change was not in the repository.** Only the `gradle.properties` line was there. The failure
  could not be reproduced either: the cache stored and was reused with the block in `pandalib/neoforge`. The move was
  made anyway, as described. All five NeoForge modules had a copy of the block, so one now lives in
  `pandalib.neoforge`, with each module's own values in its `gradle.properties`. The expanded files are unchanged.
- **The agent already skipped identical classes.** It compared bytes for loaded classes and redefined in one call. What
  was missing: a class rejected as restart-only (or refused by the JVM) was reported again on every identical rewrite,
  an all-identical batch was not logged, and there was no test.
- **One call per batch, with a fallback.** If the JVM refuses the batch, classes are still redefined one by one, so a
  single refused class does not lose the rest.
- **The extension was renamed** from `pandaHotReload` to `pandalibHotReload`, as the request calls it. This breaks build
  scripts written against the earlier state of this branch.
- **The Gradle property now wins for `mixinHotSwap` too.** Before, the build script did.
- **A bad local build cache entry** was found while working: `pandalib-ui-inspector-common:compileKotlin` restored zero
  class files, so `compileJava` failed with "package ... overlay does not exist". Compiling gave 17 classes, and
  `--rerun` overwrote the entry. The cause is not known. It appeared while IDE builds, a running client and command line
  builds shared the same output directories.

### Decisions

- Hot reload builds are recognised by requested task names, matched per project. They are part of the configuration cache
  key. Abbreviated task names are not recognised.
- To find the tasks of watched source sets in other projects, the plugin looks through `rootProject.allprojects`. This
  would not work with Gradle's (still incubating) isolated projects.
- The build cache is left alone for `main` and the watched source sets of the projects involved. Other library modules
  that reach this repository's test mod as jars still use it; they are not reloaded anyway.
- `detect` runs from when the watcher first saw a changed file until redefinition, including 100 ms of quiet. The
  compiler and Gradle are outside it. `recompose` is the first composition, layout and draw of each UI after the reload.
  With no UI shown it is reported as `-` after 500 ms.
- The game now polls the agent's queue every 20 ms instead of 100 ms.
- Per-class detail (`verboseTimings`) cannot split `redefineClasses`, which is one call.
- The functional tests (`./gradlew :gradle-plugin:test`, or `check`) use a stand-in plugin under ModDevGradle's id, so
  they need no Minecraft. The root `build` task does not run them.

### Verification

Windows 11, JetBrains Runtime 25, test mod showcase open in a world, one-line change to a composable in shared code.
Warm cycles, 6-8 per loader:

| | NeoForge | Fabric |
|---|---|---|
| Gradle cycle | 0.8-0.9 s | 0.7-0.9 s |
| detect | 118-125 ms | 115-174 ms |
| redefine | 196-267 ms | 192-279 ms |
| reinit | 0 ms (3 ms once) | 0 ms (10 ms when lambdas were assigned) |
| recompose | 56-119 ms | 46-68 ms |
| Save to log line | 1.5-1.8 s | 1.4-1.8 s |

The first cycle after starting the continuous build took 1-2 s.

- Both loaders: every cycle reused the configuration cache, no "Configure project" lines, no `FROM-CACHE`, and 1 of 3
  rewritten class files redefined (2 of 3 when lambdas changed too).
- NeoForge with `--info`: Kotlin compiled incrementally on every cycle with no fallback to a full rebuild, and caching
  was off because `'hot reload' satisfied`. `kspTestmodKotlin` and `compileTestmodKotlin` of the loader project executed
  on each of A, B, A, B.
- `disableBuildCache=false` in this repository: the third and fourth cycle were `FROM-CACHE`.
- Rewriting 21 identical class files logged "no changes to apply", with no new composition.
- Without the configuration cache the warning appeared once; with `configurationCache=false` it did not, and the run
  configurations were written without the flag.
- `verboseTimings=true`: per-class lines on Fabric. `mixinHotSwap`: JVM arguments checked in the functional test only.
- The toast was seen on Fabric. The inspector panel covers it when open on the right.
- The normal self-test passed 12/12 on both loaders.

Not verified: the regenerated run configurations inside IntelliJ.

## Docked inspector window

### What was found

| Item | Result |
|---|---|
| Headless AWT | `net.minecraft.client.main.Main`'s static initializer calls `System.setProperty("java.awt.headless", "true")`, in vanilla and in NeoForge's patched jar. A JVM argument is therefore overwritten |
| Windowing in 26.2 | Still GLFW (LWJGL 3.4.1) |
| Focus pause | `Minecraft.pauseIfInactive` pauses 500 ms after `Window.isFocused()` turns false, if `pauseOnLostFocus` |
| Frame size on Windows | `glfwGetWindowFrameSize` includes the invisible resize borders, which would leave a gap. `DwmGetWindowAttribute(DWMWA_EXTENDED_FRAME_BOUNDS)` gives the visible frame |

### Decisions

- **AWT:** `MainMixin` injects at the head of `Main.<clinit>` and calls `GraphicsEnvironment.isHeadless()` with the
  property set to false, which AWT then remembers. It does nothing on macOS, or if `java.awt.headless=true` was given on
  the command line (the way to force the fallback). `require = 0`, so a failed injection only costs the window. The hot
  reload agent was not used for this: the inspector also runs without it. It applies early enough on NeoForge; Fabric
  has not been run yet.
- **Packages must not be shared between mods.** NeoForge gives each package to one module. `AwtBootstrap` was first put
  in `ui.inspector`, which `ui/core` already uses, and the client crashed while loading with
  `NoClassDefFoundError: .../InspectorHooks`. It now lives in `ui.inspector.swing`. Builds and unit tests use a flat
  classpath and do not catch this; only starting a NeoForge client does.
- **One session, two views.** `InspectorSession` makes immutable `InspectorSnapshot`s and carries out
  `InspectorCommand`s. Both views only know those two types; rows refer to nodes by number.
- **Threads:** GLFW is read on the main thread; AWT windows and monitor queries stay on Swing's thread. The game never
  waits for Swing.
- **Snapshots** for the window are built at most ten times a second while it is open and sent only when they differ.
  "Differ" is found by building and comparing, not by tracking changes.
- **Placement** is computed in GLFW's physical pixels, where monitors never overlap, and converted per monitor with
  AWT's default transform. AWT screens are matched to GLFW monitors by size, then position.
- **Windows frame bounds** are read with the foreign function API (no new dependency). Java may print a one-time native
  access warning.
- **Following during a drag:** on Windows the main thread stays inside the system's move loop while the title bar is
  held, so no frames run. `WindowMixin` also follows from the GLFW move and resize callbacks, which do run. Checked on
  NeoForge by moving the window while it was in move mode (not by a mouse drag): the panel stayed attached and changed
  sides near the screen edge.
- **The chosen side wins whenever it fits** (right by default, picked in the window and saved). This replaces keeping
  the current side, at the author's request. Below and above use the game's width.
- **Room means on screen, not on one monitor:** the usable areas of all monitors are added up, so a window may straddle
  two of them. Below and above are measured on the monitors next to the game's edge; they were measured on each monitor
  in turn before, which pulled the window to the main one.
- **Overlay mode is on top only while the game or the panel has focus**, so it does not cover other programs.
- **Exclusive fullscreen:** GLFW's auto-iconify is switched off while the window is used, or clicking it on another
  monitor would minimize the game. It is restored afterwards.
- **Focus:** the pause check also counts the inspector window's focus.
- **Shutdown:** the window is disposed when the game closes, so Swing's thread cannot keep the process alive.
- **Look:** the system look and feel. No new dependencies.
- **`view=ingame` still prepares AWT**, so that F9 can switch.
- **The docked width** is only set in the preferences file; the undecorated window has no resize handle.
- **The test mod's self-test forces `view=ingame`**, since it drives the in-game panel.

### Verification

Compiles for Fabric and NeoForge. Unit tests cover placement order, scaled and two-monitor coordinates, view choice,
key names, preferences, and snapshots and commands. At the author's request there was no full manual test. After the
startup crash above, the NeoForge self-test passed (it uses the in-game view), and once more with `view=swing` forced,
where a Swing window appeared docked to the right of the game at 100 % scaling. Its contents and behaviour, and Fabric,
are still to be tested.

## Open issues

- Docked window: only seen to open and dock on NeoForge; not tried on Fabric. Wayland, macOS, exclusive fullscreen and several monitors with
  different scaling are untested.
- Mixed-DPI monitors rely on assumptions about AWT's coordinates (see above); a window moved between monitors with
  different scaling may need a second move to settle.
- `redefineClasses` is now the largest part inside the game (about 0.2-0.3 s for one class on JetBrains Runtime).
- The toast and the in-game inspector panel share the top right corner.
- Declare `fabric-language-kotlin` / `kotlinforforge` as dependencies, or bundle Kotlin? Today neither happens.
- The published jars were checked for content only; they have not been run in a production (non-dev) client.
- Mixin hotswap with an actual Mixin edit is untested.
- Between redefinition and lambda re-initialization there is a very short window in which a recomposition could see a
  null lambda. It would show in the error overlay and be cleared by the reload that follows.
- The Gradle plugin is a separate included build; publishing it is `:gradle-plugin:publishAllPublicationsToLocalRepoRepository`.
- The inspector dependency snippet in the README has not been tried against published artifacts from another project.
- In the inspector, parameter values are best effort (see the table above), and at small window sizes the panel is
  cramped.
- `androidx.compose.runtime.HotReloader` (state-preserving reloads) was not evaluated.
