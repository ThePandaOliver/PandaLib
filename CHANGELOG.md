# Version 1.0.0

PandaLib 1.0.0 is a ground-up modular rewrite targeting Minecraft 26.2 and Java 25, replacing the legacy monolithic Architectury-based setup with independent modules and native Fabric/NeoForge integrations.

## Platform, Build & Dependencies
- **Minecraft:** Updated from `1.21.11` to `26.2`.
- **Java:** Updated from Java `21` to Java `25`.
- **Gradle:** Updated from `9.2.1` to `9.9.2`, added a Gradle version catalog (`gradle/libs.versions.toml`), `buildSrc` convention plugins, and configuration caching.
- **Build System:** Migrated off Architectury Plugin / Architectury Loom to native **Fabric Loom** (`1.19-SNAPSHOT`) and **NeoForge ModDev** (`2.0.146`).
- **Loaders:**
  - Fabric Loader `0.18.4` -> `0.19.3`
  - Fabric API `0.140.2+1.21.11` -> `0.155.2+26.2`
  - NeoForge `21.11.20-beta` -> `26.2.0.59`
- **Kotlin & Libraries:**
  - Kotlin `2.3.0` -> `2.4.21`
  - `kotlinx-coroutines` `1.10.2` -> `1.11.0`
  - `kotlinx-serialization` `1.9.0` -> `1.13.0`
  - `kotlinx-io` `0.8.2` -> `0.9.3`
  - `kotlinx-datetime` `0.7.1` -> `0.8.0`
  - Added `tomlkt` `0.6.1` and `kaml` `0.104.0` for TOML and YAML config support.

## Architecture & Modularization
- **Modular Project Layout:** Split the single project into independent subprojects:
  - `pandalib-config` (pure Kotlin, Minecraft-independent)
  - `pandalib-core` (`common`, `fabric`, `neoforge`)
  - `pandalib-networking` (`common`, `fabric`, `neoforge`)
  - `pandalib` umbrella modules (`common`, `fabric`, `neoforge`) plus a cross-loader test mod.
- **Service Loading:** Standardized platform implementations under `dev.pandasystems.pandalib.{core,config,networking}` using `AutoService` (KSP) and `Services`.
- **Java Interop:** Added `@JvmStatic`, `@JvmOverloads`, and functional interfaces across public APIs for cleaner Java usage.
- **UI Extraction:** Moved UI framework work out of PandaLib into its own separate project (`PandaCompose`).

## Config API (`pandalib-config`) — Rewritten
- **Engine & Spec Model:** Replaced `ConfigRegistry` and `ConfigObject` with `ConfigEngine`, `ConfigSpec` / `LegacyConfigSpec`, `ConfigHandle`, `LoadedConfigs`, and `ConfigStore` (`FileConfigStore` with atomic writes and backups, plus `InMemoryConfigStore`).
- **Multi-Format Codecs:** Added built-in `ConfigCodec` implementations for **JSON**, **JSONC**, **TOML**, and **YAML**.
- **Versioning & Migrations:**
  - Added `@ConfigVersion` and step-based migration graphs (`migrate(from, to) { ... }`).
  - Added automatic pre-migration backups (`backupBeforeMigrate`), configurable `DowngradePolicy`, and `onMigrated` callbacks.
  - Added legacy file migration and multi-file merging via `LegacyConfigSpec`, `from(...)`, and `merge(...)`.
- **Removed:** Removed built-in network config synchronization (`ConfigSynchronizer` / `ClientConfigSynchronizer` and config sync payloads) so `pandalib-config` remains standalone and loader-agnostic.

## Networking API (`pandalib-networking`) — Rewritten
- **Native Loader Backends:** Replaced custom protocol mixins (`ClientboundPLPayloadPacket`, `ServerboundPLPayloadPacket`, `PayloadCodecRegistry`, and login/status/bundle protocol mixins) with native Fabric Networking API and NeoForge payload registration.
- **Phased Managers:** Introduced `PlayNetworkManager` / `ClientPlayNetworking` and `ConfigurationNetworkManager` / `ClientConfigurationNetworking` supporting `NetworkPhase.PLAY` and `NetworkPhase.CONFIGURATION`.
- **Packet Types & Codecs:** Introduced `PacketType<T>` (with `Identifier`, `PacketDirection`, `PacketCodec<T>`, and `NetworkPhase`), `KotlinxPacketCodec`, and `CborPacketCodec`.
- **Handler Contexts:** Added context-based handlers (`PlayPacketContext`, `ConfigurationPacketContext`) with `reply(...)`, `NetworkExecutor`, and `broadcast(...)` with `PlayerFilter`.

## Core API (`pandalib-core`)
- **Event System — Rewritten & Expanded:**
  - Rebuilt around context-based `Event<T>` with `EventPriority`, `Cancellable`, `Subscription` (for unsubscribing), `platformEvent`, and `StickyEvent`.
  - **Common/Server Events:** `BlockEvents`, `CommonLifecycleEvents`, `CreativeTabEvents`, `EntityAttributeEvents`, `EntityTrackingEvents`, `ExplosionEvents`, `ItemComponentEvents`, `ModLifecycleEvents`, `PlayerInteractionEvents`, `PlayerMiningEvents`, `PlayerTickEvents`, `ReloadListenerEvents`, `ServerChunkEvents`, `ServerConfigurationEvents`, `ServerEntityEvents`, `ServerLevelEvents`, `ServerLifecycleEvents`, `ServerLivingEntityEvents`, `ServerPlayerEvents`, and `ServerTickEvents`.
  - **Client Events:** `ClientLevelEvents`, `ClientLifecycleEvents`, `ClientModLifecycleEvents`, `ClientPlayerEvents`, `ClientReloadListenerEvents`, `ClientTickEvents`, `HudLayerEvents`, `ItemTooltipEvents`, `KeyMappingEvents`, `MenuScreenEvents`, and `ScreenEvents`.
- **Commands (New):** Added cross-loader server command registration (`CommandRegistry`) and client command registration (`ClientCommandRegistry`, `ClientCommands`, `ClientCommandSource`).
- **Mod Metadata & Config Screens (New):**
  - Added cross-loader mod inspection APIs (`LoadedMods`, `ModInfo`, `ModPerson`, `ModDependency`, `ModLinks`, `ModImage`, `ClientModResources`, `ModImages`).
  - Added cross-loader config screen registration and discovery (`ModConfigScreens`, `ModConfigScreenFactory`).
- **Registries & Rendering:**
  - Replaced `DeferredRegister` / `Registries` with `DeferredRegistry.create(...)`, `DeferredObject<T>`, and `finalizeRegistration()`.
  - Updated `RendererRegistry` for entity and block entity renderers (including `BlockEntityRenderState`).
  - Replaced `ResourceLoaderRegistry` with `ReloadListenerEvents` and `ClientReloadListenerEvents`.
- **Runtime & Platform Utilities:**
  - Replaced `GameEnvironment`, `ModLoader`, and `GamePaths` with `MinecraftRuntime` (`RuntimeType`, `RuntimeEnvironment`), `MinecraftPaths`, `ServerLifecycle`, `ClientLifecycle`, `Identifier`, and conditional execution helpers (`client { }`, `server { }`, `host { }`).
