plugins {
	id("pandalib.fabric")
	id("dev.pandasystems.pandalib.hotreload")
}

evaluationDependsOn(":pandalib-common")

base {
	archivesName.set("pandalib-fabric")
}

val umbrellaCommonSourceSets = project(":pandalib-common").extensions.getByType<SourceSetContainer>()
val umbrellaCommonTestmod = umbrellaCommonSourceSets["testmod"]

val testmod = sourceSets.create("testmod") {
	compileClasspath += sourceSets["main"].output + umbrellaCommonSourceSets["main"].output + umbrellaCommonTestmod.output
	runtimeClasspath += sourceSets["main"].output + umbrellaCommonSourceSets["main"].output + umbrellaCommonTestmod.output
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
	"common"(project(":pandalib-common")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-common")) { isTransitive = false }

	api(project(":pandalib-config"))
	api(project(":pandalib-core-common"))
	api(project(":pandalib-core-fabric"))
	api(project(":pandalib-networking-common"))
	api(project(":pandalib-networking-fabric"))
	api(project(":pandalib-ui-common"))
	api(project(":pandalib-ui-fabric"))

	"include"(project(":pandalib-config"))
	"include"(project(":pandalib-core-fabric"))
	"include"(project(":pandalib-networking-fabric"))
	"include"(project(":pandalib-ui-fabric"))

	"testmodImplementation"(sourceSets["main"].output)
	"testmodImplementation"(umbrellaCommonTestmod.output)
	// A development tool: for the test mod only, never part of the library jar
	"testmodImplementation"(project(":pandalib-ui-inspector-fabric"))

	"pandalibHotReloadAgent"(project(":pandalib-ui-hotreload-agent"))
}

pandalibHotReload {
	watch(testmod)
	watch(umbrellaCommonTestmod)
}

loom {
	runs {
		named("client") {
			client()
			configName = "Fabric Client"
			ideConfigFolder = "Fabric"
			ideConfigGenerated(true)
			runDir("../../.runs/client")
		}
		named("server") {
			server()
			configName = "Fabric Server"
			ideConfigFolder = "Fabric"
			ideConfigGenerated(true)
			runDir("../../.runs/server")
		}
		create("testmodClient") {
			client()
			source(testmod)
			configName = "Test Fabric Client"
			ideConfigFolder = "Test Fabric"
			ideConfigGenerated(true)
			runDir("../../.runs/client")
			// For trying the inspector's views and modes: -Ppandalib.inspector.view=ingame
			listOf("view", "mode").forEach { option ->
				providers.gradleProperty("pandalib.inspector.$option").orNull?.let { vmArg("-Dpandalib.inspector.$option=$it") }
			}
			if (providers.gradleProperty("selfTest").isPresent) {
				// Drives the test mod and quits, in its own game directory. See SelfTest.
				runDir("../../.runs/selftest-fabric")
				vmArg("-Dpandalib.testmod.selftest=true")
				// It drives the in-game panel
				vmArg("-Dpandalib.inspector.view=ingame")
				programArgs("--quickPlaySingleplayer", "selftest")
			}
		}
		named("clientHotReload") {
			source(testmod)
			runDir("../../.runs/client")
			if (providers.gradleProperty("selfTest").isPresent) {
				runDir("../../.runs/selftest-fabric")
				vmArg("-Dpandalib.testmod.selftest=hotreload")
				vmArg("-Dpandalib.inspector.view=ingame")
				programArgs("--quickPlaySingleplayer", "selftest")
			}
		}
		create("testmodServer") {
			server()
			source(testmod)
			configName = "Test Fabric Server"
			ideConfigFolder = "Test Fabric"
			ideConfigGenerated(true)
			runDir("../../.runs/server")
		}
	}
}

tasks.processResources {
	val replaceProperties = mapOf(
		"mod_id" to project.property("mod_id"),
		"mod_name" to project.property("mod_name"),
		"mod_version" to project.property("mod_version"),
		"mod_description" to project.property("mod_description"),
		"mod_authors" to project.property("mod_authors"),
		"mod_license" to project.property("mod_license"),
		"minecraft_version" to project.property("minecraft_version"),
		"fabric_loader_version" to project.property("fabric_loader_version"),
		"fabric_api_version" to project.property("fabric_api_version")
	)
	inputs.properties(replaceProperties)
	filesMatching("fabric.mod.json") {
		expand(replaceProperties)
	}
}

configurePandaPublishing("pandalib-fabric")
