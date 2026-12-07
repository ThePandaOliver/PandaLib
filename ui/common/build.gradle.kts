plugins {
	id("pandalib.common")
	id("pandalib.compose")
}

base {
	archivesName.set("pandalib-ui-common")
}

dependencies {
	api(project(":pandalib-ui-core"))
	api(project(":pandalib-core-common"))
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
