plugins {
	id("pandalib.kotlin")
}

base {
	archivesName.set("pandalib-config")
}

configurePandaPublishing("pandalib-config")

dependencies {
	api(libs.tomlkt)
	api(libs.kaml)
}
