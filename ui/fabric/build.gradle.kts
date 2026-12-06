plugins {
	id("pandalib.fabric")
}

evaluationDependsOn(":pandalib-ui-common")

base {
	archivesName.set("pandalib-ui-fabric")
}

dependencies {
	"common"(project(":pandalib-ui-core")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-ui-core")) { isTransitive = false }
	"common"(project(":pandalib-ui-common")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-ui-common")) { isTransitive = false }

	api(project(":pandalib-core-common"))
	api(project(":pandalib-core-fabric"))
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
		"fabric_loader_version" to project.property("fabric_loader_version"),
		"fabric_api_version" to project.property("fabric_api_version")
	)
	inputs.properties(replaceProperties)
	filesMatching("fabric.mod.json") {
		expand(replaceProperties)
	}
}

configurePandaPublishing("pandalib-ui-fabric")
