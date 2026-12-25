plugins {
	id("pandalib.fabric")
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

	"include"(project(":pandalib-config"))
	"include"(project(":pandalib-core-fabric"))
	"include"(project(":pandalib-networking-fabric"))
	"include"(libs.bundles.runtime.jvm)

	"testmodImplementation"(sourceSets["main"].output)
	"testmodImplementation"(umbrellaCommonTestmod.output)
}

loom {
	runs {
		named("client") {
			client()
			displayName = "Fabric Client"
			ideConfigFolder = "Fabric"
			generateRunConfig = true
			runDirectory = rootProject.file(".runs/client")
		}
		named("server") {
			server()
			displayName = "Fabric Server"
			ideConfigFolder = "Fabric"
			generateRunConfig = true
			runDirectory = rootProject.file(".runs/server")
		}
		create("testmodClient") {
			client()
			sourceSet = "testmod"
			displayName = "Test Fabric Client"
			ideConfigFolder = "Test Fabric"
			generateRunConfig = true
			runDirectory = rootProject.file(".runs/client")
		}
		create("testmodServer") {
			server()
			sourceSet = "testmod"
			displayName = "Test Fabric Server"
			ideConfigFolder = "Test Fabric"
			generateRunConfig = true
			runDirectory = rootProject.file(".runs/server")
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
configureModPublish("fabric")
