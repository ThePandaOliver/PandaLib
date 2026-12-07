plugins {
	id("pandalib.fabric")
}

evaluationDependsOn(":pandalib-ui-inspector-common")

base {
	archivesName.set("pandalib-ui-inspector-fabric")
}

dependencies {
	"common"(project(":pandalib-ui-inspector-common")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-ui-inspector-common")) { isTransitive = false }

	api(project(":pandalib-core-common"))
	api(project(":pandalib-core-fabric"))
	api(project(":pandalib-ui-common"))
	api(project(":pandalib-ui-fabric"))

}

tasks.processResources {
	val replaceProperties = mapOf(
		"mod_id" to "pandalib_ui_inspector",
		"mod_name" to "${project.property("mod_name")} UI Inspector",
		"mod_version" to project.property("mod_version"),
		"mod_description" to "Development tool that inspects PandaLib UI in game.",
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

configurePandaPublishing("pandalib-ui-inspector-fabric")
