plugins {
	id("pandalib.neoforge")
}

evaluationDependsOn(":pandalib-ui-common")

base {
	archivesName.set("pandalib-ui-neoforge")
}

dependencies {
	"common"(project(":pandalib-ui-core")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-ui-core")) { isTransitive = false }
	"common"(project(":pandalib-ui-common")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-ui-common")) { isTransitive = false }

	api(project(":pandalib-core-common"))
	api(project(":pandalib-core-neoforge"))
}

tasks.processResources {
	val replaceProperties = mapOf(
		"mod_id" to "pandalib_ui",
		"mod_name" to "${project.property("mod_name")} UI",
		"mod_version" to project.property("mod_version"),
		"mod_description" to "UI module for PandaLib.",
		"mod_authors" to project.property("mod_authors"),
		"mod_license" to project.property("mod_license"),
		"minecraft_version" to project.property("minecraft_version"),
		"neoforge_version" to project.property("neoforge_version")
	)
	inputs.properties(replaceProperties)
	filesMatching(listOf("META-INF/neoforge.mods.toml", "pack.mcmeta")) {
		expand(replaceProperties)
	}
}

configurePandaPublishing("pandalib-ui-neoforge")
