plugins {
	id("pandalib.common")
}

base {
	archivesName.set("pandalib-ui-preview")
}

dependencies {
	api(project(":pandalib-ui-common"))

	// Everything the preview needs at run time, so adding this one dependency is enough: the Kotlin compiler for
	// recompiling edited files, and its serialization plugin for files that use @Serializable.
	runtimeOnly(libs.kotlin.compiler.embeddable)
	runtimeOnly(libs.kotlin.serialization.compiler.plugin)
}

kotlin {
	compilerOptions.optIn.add("dev.pandasystems.pandalib.ui.dev.PandaDevApi")
}

configurePandaPublishing("pandalib-ui-preview")
