plugins {
	id("pandalib.common")
}

base {
	archivesName.set("pandalib-ui-preview")
}

// The preview draws with Minecraft's font and textures, which live in the game's jar, so that jar is on this
// module's class path. The preview code itself never uses the game, and the UI it runs is loaded without it.
dependencies {
	api(project(":pandalib-ui-core"))

	// For recompiling edited files, and the serialization plugin for files that use @Serializable.
	implementation(libs.kotlin.compiler.embeddable)
	runtimeOnly(libs.kotlin.serialization.compiler.plugin)
}

tasks.test {
	jvmArgs("--sun-misc-unsafe-memory-access=allow")
}

configurePandaPublishing("pandalib-ui-preview")
