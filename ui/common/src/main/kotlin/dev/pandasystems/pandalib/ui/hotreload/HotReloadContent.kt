package dev.pandasystems.pandalib.ui.hotreload

import dev.pandasystems.pandalib.ui.dsl.UiScope

fun interface HotReloadContent {
	fun UiScope.render()
}

fun interface HotReloadContainerContent<T> {
	fun UiScope.render(menu: T)
}
