import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.jvm.tasks.Jar
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.StandardCopyOption

plugins {
	id("pandalib.kotlin")
	id("com.google.devtools.ksp")
	id("net.fabricmc.fabric-loom")
	id("com.gradleup.shadow")
}

val common = configurations.create("common") {
	isCanBeResolved = true
	isCanBeConsumed = false
}

val shadowCommon = configurations.create("shadowCommon") {
	isCanBeResolved = true
	isCanBeConsumed = false
}

configurations.named("compileClasspath").configure {
	extendsFrom(common)
}
configurations.named("runtimeClasspath").configure {
	extendsFrom(common)
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

dependencies {
	"minecraft"("com.mojang:minecraft:${project.property("minecraft_version")}")
	"implementation"("net.fabricmc:fabric-loader:${project.property("fabric_loader_version")}")
	"implementation"("net.fabricmc.fabric-api:fabric-api:${project.property("fabric_api_version")}")

	"implementation"(libs.findLibrary("autoService-annotations").get())
	"ksp"(libs.findLibrary("autoService-ksp").get())
}

tasks.named<Jar>("jar") {
	archiveClassifier.set("dev")
}

val devJarFile = tasks.named<Jar>("jar").flatMap { it.archiveFile }

val shadowJarTask = tasks.named<ShadowJar>("shadowJar") {
	configurations = listOf(shadowCommon)
	archiveClassifier.set("")
	mergeServiceFiles()
	from(tasks.named("processIncludeJars")) {
		into("META-INF/jars")
	}

	// Loom lists nested jars in the fabric.mod.json of `jar` only. Without that list Fabric Loader ignores them, so
	// the published jar takes that file over.
	inputs.file(devJarFile)
	val devJar = devJarFile
	doLast {
		FileSystems.newFileSystem(devJar.get().asFile.toPath()).use { source ->
			val modJson = source.getPath("fabric.mod.json")
			if (Files.exists(modJson)) {
				FileSystems.newFileSystem((this as ShadowJar).archiveFile.get().asFile.toPath()).use { target ->
					Files.copy(modJson, target.getPath("fabric.mod.json"), StandardCopyOption.REPLACE_EXISTING)
				}
			}
		}
	}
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
