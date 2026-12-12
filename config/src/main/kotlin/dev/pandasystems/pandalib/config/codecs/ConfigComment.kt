package dev.pandasystems.pandalib.config.codecs

import kotlinx.serialization.SerialInfo

@SerialInfo
@Target(AnnotationTarget.PROPERTY)
annotation class ConfigComment(vararg val lines: String)