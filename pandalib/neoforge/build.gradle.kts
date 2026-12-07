plugins {
	id("pandalib.neoforge")
	id("dev.pandasystems.pandalib.hotreload")
}

evaluationDependsOn(":pandalib-common")
evaluationDependsOn(":pandalib-core-common")
evaluationDependsOn(":pandalib-core-neoforge")
evaluationDependsOn(":pandalib-networking-common")
evaluationDependsOn(":pandalib-networking-neoforge")
evaluationDependsOn(":pandalib-ui-common")
evaluationDependsOn(":pandalib-ui-neoforge")

base {
	archivesName.set("pandalib-neoforge")
}

val umbrellaCommonSourceSets = project(":pandalib-common").extensions.getByType<SourceSetContainer>()
val umbrellaCommonTestmod = umbrellaCommonSourceSets["testmod"]

val coreCommonSourceSets = project(":pandalib-core-common").extensions.getByType<SourceSetContainer>()
val coreNeoForgeSourceSets = project(":pandalib-core-neoforge").extensions.getByType<SourceSetContainer>()
val networkingCommonSourceSets = project(":pandalib-networking-common").extensions.getByType<SourceSetContainer>()
val networkingNeoForgeSourceSets = project(":pandalib-networking-neoforge").extensions.getByType<SourceSetContainer>()
val uiCommonSourceSets = project(":pandalib-ui-common").extensions.getByType<SourceSetContainer>()
val uiNeoForgeSourceSets = project(":pandalib-ui-neoforge").extensions.getByType<SourceSetContainer>()

val testmod = sourceSets.create("testmod") {
	compileClasspath += sourceSets["main"].output + umbrellaCommonSourceSets["main"].output + umbrellaCommonTestmod.output
	runtimeClasspath += sourceSets["main"].output + umbrellaCommonSourceSets["main"].output + umbrellaCommonTestmod.output
}

pandalibHotReload {
	watch(testmod)
	watch(umbrellaCommonTestmod)
}

neoForge {
	runs {
		create("client") {
			client()
			ideName = "NeoForge Client"
			ideFolderName = "NeoForge"
			gameDirectory.set(rootProject.file(".runs/client"))
		}
		create("server") {
			server()
			ideName = "NeoForge Server"
			ideFolderName = "NeoForge"
			gameDirectory.set(rootProject.file(".runs/server"))
		}
		create("testmodClient") {
			client()
			sourceSet = testmod
			ideName = "Test NeoForge Client"
			ideFolderName = "Test NeoForge"
			gameDirectory.set(rootProject.file(".runs/client"))
			// For trying the inspector's views and modes: -Ppandalib.inspector.view=ingame
			listOf("view", "mode").forEach { option ->
				providers.gradleProperty("pandalib.inspector.$option").orNull?.let { systemProperty("pandalib.inspector.$option", it) }
			}
			if (providers.gradleProperty("selfTest").isPresent) {
				// Drives the test mod and quits, in its own game directory. See SelfTest.
				gameDirectory.set(rootProject.file(".runs/selftest-neoforge"))
				systemProperty("pandalib.testmod.selftest", "true")
				// It drives the in-game panel
				systemProperty("pandalib.inspector.view", "ingame")
				programArguments.addAll("--quickPlaySingleplayer", "selftest")
			}
		}
		named("clientHotReload") {
			sourceSet = testmod
			gameDirectory.set(rootProject.file(".runs/client"))
			if (providers.gradleProperty("selfTest").isPresent) {
				gameDirectory.set(rootProject.file(".runs/selftest-neoforge"))
				systemProperty("pandalib.testmod.selftest", "hotreload")
				systemProperty("pandalib.inspector.view", "ingame")
				programArguments.addAll("--quickPlaySingleplayer", "selftest")
			}
		}
		create("testmodServer") {
			server()
			sourceSet = testmod
			ideName = "Test NeoForge Server"
			ideFolderName = "Test NeoForge"
			gameDirectory.set(rootProject.file(".runs/server"))
		}
	}

	mods {
		create("pandalib") {
			sourceSet(sourceSets.main.get())
			sourceSet(umbrellaCommonSourceSets["main"])
		}
		create("pandalib_core") {
			sourceSet(coreNeoForgeSourceSets["main"])
			sourceSet(coreCommonSourceSets["main"])
		}
		create("pandalib_networking") {
			sourceSet(networkingNeoForgeSourceSets["main"])
			sourceSet(networkingCommonSourceSets["main"])
		}
		create("pandalib_ui") {
			sourceSet(uiNeoForgeSourceSets["main"])
			sourceSet(uiCommonSourceSets["main"])
		}
		create("pandalib_test") {
			sourceSet(testmod)
			sourceSet(umbrellaCommonTestmod)
		}
	}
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
	api(project(":pandalib-core-neoforge"))
	api(project(":pandalib-networking-common"))
	api(project(":pandalib-networking-neoforge"))
	api(project(":pandalib-ui-common"))
	api(project(":pandalib-ui-neoforge"))

	jarJar(project(":pandalib-config"))
	jarJar(project(":pandalib-core-neoforge"))
	jarJar(project(":pandalib-networking-neoforge"))
	jarJar(project(":pandalib-ui-neoforge"))

	"testmodImplementation"(sourceSets["main"].output)
	"testmodImplementation"(umbrellaCommonTestmod.output)
	// A development tool: for the test mod only, never part of the library jar
	"testmodImplementation"(project(":pandalib-ui-inspector-neoforge"))

	"pandalibHotReloadAgent"(project(":pandalib-ui-hotreload-agent"))
}

configurePandaPublishing("pandalib-neoforge")
