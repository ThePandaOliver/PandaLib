# Changelog

## [1.0.1]

- Properly bundled dependencies.
- Fixed what java version the mod is compiled with.

## [1.0.0]

A ground-up modular rewrite of PandaLib featuring a standalone config engine with migrations, native multi-loader networking, an expanded cross-loader event system, and support for Minecraft 26.2.

### Highlights

- **Modular architecture**: Split PandaLib into independent subprojects (`pandalib-config`, `pandalib-core`, and `pandalib-networking`) alongside the `pandalib` umbrella mod, allowing mods to depend on only what they need.
- **Rewritten config engine**: Replaced `ConfigRegistry` and `ConfigObject` with a standalone, Minecraft-independent `ConfigEngine` supporting JSON, JSONC, TOML, and YAML, versioned migrations, automatic backups, and legacy config merging.
- **Native multi-loader networking**: Replaced custom protocol mixins with native Fabric Networking API and NeoForge payload registration for both Play and Configuration phases.
- **Expanded core APIs**: Rebuilt the event system with dozens of new common and client events, and added cross-loader APIs for server/client commands, mod metadata, and config screen integration.

### Configuration (`pandalib-config`)

- **Engine & spec model**: Replaced `ConfigRegistry` and `ConfigObject` with `ConfigEngine`, `ConfigSpec`, `LegacyConfigSpec`, `ConfigHandle`, `LoadedConfigs`, and `ConfigStore` (`FileConfigStore` with atomic writes and backups, plus `InMemoryConfigStore`).
- **Multi-format codecs**: Added built-in `ConfigCodec` implementations for JSON, JSONC, TOML (`tomlkt`), and YAML (`kaml`).
- **Versioning & migrations**: Added `@ConfigVersion`, step-based migration graphs (`migrate(from, to)`), automatic pre-migration backups (`backupBeforeMigrate`), configurable `DowngradePolicy`, and `onMigrated` callbacks.
- **Legacy ancestry & merging**: Added `LegacyConfigSpec`, `from(...)`, and `merge(...)` to migrate old config files or combine multiple legacy configs into a new spec.
- **Removed built-in config sync**: Removed `ConfigSynchronizer`, `ClientConfigSynchronizer`, and config sync payloads so `pandalib-config` remains standalone and loader-agnostic.

### Networking (`pandalib-networking`)

- **Native loader backends**: Replaced custom protocol mixins (`ClientboundPLPayloadPacket`, `ServerboundPLPayloadPacket`, `PayloadCodecRegistry`, and login/status/bundle protocol mixins) with native Fabric and NeoForge networking backends.
- **Play & configuration phases**: Introduced `PlayNetworkManager` / `ClientPlayNetworking` and `ConfigurationNetworkManager` / `ClientConfigurationNetworking` for `NetworkPhase.PLAY` and `NetworkPhase.CONFIGURATION`.
- **Packet types & codecs**: Added `PacketType<T>` (with `Identifier`, `PacketDirection`, `PacketCodec<T>`, and `NetworkPhase`), `KotlinxPacketCodec`, and `CborPacketCodec`.
- **Context-based handlers**: Added `PlayPacketContext` and `ConfigurationPacketContext` with `reply(...)`, `NetworkExecutor`, and `broadcast(...)` with `PlayerFilter`.

### Core APIs (`pandalib-core`)

- **Rewritten event system**: Rebuilt around context-based `Event<T>` with `EventPriority`, `Cancellable`, unsubscribable `Subscription`, `platformEvent`, and `StickyEvent`.
- **New common & server events**: Added `BlockEvents`, `CommonLifecycleEvents`, `CreativeTabEvents`, `EntityAttributeEvents`, `EntityTrackingEvents`, `ExplosionEvents`, `ItemComponentEvents`, `ModLifecycleEvents`, `PlayerInteractionEvents`, `PlayerMiningEvents`, `PlayerTickEvents`, `ReloadListenerEvents`, `ServerChunkEvents`, `ServerConfigurationEvents`, `ServerEntityEvents`, `ServerLevelEvents`, `ServerLifecycleEvents`, `ServerLivingEntityEvents`, `ServerPlayerEvents`, and `ServerTickEvents`.
- **New client events**: Added `ClientLevelEvents`, `ClientLifecycleEvents`, `ClientModLifecycleEvents`, `ClientPlayerEvents`, `ClientReloadListenerEvents`, `ClientTickEvents`, `HudLayerEvents`, `ItemTooltipEvents`, `KeyMappingEvents`, `MenuScreenEvents`, and `ScreenEvents`.
- **Command registration**: Added cross-loader server command registration (`CommandRegistry`) and client command registration (`ClientCommandRegistry`, `ClientCommands`, `ClientCommandSource`).
- **Mod metadata & config screens**: Added `LoadedMods`, `ModInfo`, `ModLinks`, `ModImage`, `ClientModResources`, and `ModConfigScreens` / `ModConfigScreenFactory` for cross-loader mod inspection and config screen registration.
- **Registries & rendering**: Replaced `DeferredRegister` / `Registries` with `DeferredRegistry.create(...)` and `DeferredObject<T>` with `finalizeRegistration()`, updated `RendererRegistry` for `BlockEntityRenderState`, and replaced `ResourceLoaderRegistry` with reload listener events.
- **Runtime & platform utilities**: Replaced `GameEnvironment`, `ModLoader`, and `GamePaths` with `MinecraftRuntime`, `MinecraftPaths`, `ServerLifecycle`, `ClientLifecycle`, `Identifier`, and conditional helpers (`client { }`, `server { }`, `host { }`).

### Technical & Platform Updates

- Updated to **Minecraft 26.2** (Java 25).
- Updated dependencies:
  - Fabric Loader `0.18.4` → `0.19.3`
  - Fabric API `0.140.2+1.21.11` → `0.155.2+26.2`
  - NeoForge `21.11.20-beta` → `26.2.0.59`
  - Kotlin `2.3.0` → `2.4.21`
  - `kotlinx-coroutines` `1.10.2` → `1.11.0`
  - `kotlinx-serialization` `1.9.0` → `1.13.0`
  - `kotlinx-io` `0.8.2` → `0.9.3`
  - `kotlinx-datetime` `0.7.1` → `0.8.0`
  - Added `tomlkt` `0.6.1` and `kaml` `0.104.0`
- Replaced Architectury with native **Fabric Loom** (`1.19-SNAPSHOT`) and **NeoForge ModDev** (`2.0.146`) on Gradle `9.9.2`, using `buildSrc` convention plugins, a version catalog, and configuration caching.
- Standardized service loading with `AutoService` (KSP) and added Java interop annotations (`@JvmStatic`, `@JvmOverloads`, functional interfaces) across public APIs.
- Moved UI framework work out into its own separate project (`PandaCompose`).
- Added unit tests for config (`ConfigEngineTest`, `ConfigCodecTest`, `ConfigMigrationTest`), networking Java interop (`NetworkingJavaInteropTest`), and a cross-loader test mod.
