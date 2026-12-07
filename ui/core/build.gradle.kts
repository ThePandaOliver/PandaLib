plugins {
	id("pandalib.kotlin")
	id("pandalib.compose")
	`maven-publish`
}

base {
	archivesName.set("pandalib-ui-core")
}

// The UI library without Minecraft: layout, state, components and drawing through an interface. The Minecraft
// platform (pandalib-ui-common and the loaders) implements that interface.

configurePandaPublishing("pandalib-ui-core")
