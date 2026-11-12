package dev.pandasystems.pandalib.core

import dev.pandasystems.pandalib.core.lifecycle.ServerLifecycle

class PandaLibMain {
	init {
		instance = this
		ServerLifecycle.initialize()
	}

	companion object {
		lateinit var instance: PandaLibMain
			private set
	}
}
