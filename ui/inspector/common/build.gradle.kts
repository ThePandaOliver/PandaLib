plugins {
	id("pandalib.common")
	id("pandalib.compose")
}

base {
	archivesName.set("pandalib-ui-inspector-common")
}

// The in-game inspector. A development tool: nothing else depends on it, and mods do not ship it.

dependencies {
	api(project(":pandalib-ui-common"))
	api(project(":pandalib-core-common"))
}

configurePandaPublishing("pandalib-ui-inspector-common")
