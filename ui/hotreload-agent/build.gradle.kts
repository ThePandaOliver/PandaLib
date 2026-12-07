plugins {
	`java-library`
	`maven-publish`
}

// The hot reload Java agent. It runs on the system class loader of a development client, so it depends on nothing but
// the JDK, and nothing depends on it at compile time.

base {
	archivesName.set("pandalib-ui-hotreload-agent")
}

repositories {
	mavenCentral()
}

java {
	toolchain.languageVersion.set(JavaLanguageVersion.of(25))
	withSourcesJar()
}

dependencies {
	testImplementation(platform(libs.junit.bom))
	testImplementation(libs.junit.jupiter)
	testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.jar {
	manifest.attributes(
		"Premain-Class" to "dev.pandasystems.pandalib.hotreload.agent.HotReloadAgent",
		"Can-Redefine-Classes" to "true"
	)
}

tasks.test {
	useJUnitPlatform()
}

publishing {
	publications.create<MavenPublication>("maven") {
		from(components["java"])
		artifactId = "pandalib-ui-hotreload-agent"
	}
	repositories.maven {
		name = "LocalRepo"
		url = uri(providers.gradleProperty("LocalRepo").getOrElse("${rootProject.layout.buildDirectory.get()}/repo"))
	}
}
