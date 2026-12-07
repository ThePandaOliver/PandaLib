plugins {
	id("pandalib.neoforge")
}

evaluationDependsOn(":pandalib-core-common")

base {
	archivesName.set("pandalib-core-neoforge")
}

dependencies {
	"common"(project(":pandalib-core-common")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-core-common")) { isTransitive = false }
}

configurePandaPublishing("pandalib-core-neoforge")
