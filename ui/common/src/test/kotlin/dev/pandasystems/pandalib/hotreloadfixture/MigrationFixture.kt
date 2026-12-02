package dev.pandasystems.pandalib.hotreloadfixture

import dev.pandasystems.pandalib.ui.state.mutableStateOf

/** Loaded through a second classloader by StateMigrationTest; not part of the library. */
object MigrationFixture {
	val shared = mutableStateOf(0)
	var counter = 0
	val constant = "original"
}
