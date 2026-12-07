import org.gradle.api.artifacts.VersionCatalogsExtension

plugins {
	id("org.jetbrains.kotlin.jvm")
	id("org.jetbrains.kotlin.plugin.compose")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

dependencies {
	"api"(libs.findLibrary("compose-runtime").get())
}
