package dev.pandasystems.pandalib.ui.dev

import dev.pandasystems.pandalib.ui.components.display.Text
import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.components.layout.Column
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.background
import dev.pandasystems.pandalib.ui.modifier.border
import dev.pandasystems.pandalib.ui.modifier.fillMaxSize
import dev.pandasystems.pandalib.ui.modifier.padding
import dev.pandasystems.pandalib.ui.render.PandaTheme
import dev.pandasystems.pandalib.ui.unit.Alignment
import dev.pandasystems.pandalib.ui.unit.Arrangement

/** Shown instead of a surface's content when its UI code threw while dev tools were on. */
internal fun UiScope.DevErrorCard(error: Throwable) {
	val lines = describe(error)
	Box(
		modifier = Modifier.fillMaxSize().padding(12),
		contentAlignment = Alignment.Center
	) {
		Column(
			modifier = Modifier
				.background(0xDD2A1215.toInt())
				.border(1, 0xFFEF4444.toInt())
				.padding(10),
			verticalArrangement = Arrangement.spacedBy(4)
		) {
			Text("UI error", color = 0xFFFCA5A5.toInt())
			for (line in lines) {
				Text(text = line, color = PandaTheme.Colors.TextPrimary)
			}
		}
	}
}

private fun describe(error: Throwable): List<String> {
	val head = "${error::class.simpleName}: ${error.message ?: "no message"}".lines().filter { it.isNotBlank() }.take(4)
	val missing = generateSequence(error) { it.cause }.firstOrNull { it is ClassNotFoundException }?.message
	val hint = when {
		missing != null -> missing.lines().filter { it.isNotBlank() }.take(3)
		// HotSwap renamed a lambda that an older instance still points to.
		error is NoSuchMethodError || error is LinkageError || error is AbstractMethodError ->
			listOf("The code changed under a live lambda. Reopen the screen.")
		else -> emptyList()
	}
	val where = firstUserFrame(error)?.let { listOf("at $it") } ?: emptyList()
	return head + where + hint
}

/** The first stack frame that is not library, JDK or Kotlin code: where the error comes from in the user's UI. */
internal fun firstUserFrame(error: Throwable): SourceFrame? {
	val element = error.stackTrace.firstOrNull { e ->
		val c = e.className
		e.fileName != null && e.lineNumber > 0 &&
			!c.startsWith("java.") && !c.startsWith("jdk.") && !c.startsWith("kotlin.") &&
			!c.startsWith("kotlinx.") && !c.startsWith("net.minecraft.") &&
			!(c.startsWith("dev.pandasystems.pandalib.ui.") && '.' in c.removePrefix("dev.pandasystems.pandalib.ui."))
	} ?: return null
	return SourceFrame(element.className, element.methodName, element.fileName!!, element.lineNumber)
}
