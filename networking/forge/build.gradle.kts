plugins {
	id("pandalib.forge")
}

evaluationDependsOn(":pandalib-networking-common")

base {
	archivesName.set("pandalib-networking-forge")
}

dependencies {
	"common"(project(":pandalib-networking-common")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-networking-common")) { isTransitive = false }

	api(project(":pandalib-core-common"))
	api(project(":pandalib-core-forge"))
}

configurePandaPublishing("pandalib-networking-forge")
