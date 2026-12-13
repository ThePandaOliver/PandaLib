package dev.pandasystems.pandalib.config.handle

import dev.pandasystems.pandalib.config.codecs.ConfigCodec
import dev.pandasystems.pandalib.config.codecs.DocumentConfigCodec
import dev.pandasystems.pandalib.config.document.decodeConfigNode
import dev.pandasystems.pandalib.config.migration.ConfigDowngradeException
import dev.pandasystems.pandalib.config.migration.ConfigMigrationEvent
import dev.pandasystems.pandalib.config.migration.DowngradePolicy
import dev.pandasystems.pandalib.config.migration.ResolvedVersioning
import dev.pandasystems.pandalib.config.migration.VersionedSerializer
import dev.pandasystems.pandalib.config.migration.executeMigrationPipeline
import dev.pandasystems.pandalib.config.migration.extractVersion
import dev.pandasystems.pandalib.config.store.ConfigStore
import kotlinx.serialization.KSerializer

internal class DefaultConfigHandle<T>(
    private val store: ConfigStore,
    private val codec: ConfigCodec,
    private val serializer: KSerializer<T>,
    private val default: () -> T,
    private val versioning: ResolvedVersioning? = null,
) : ConfigHandle<T> {
    private var currentValue: T = default()

    private val activeSerializer: KSerializer<T> = if (versioning != null) {
        VersionedSerializer(
            delegate = serializer,
            version = versioning.targetVersion,
            versionField = versioning.versionField,
            versionComment = versioning.versionComment,
        )
    } else {
        serializer
    }

    override val value: T
        get() = currentValue

    override val version: Int?
        get() = versioning?.targetVersion

    override fun reload(): T {
        val loaded = if (versioning == null) {
            reloadUnversioned()
        } else {
            reloadVersioned(versioning)
        }
        currentValue = loaded
        return currentValue
    }

    override fun save() {
        store.writeAtomically(codec.encode(activeSerializer, currentValue))
    }

    override fun update(transform: (T) -> T): T {
        currentValue = transform(currentValue)
        return currentValue
    }

    private fun reloadUnversioned(): T = if (store.exists()) {
        codec.decode(serializer, store.read())
    } else {
        default().also { created ->
            store.writeAtomically(codec.encode(serializer, created))
        }
    }

    private fun reloadVersioned(versioning: ResolvedVersioning): T {
        if (!store.exists()) {
            return default().also { created ->
                store.writeAtomically(codec.encode(activeSerializer, created))
            }
        }

        val documentCodec = codec as? DocumentConfigCodec
            ?: throw UnsupportedOperationException(
                "Config versioning and migrations require a DocumentConfigCodec, got ${codec::class.qualifiedName}",
            )

        val rawBytes = store.read()
        val document = documentCodec.parseDocument(rawBytes)
        val fileVersion = extractVersion(document, versioning.versionField)

        return when {
            fileVersion == versioning.targetVersion -> {
                codec.decode(activeSerializer, rawBytes)
            }

            fileVersion < versioning.targetVersion -> {
                val result = executeMigrationPipeline(
                    document = document,
                    fromVersion = fileVersion,
                    versioning = versioning,
                    targetSerializer = serializer,
                )
                if (result.shouldBackup) {
                    store.backup("v$fileVersion", rawBytes)
                }
                store.writeAtomically(codec.encode(activeSerializer, result.value))
                versioning.migrations?.onMigrated?.invoke(
                    ConfigMigrationEvent(
                        fromVersion = fileVersion,
                        toVersion = versioning.targetVersion,
                        executedSteps = result.executedSteps,
                        backedUp = result.shouldBackup,
                    ),
                )
                result.value
            }

            else -> handleDowngrade(fileVersion, rawBytes, document, versioning)
        }
    }

    private fun handleDowngrade(
        fileVersion: Int,
        rawBytes: ByteArray,
        document: dev.pandasystems.pandalib.config.document.ConfigObject,
        versioning: ResolvedVersioning,
    ): T = when (versioning.migrations?.downgradePolicy ?: DowngradePolicy.FAIL) {
        DowngradePolicy.FAIL -> {
            throw ConfigDowngradeException(fileVersion, versioning.targetVersion)
        }

        DowngradePolicy.LOAD_LENIENT -> {
            val lenientDoc = document.deepCopy().apply { remove(versioning.versionField) }
            decodeConfigNode(serializer, lenientDoc)
        }

        DowngradePolicy.BACKUP_AND_RESET -> {
            if (versioning.migrations?.backupByDefault != false) {
                store.backup("v$fileVersion", rawBytes)
            }
            default().also { created ->
                store.writeAtomically(codec.encode(activeSerializer, created))
            }
        }
    }
}