import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.jvm.tasks.Jar

plugins {
	id("pandalib.kotlin")
	id("com.gradleup.shadow")
}

base {
	archivesName.set("pandalib-config")
}

// Internal-only libraries. They are merged into the jar and relocated, so they can never clash with another mod's copy.
val shaded = configurations.create("shaded") {
	isCanBeResolved = true
	isCanBeConsumed = false
}

configurations.named("compileOnly") { extendsFrom(shaded) }
configurations.named("testImplementation") { extendsFrom(shaded) }

dependencies {
	"shaded"(libs.tomlkt.jvm)
	"shaded"(libs.kaml.jvm)
}

tasks.named<Jar>("jar") {
	archiveClassifier.set("dev")
}

val shadowJarTask = tasks.named<ShadowJar>("shadowJar") {
	configurations = listOf(shaded)
	archiveClassifier.set("")
	mergeServiceFiles()
	// Only the module's own classes plus the shaded libraries; everything else comes from the platform.
	from(sourceSets.main.map { it.output })
	dependencies {
		exclude(dependency("org.jetbrains:.*"))
		exclude(dependency("org.jetbrains.kotlin:.*"))
		exclude(dependency("org.jetbrains.kotlinx:.*"))
	}

	val prefix = "dev.pandasystems.pandalib.config.shaded"
	// The comment annotations are what users put on their config classes, so they keep their original names.
	relocate("dev.eav.tomlkt", "$prefix.tomlkt") { exclude("dev/eav/tomlkt/TomlComment*") }
	relocate("com.charleskorn.kaml", "$prefix.kaml") { exclude("com/charleskorn/kaml/YamlComment*") }
	relocate("it.krzeminski.snakeyaml", "$prefix.snakeyaml")
	relocate("okio", "$prefix.okio")
	relocate("net.thauvin.erik.urlencoder", "$prefix.urlencoder")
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

configurePandaPublishing("pandalib-config")
