plugins {
	id("pandalib.neoforge")
}

evaluationDependsOn(":pandalib-common")
evaluationDependsOn(":pandalib-core-common")
evaluationDependsOn(":pandalib-core-neoforge")
evaluationDependsOn(":pandalib-networking-common")
evaluationDependsOn(":pandalib-networking-neoforge")

base {
	archivesName.set("pandalib-neoforge")
}

val umbrellaCommonSourceSets = project(":pandalib-common").extensions.getByType<SourceSetContainer>()
val umbrellaCommonTestmod = umbrellaCommonSourceSets["testmod"]

val coreCommonSourceSets = project(":pandalib-core-common").extensions.getByType<SourceSetContainer>()
val coreNeoForgeSourceSets = project(":pandalib-core-neoforge").extensions.getByType<SourceSetContainer>()
val networkingCommonSourceSets = project(":pandalib-networking-common").extensions.getByType<SourceSetContainer>()
val networkingNeoForgeSourceSets = project(":pandalib-networking-neoforge").extensions.getByType<SourceSetContainer>()

val testmod = sourceSets.create("testmod") {
	compileClasspath += sourceSets["main"].output + umbrellaCommonSourceSets["main"].output + umbrellaCommonTestmod.output
	runtimeClasspath += sourceSets["main"].output + umbrellaCommonSourceSets["main"].output + umbrellaCommonTestmod.output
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

	jarJar(project(":pandalib-config"))
	jarJar(project(":pandalib-core-neoforge"))
	jarJar(project(":pandalib-networking-neoforge"))
	jarJar(libs.bundles.runtime.jvm)

	additionalRuntimeClasspath(project(":pandalib-config"))
	additionalRuntimeClasspath(libs.bundles.runtime.jvm)

	"testmodImplementation"(sourceSets["main"].output)
	"testmodImplementation"(umbrellaCommonTestmod.output)
}

configurePandaPublishing("pandalib-neoforge")
configureModPublish("neoforge")
