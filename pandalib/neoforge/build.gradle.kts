plugins {
	id("pandalib.neoforge")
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
			// UI hot reload: the test mod's classes and sources span several Gradle modules, and NeoForge reports
			// them as one composite, so tell the hot reload engine where they really are.
			val pathSep = File.pathSeparator
			systemProperty(
				"pandalib.ui.hotreload.srcDirs",
				run {
					(umbrellaCommonTestmod.allSource.srcDirs + testmod.allSource.srcDirs)
						.filter { it.isDirectory && (it.name == "kotlin" || it.name == "java") }
						.joinToString(pathSep) { it.absolutePath }
				}
			)
			systemProperty(
				"pandalib.ui.hotreload.dirs",
				run {
					(umbrellaCommonTestmod.output.classesDirs.files + testmod.output.classesDirs.files)
						.joinToString(pathSep) { it.absolutePath }
				}
			)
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
	"testmodRuntimeOnly"(libs.kotlin.compiler.embeddable)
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
		"neoforge_version" to project.property("neoforge_version")
	)
	inputs.properties(replaceProperties)
	filesMatching(listOf("META-INF/neoforge.mods.toml", "pack.mcmeta")) {
		expand(replaceProperties)
	}
}

configurePandaPublishing("pandalib-neoforge")
