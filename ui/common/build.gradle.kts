plugins {
	id("pandalib.common")
}

base {
	archivesName.set("pandalib-ui-common")
}

dependencies {
	api(project(":pandalib-core-common"))

	// Only needed for source hot reload (dev). Not shipped to consumers: a dependent project
	// opts in by adding kotlin-compiler-embeddable to its own dev runtime classpath.
	compileOnly(libs.kotlin.compiler.embeddable)
	testImplementation(libs.kotlin.compiler.embeddable)
	testImplementation(libs.kotlin.serialization.compiler.plugin)
}

tasks.processResources {
	val replaceProperties = mapOf(
		"mod_id" to "pandalib_ui",
		"mod_name" to "${project.property("mod_name")} UI",
		"mod_version" to project.property("mod_version"),
		"mod_description" to "UI module for PandaLib.",
		"mod_authors" to project.property("mod_authors"),
		"mod_license" to project.property("mod_license"),
		"minecraft_version" to project.property("minecraft_version")
	)
	inputs.properties(replaceProperties)
	filesMatching("pandalib-ui.mixins.json") {
		expand(replaceProperties)
	}
}

configurePandaPublishing("pandalib-ui-common")

// The dev tooling hooks are public for other modules, but this module uses them freely.
kotlin {
	compilerOptions.optIn.add("dev.pandasystems.pandalib.ui.dev.PandaDevApi")
}
