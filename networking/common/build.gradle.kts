plugins {
	id("pandalib.common")
}

base {
	archivesName.set("pandalib-networking-common")
}

dependencies {
	api(project(":pandalib-core-common"))
}

configurePandaPublishing("pandalib-networking-common")
