pluginManagement {
	// The hot reload Gradle plugin, used by the test mod
	includeBuild("gradle-plugin")
	repositories {
		mavenLocal()
		maven("https://maven.architectury.dev/") { name = "Architectury" }
		maven("https://maven.fabricmc.net/") { name = "Fabric" }
		maven("https://maven.neoforged.net/releases/") { name = "NeoForge" }
		gradlePluginPortal()
	}
}

plugins {
	// This plugin allows Gradle to automatically download arbitrary versions of Java for you
	id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "PandaLib"

fun includeSubproject(name: String, dir: String) {
	include(name)
	project(name).projectDir = file(dir)
}

includeSubproject(":pandalib-config", "config")

includeSubproject(":pandalib-core-common", "core/common")
includeSubproject(":pandalib-core-fabric", "core/fabric")
includeSubproject(":pandalib-core-neoforge", "core/neoforge")

includeSubproject(":pandalib-networking-common", "networking/common")
includeSubproject(":pandalib-networking-fabric", "networking/fabric")
includeSubproject(":pandalib-networking-neoforge", "networking/neoforge")

includeSubproject(":pandalib-ui-hotreload-agent", "ui/hotreload-agent")
includeSubproject(":pandalib-ui-core", "ui/core")
includeSubproject(":pandalib-ui-common", "ui/common")
includeSubproject(":pandalib-ui-fabric", "ui/fabric")
includeSubproject(":pandalib-ui-neoforge", "ui/neoforge")
includeSubproject(":pandalib-ui-inspector-common", "ui/inspector/common")
includeSubproject(":pandalib-ui-inspector-fabric", "ui/inspector/fabric")
includeSubproject(":pandalib-ui-inspector-neoforge", "ui/inspector/neoforge")

includeSubproject(":pandalib-common", "pandalib/common")
includeSubproject(":pandalib-fabric", "pandalib/fabric")
includeSubproject(":pandalib-neoforge", "pandalib/neoforge")
