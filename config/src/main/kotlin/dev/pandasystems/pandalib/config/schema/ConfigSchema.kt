package dev.pandasystems.pandalib.config.schema

enum class CommentMode {
    AUTO,
    BOTH,
    SCHEMA_ONLY,
    INLINE_ONLY;

    internal fun emitInlineComments(schemaActive: Boolean): Boolean = when (this) {
        AUTO -> !schemaActive
        BOTH -> true
        SCHEMA_ONLY -> false
        INLINE_ONLY -> true
    }

    internal fun emitSchemaDescriptions(schemaActive: Boolean): Boolean = when (this) {
        AUTO -> schemaActive
        BOTH -> schemaActive
        SCHEMA_ONLY -> schemaActive
        INLINE_ONLY -> false
    }
}

sealed interface ConfigSchema {
    data object Disabled : ConfigSchema

    data class Local(
        val directory: String = ".schemas",
        val fileName: String? = null,
        val title: String? = null,
    ) : ConfigSchema {
        init {
            require(fileName == null || fileName.isNotBlank()) { "Schema fileName must not be blank" }
        }
    }

    data class Remote(
        val uri: String,
    ) : ConfigSchema {
        init {
            require(uri.isNotBlank()) { "Schema URI must not be blank" }
        }
    }
}
