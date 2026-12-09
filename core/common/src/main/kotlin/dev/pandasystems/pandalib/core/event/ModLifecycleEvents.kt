package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms

class ModSetupEventContext(
	private val workEnqueuer: (Runnable) -> Unit = Runnable::run,
) {
	fun enqueueWork(work: Runnable) {
		workEnqueuer(work)
	}
}

object ModLifecycleEvents {
	@JvmStatic
	val commonSetup: Event<ModSetupEventContext>
		get() = CorePlatforms.common.events.commonSetup
}
