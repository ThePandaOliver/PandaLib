package dev.pandasystems.pandalib.ui.hotreload

import java.lang.reflect.Field
import java.lang.reflect.Modifier

/**
 * Carries live state across a class reload so that nothing has to be excluded from hot reload.
 *
 * When a class is reloaded in a fresh classloader, its static initializer runs again and creates new
 * state holders. This copies the previous values of the old class (Kotlin `object` / companion / static
 * fields) onto the new class, as long as the value can safely cross the classloader boundary:
 *  - mutable (`var` / non-final) fields are carried over when their type is shared between both versions
 *  - final fields are only carried over when they hold UI state (see [SHARED_STATE_PREFIXES]), so that
 *    editing a constant or an initial collection still takes effect.
 */
internal object StateMigrator {
	private val SHARED_STATE_PREFIXES = listOf(
		"dev.pandasystems.pandalib.ui.state.",
		"kotlinx.coroutines.flow.",
		"java.util.concurrent.atomic."
	)

	private val SKIPPED_FIELDS = setOf("INSTANCE", "Companion", "\$stable", "\$VALUES", "\$ENTRIES")

	fun migrate(old: Class<*>, new: Class<*>) {
		if (old === new) return

		migrateStaticFields(old, new)

		val oldInstance = staticValue(old, "INSTANCE")
		val newInstance = staticValue(new, "INSTANCE")
		if (oldInstance != null && newInstance != null) {
			copyInstanceFields(old, new, oldInstance, newInstance)
		}

		val oldCompanion = staticValue(old, "Companion")
		val newCompanion = staticValue(new, "Companion")
		if (oldCompanion != null && newCompanion != null) {
			copyInstanceFields(oldCompanion.javaClass, newCompanion.javaClass, oldCompanion, newCompanion)
		}
	}

	private fun migrateStaticFields(old: Class<*>, new: Class<*>) {
		for (field in new.declaredFields) {
			if (!Modifier.isStatic(field.modifiers) || field.isSynthetic || field.name in SKIPPED_FIELDS) continue
			val oldField = findField(old, field) ?: continue
			runCatching {
				oldField.isAccessible = true
				val value = oldField.get(null)
				if (shouldCopy(field, value)) {
					field.isAccessible = true
					setStatic(field, value)
				}
			}
		}
	}

	private fun copyInstanceFields(old: Class<*>, new: Class<*>, oldObject: Any, newObject: Any) {
		for (field in new.declaredFields) {
			if (Modifier.isStatic(field.modifiers) || field.isSynthetic) continue
			val oldField = findField(old, field) ?: continue
			runCatching {
				oldField.isAccessible = true
				val value = oldField.get(oldObject)
				if (shouldCopy(field, value)) {
					field.isAccessible = true
					field.set(newObject, value)
				}
			}
		}
	}

	private fun findField(owner: Class<*>, like: Field): Field? =
		owner.declaredFields.firstOrNull {
			it.name == like.name && it.type == like.type && Modifier.isStatic(it.modifiers) == Modifier.isStatic(like.modifiers)
		}

	private fun shouldCopy(target: Field, value: Any?): Boolean {
		val isFinal = Modifier.isFinal(target.modifiers)
		if (value == null) return !isFinal
		if (!target.type.isPrimitive && !target.type.isInstance(value)) return false
		if (!isFinal) return true
		val valueClass = value.javaClass.name
		return SHARED_STATE_PREFIXES.any { valueClass.startsWith(it) }
	}

	private fun staticValue(owner: Class<*>, name: String): Any? =
		runCatching {
			val field = owner.getDeclaredField(name)
			if (!Modifier.isStatic(field.modifiers)) return null
			field.isAccessible = true
			field.get(null)
		}.getOrNull()

	private fun setStatic(field: Field, value: Any?) {
		if (!Modifier.isFinal(field.modifiers)) {
			field.set(null, value)
			return
		}
		// Static final fields (e.g. a top-level `val state = mutableStateOf(..)`) cannot be set through
		// normal reflection, so use Unsafe where it is available. Dev-only; silently skipped otherwise.
		val unsafe = UnsafeAccess.instance ?: return
		val base = UnsafeAccess.staticFieldBase.invoke(unsafe, field)
		val offset = UnsafeAccess.staticFieldOffset.invoke(unsafe, field) as Long
		UnsafeAccess.putReference.invoke(unsafe, base, offset, value)
	}

	private object UnsafeAccess {
		private val unsafeClass: Class<*>? = runCatching { Class.forName("sun.misc.Unsafe") }.getOrNull()

		val instance: Any? = runCatching {
			val f = unsafeClass!!.getDeclaredField("theUnsafe")
			f.isAccessible = true
			f.get(null)
		}.getOrNull()

		val staticFieldBase by lazy { unsafeClass!!.getMethod("staticFieldBase", Field::class.java) }
		val staticFieldOffset by lazy { unsafeClass!!.getMethod("staticFieldOffset", Field::class.java) }
		val putReference by lazy {
			unsafeClass!!.getMethod("putObject", Any::class.java, Long::class.javaPrimitiveType, Any::class.java)
		}
	}
}
