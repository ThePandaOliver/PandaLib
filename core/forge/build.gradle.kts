plugins {
	id("pandalib.forge")
}

evaluationDependsOn(":pandalib-core-common")

base {
	archivesName.set("pandalib-core-forge")
}

legacyForge {
	mixin {
		add(sourceSets.main.get(), "pandalib-core-forge.refmap.json")
		config("pandalib-core-forge.mixins.json")
	}
}

tasks.named<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>("shadowJar") {
	dependsOn(tasks.named("compileJava"))
	from(layout.buildDirectory.dir("mixin")) {
		include("pandalib-core-forge.refmap.json")
	}
}

dependencies {
	"annotationProcessor"("org.spongepowered:mixin:0.8.5:processor")
	"common"(project(":pandalib-core-common")) { isTransitive = false }
	"shadowCommon"(project(":pandalib-core-common")) { isTransitive = false }
}

configurePandaPublishing("pandalib-core-forge")
