plugins {
	id("pandalib.common")
}

base {
	archivesName.set("pandalib-common")
}

val testmod = sourceSets.create("testmod") {
	compileClasspath += sourceSets["main"].output
	runtimeClasspath += sourceSets["main"].output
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
	api(project(":pandalib-config"))
	api(project(":pandalib-core-common"))
	api(project(":pandalib-networking-common"))
	api(project(":pandalib-ui-common"))

	"testmodImplementation"(sourceSets["main"].output)
}

configurePandaPublishing("pandalib-common")

// Lambdas compiled to named classes can be hot reloaded when passed as UI content.
tasks.named<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>("compileTestmodKotlin") {
	compilerOptions.freeCompilerArgs.add("-Xlambdas=class")
}

// Opens the UI preview window for the test mod: ./gradlew :pandalib-common:uiPreview
dependencies {
	"testmodRuntimeOnly"(project(":pandalib-ui-preview"))
}
registerUiPreviewTask(testmod)
