plugins {
	id("pandalib.neoforge")
}

evaluationDependsOn(":pandalib-core-common")

base {
	archivesName.set("pandalib-core-neoforge")
}

dependencies {
	"common"(project(":pandalib-core-common")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-core-common")) { isTransitive = false }
}

tasks.processResources {
	val replaceProperties = mapOf(
		"mod_id" to "pandalib_core",
		"mod_name" to "${project.property("mod_name")} Core",
		"mod_version" to project.property("mod_version"),
		"mod_description" to project.property("mod_description"),
		"mod_authors" to project.property("mod_authors"),
		"mod_license" to project.property("mod_license"),
		"minecraft_version" to project.property("minecraft_version"),
		"neoforge_version" to project.property("neoforge_version")
	)
	inputs.properties(replaceProperties)
	filesMatching(listOf("META-INF/neoforge.mods.toml", "pack.mcmeta", "pandalib-core-neoforge.mixins.json")) {
		expand(replaceProperties)
	}
}

configurePandaPublishing("pandalib-core-neoforge")
