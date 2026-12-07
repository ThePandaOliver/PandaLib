plugins {
	id("pandalib.neoforge")
	id("pandalib.compose")
}

evaluationDependsOn(":pandalib-ui-common")

base {
	archivesName.set("pandalib-ui-neoforge")
}

dependencies {
	"common"(project(":pandalib-ui-core")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-ui-core")) { isTransitive = false }
	"common"(project(":pandalib-ui-common")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-ui-common")) { isTransitive = false }

	api(project(":pandalib-core-common"))
	api(project(":pandalib-core-neoforge"))

	// The compiler plugin refers to the runtime by name, so it cannot be relocated: it is nested instead.
	jarJar(libs.compose.runtime.desktop)
	jarJar(libs.compose.runtime.annotation.jvm)
	jarJar(libs.androidx.collection.jvm)
	jarJar(libs.androidx.annotation.jvm)
}

configurePandaPublishing("pandalib-ui-neoforge")
