plugins {
	id("pandalib.common")
}

base {
	archivesName.set("pandalib-common")
}

val testmod = sourceSets.create("testmod") {
	compileClasspath += sourceSets["main"].output
	runtimeClasspath += sourceSets["main"].output
}

configurations {
	named("testmodCompileClasspath") {
		extendsFrom(configurations["compileClasspath"])
	}
	named("testmodRuntimeClasspath") {
		extendsFrom(configurations["runtimeClasspath"])
	}
}

dependencies {
	api(project(":pandalib-config"))
	api(project(":pandalib-core-common"))
	api(project(":pandalib-networking-common"))
	api(project(":pandalib-ui-common"))

	"testmodImplementation"(sourceSets["main"].output)
}

configurePandaPublishing("pandalib-common")
