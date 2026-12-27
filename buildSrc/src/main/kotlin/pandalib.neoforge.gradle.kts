import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.jvm.tasks.Jar

plugins {
	id("pandalib.kotlin")
	id("com.google.devtools.ksp")
	id("com.gradleup.shadow")
	id("net.neoforged.moddev")
}

val common = configurations.create("common") {
	isCanBeResolved = true
	isCanBeConsumed = false
}

val shadowCommon = configurations.create("shadowCommon") {
	isCanBeResolved = true
	isCanBeConsumed = false
}

neoForge {
	enable {
		version = project.property("neoforge_version") as String
	}
}

configurations.named("compileClasspath").configure {
	extendsFrom(common)
}
configurations.named("runtimeClasspath").configure {
	extendsFrom(common)
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

dependencies {
	"implementation"(libs.findLibrary("autoService-annotations").get())
	"ksp"(libs.findLibrary("autoService-ksp").get())
}

tasks.named<Jar>("jar") {
	archiveClassifier.set("dev")
}

val patchJarJarTask = tasks.register<PatchJarJarTask>("patchJarJar") {
	val jarJarTask = tasks.named("jarJar")
	dependsOn(jarJarTask)
	inputDirs.from(jarJarTask.map { it.outputs.files })
	outputDir.set(layout.buildDirectory.dir("generated/jarJarPatched"))
	// Nested libraries that could share a module name with another mod's copy from a different group. Add `group:artifact`.
	uniqueModuleNames.add("dev.eav.tomlkt:tomlkt-jvm")
}

val shadowJarTask = tasks.named<ShadowJar>("shadowJar") {
	configurations = listOf(shadowCommon)
	archiveClassifier.set("")
	mergeServiceFiles()
	from(patchJarJarTask)
}

configurations.named("apiElements").configure {
	outgoing.artifacts.clear()
	outgoing.artifact(shadowJarTask)
}

configurations.named("runtimeElements").configure {
	outgoing.artifacts.clear()
	outgoing.artifact(shadowJarTask)
}

tasks.named("assemble") {
	dependsOn(shadowJarTask)
}

setPrimaryBuildArchive(shadowJarTask)

// Fills in the mod metadata. A module overrides values in its own gradle.properties.
// The configuration cache cannot store a lambda that refers to the script or the project, so what the copy action uses
// is a local map of plain strings, made up front.
tasks.named<ProcessResources>("processResources") {
	val metadata: Map<String, String> = listOf(
		"mod_id", "mod_name", "mod_version", "mod_description", "mod_authors", "mod_license",
		"minecraft_version", "neoforge_version"
	).associateWith { project.property(it).toString() }
	val templates = listOf("META-INF/neoforge.mods.toml", "pack.mcmeta", "${project.name}.mixins.json")
	inputs.properties(metadata)
	filesMatching(templates) {
		expand(metadata)
	}
}
