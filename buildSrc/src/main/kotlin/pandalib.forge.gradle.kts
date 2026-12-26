import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import net.neoforged.moddevgradle.legacyforge.tasks.RemapJar
import org.gradle.jvm.tasks.Jar

plugins {
	id("pandalib.kotlin")
	id("com.google.devtools.ksp")
	id("com.gradleup.shadow")
	id("net.neoforged.moddev.legacyforge")
}

repositories {
	maven {
		name = "Kotlin for Forge"
		url = uri("https://thedarkcolour.github.io/KotlinForForge/")
		content {
			includeGroup("thedarkcolour")
		}
	}
}

val common = configurations.create("common") {
	isCanBeResolved = true
	isCanBeConsumed = false
}

val shadowCommon = configurations.create("shadowCommon") {
	isCanBeResolved = true
	isCanBeConsumed = false
}

legacyForge {
	version = project.property("forge_version") as String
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

val stripJarJarModuleInfoTask = tasks.register<StripJarJarModuleInfoTask>("stripJarJarModuleInfo") {
	val jarJarTask = tasks.named("jarJar")
	dependsOn(jarJarTask)
	inputDirs.from(jarJarTask.map { it.outputs.files })
	outputDir.set(layout.buildDirectory.dir("generated/jarJarStripped"))
}

val shadowJarTask = tasks.named<ShadowJar>("shadowJar") {
	configurations = listOf(shadowCommon)
	archiveClassifier.set("dev-shadow")
	mergeServiceFiles()
	from(stripJarJarModuleInfoTask)
}

val reobfJarTask = tasks.named<RemapJar>("reobfJar") {
	dependsOn(shadowJarTask)
	input.set(shadowJarTask.flatMap { it.archiveFile })
	archiveClassifier.set("")
}

tasks.named("assemble") {
	dependsOn(reobfJarTask)
}

setPrimaryBuildArchive(reobfJarTask)

tasks.named<ProcessResources>("processResources") {
	val metadata: Map<String, String> = listOf(
		"mod_id", "mod_name", "mod_version", "mod_description", "mod_authors", "mod_license",
		"minecraft_version", "forge_version"
	).associateWith { project.property(it).toString() }
	val templates = listOf("META-INF/mods.toml", "pack.mcmeta", "${project.name}.mixins.json")
	inputs.properties(metadata)
	filesMatching(templates) {
		expand(metadata)
	}
}
