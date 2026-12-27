plugins {
	id("pandalib.forge")
}

evaluationDependsOn(":pandalib-common")
evaluationDependsOn(":pandalib-core-common")
evaluationDependsOn(":pandalib-core-forge")
evaluationDependsOn(":pandalib-networking-common")
evaluationDependsOn(":pandalib-networking-forge")

base {
	archivesName.set("pandalib-forge")
}

val umbrellaCommonSourceSets = project(":pandalib-common").extensions.getByType<SourceSetContainer>()
val umbrellaCommonTestmod = umbrellaCommonSourceSets["testmod"]

val coreCommonSourceSets = project(":pandalib-core-common").extensions.getByType<SourceSetContainer>()
val coreForgeSourceSets = project(":pandalib-core-forge").extensions.getByType<SourceSetContainer>()
val networkingCommonSourceSets = project(":pandalib-networking-common").extensions.getByType<SourceSetContainer>()
val networkingForgeSourceSets = project(":pandalib-networking-forge").extensions.getByType<SourceSetContainer>()

val testmod = sourceSets.create("testmod") {
	compileClasspath += sourceSets["main"].output + umbrellaCommonSourceSets["main"].output + umbrellaCommonTestmod.output
	runtimeClasspath += sourceSets["main"].output + umbrellaCommonSourceSets["main"].output + umbrellaCommonTestmod.output
}

legacyForge {
	runs.configureEach {
		// Dev runs have no jar manifest, so Mixin has to be told about the configs directly.
		programArguments.addAll("--mixin.config", "pandalib-core-forge.mixins.json")
	}
	runs {
		create("client") {
			client()
			ideName = "Forge Client"
			ideFolderName = "Forge"
			disableIdeRun()
			gameDirectory.set(rootProject.file(".runs/client"))
		}
		create("server") {
			server()
			ideName = "Forge Server"
			ideFolderName = "Forge"
			disableIdeRun()
			gameDirectory.set(rootProject.file(".runs/server"))
		}
		create("testmodClient") {
			client()
			sourceSet = testmod
			ideName = "Test Forge Client"
			ideFolderName = "Test Forge"
			disableIdeRun()
			gameDirectory.set(rootProject.file(".runs/client"))
		}
		create("testmodServer") {
			server()
			sourceSet = testmod
			ideName = "Test Forge Server"
			ideFolderName = "Test Forge"
			disableIdeRun()
			gameDirectory.set(rootProject.file(".runs/server"))
		}
	}

	mods {
		create("pandalib") {
			sourceSet(sourceSets.main.get())
			sourceSet(umbrellaCommonSourceSets["main"])
		}
		create("pandalib_core") {
			sourceSet(coreForgeSourceSets["main"])
			sourceSet(coreCommonSourceSets["main"])
		}
		create("pandalib_networking") {
			sourceSet(networkingForgeSourceSets["main"])
			sourceSet(networkingCommonSourceSets["main"])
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
	api(project(":pandalib-core-forge"))
	api(project(":pandalib-networking-common"))
	api(project(":pandalib-networking-forge"))

	jarJar(project(":pandalib-config"))
	jarJar(project(":pandalib-core-forge"))
	jarJar(project(":pandalib-networking-forge"))
	jarJar(libs.bundles.runtime.jvm.forge)

	additionalRuntimeClasspath(project(":pandalib-config"))
	additionalRuntimeClasspath(libs.bundles.runtime.jvm.forge)

	"testmodImplementation"(sourceSets["main"].output)
	"testmodImplementation"(umbrellaCommonTestmod.output)
}

configurePandaPublishing("pandalib-forge")
configureModPublish("forge")
