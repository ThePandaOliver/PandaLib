plugins {
	id("pandalib.neoforge")
}

evaluationDependsOn(":pandalib-networking-common")

base {
	archivesName.set("pandalib-networking-neoforge")
}

dependencies {
	"common"(project(":pandalib-networking-common")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-networking-common")) { isTransitive = false }

	api(project(":pandalib-core-common"))
	api(project(":pandalib-core-neoforge"))
}

configurePandaPublishing("pandalib-networking-neoforge")
