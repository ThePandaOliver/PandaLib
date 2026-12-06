package dev.pandasystems.pandalib.ui.state

interface RememberObserver {
	fun onRemembered()
	fun onForgotten()
	fun onAbandoned()
}

class DisposableEffectScope {
	inline fun onDispose(crossinline onDisposeEffect: () -> Unit): DisposableEffectResult =
		object : DisposableEffectResult {
			override fun dispose() {
				onDisposeEffect()
			}
		}
}

interface DisposableEffectResult {
	fun dispose()
}
