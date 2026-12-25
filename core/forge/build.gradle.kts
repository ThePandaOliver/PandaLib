plugins {
	id("pandalib.forge")
}

evaluationDependsOn(":pandalib-core-common")

base {
	archivesName.set("pandalib-core-forge")
}

dependencies {
	"common"(project(":pandalib-core-common")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-core-common")) { isTransitive = false }
}

configurePandaPublishing("pandalib-core-forge")
