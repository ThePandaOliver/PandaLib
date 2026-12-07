@file:Suppress("UnstableApiUsage")

plugins {
	alias(libs.plugins.publish.mod) apply false
}

allprojects {
	group = "dev.pandasystems"
	version = "1.0.0-SNAPSHOT"
}

// The hot reload Gradle plugin is an included build, so its tests need to be asked for
tasks.register("check") {
	dependsOn(gradle.includedBuild("gradle-plugin").task(":check"))
}
