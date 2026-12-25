plugins {
	id("pandalib.fabric")
}

evaluationDependsOn(":pandalib-networking-common")

base {
	archivesName.set("pandalib-networking-fabric")
}

dependencies {
	"common"(project(":pandalib-networking-common")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-networking-common")) { isTransitive = false }

	api(project(":pandalib-core-common"))
	api(project(":pandalib-core-fabric", configuration = "namedElements"))
}

tasks.processResources {
	val replaceProperties = mapOf(
		"mod_id" to "pandalib_networking",
		"mod_name" to "${project.property("mod_name")} Networking",
		"mod_version" to project.property("mod_version"),
		"mod_description" to "Networking module for PandaLib.",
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

configurePandaPublishing("pandalib-networking-fabric")
