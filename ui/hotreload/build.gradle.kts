plugins {
	id("pandalib.kotlin")
}

base {
	archivesName.set("pandalib-ui-hotreload")
}

dependencies {
	compileOnly(project(":pandalib-ui-common"))
	implementation(libs.kotlin.compiler.embeddable)

	testImplementation(project(":pandalib-ui-common"))
}

configurePandaPublishing("pandalib-ui-hotreload")
