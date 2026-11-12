plugins {
	id("pandalib.fabric")
}

evaluationDependsOn(":pandalib-core-common")

base {
	archivesName.set("pandalib-core-fabric")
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
		"fabric_loader_version" to project.property("fabric_loader_version"),
		"fabric_api_version" to project.property("fabric_api_version")
	)
	inputs.properties(replaceProperties)
	filesMatching("fabric.mod.json") {
		expand(replaceProperties)
	}
}

configurePandaPublishing("pandalib-core-fabric")
