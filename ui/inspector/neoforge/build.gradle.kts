plugins {
	id("pandalib.neoforge")
}

evaluationDependsOn(":pandalib-ui-inspector-common")

base {
	archivesName.set("pandalib-ui-inspector-neoforge")
}

dependencies {
	"common"(project(":pandalib-ui-inspector-common")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-ui-inspector-common")) { isTransitive = false }

	api(project(":pandalib-core-common"))
	api(project(":pandalib-core-neoforge"))
	api(project(":pandalib-ui-common"))
	api(project(":pandalib-ui-neoforge"))

}

configurePandaPublishing("pandalib-ui-inspector-neoforge")
