plugins {
	`kotlin-dsl`
	`maven-publish`
}

// Published next to the library, with the same version, so the plugin knows which agent to fetch.
group = "dev.pandasystems"
version = "1.0.0-SNAPSHOT"

kotlin {
	jvmToolchain(25)
}

tasks.jar {
	manifest.attributes("Implementation-Version" to project.version)
}

gradlePlugin {
	plugins.create("hotReload") {
		id = "dev.pandasystems.pandalib.hotreload"
		implementationClass = "dev.pandasystems.pandalib.gradle.HotReloadPlugin"
		displayName = "PandaLib hot reload"
		description = "Runs a Minecraft client that reloads changed code."
	}
}

publishing.repositories.maven {
	name = "LocalRepo"
	url = uri(providers.gradleProperty("LocalRepo").getOrElse("../build/repo"))
}

dependencies {
	testImplementation(gradleTestKit())
	testImplementation(platform("org.junit:junit-bom:5.13.4"))
	testImplementation("org.junit.jupiter:junit-jupiter")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
	useJUnitPlatform()
}
