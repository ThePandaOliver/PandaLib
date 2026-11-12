package dev.pandasystems.pandalib.ui.hotreload

import dev.pandasystems.pandalib.ui.dsl.UiScope
import java.lang.classfile.ClassFile
import java.lang.classfile.Instruction
import java.lang.classfile.instruction.InvokeDynamicInstruction
import java.lang.constant.DirectMethodHandleDesc
import java.lang.constant.MethodTypeDesc
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.nio.file.Files
import kotlin.jvm.internal.CallableReference
import kotlin.jvm.internal.ClassBasedDeclarationContainer
import kotlin.reflect.KFunction
import kotlin.reflect.jvm.javaMethod

internal sealed interface ResolvedAutoTarget {
	val ownerClass: Class<*>

	data class CallableMethod(
		override val ownerClass: Class<*>,
		val methodName: String,
		val boundReceiver: Any?
	) : ResolvedAutoTarget

	data class NamedClass(
		override val ownerClass: Class<*>
	) : ResolvedAutoTarget

	data class IndyLambda(
		override val ownerClass: Class<*>,
		val implMethodName: String,
		val implMethodDescriptor: String,
		val isStatic: Boolean,
		val expectedUiParamCount: Int,
		val enclosingMethodName: String,
		val enclosingMethodDescriptor: String,
		val uiLambdaOrdinal: Int,
		val capturedValues: Array<Any?>
	) : ResolvedAutoTarget
}

internal object LambdaTargetResolver {
	private const val LAMBDA_METAFACTORY_DESC = "Ljava/lang/invoke/LambdaMetafactory;"
	private val UI_SCOPE_DESCRIPTOR: String = "L" + UiScope::class.java.name.replace('.', '/') + ";"
	private val ARG_FIELD_REGEX = Regex("""arg\$(\d+)""")

	private val INTERNAL_FRAME_PREFIXES = listOf(
		"dev.pandasystems.pandalib.ui.hotreload.",
		"dev.pandasystems.pandalib.ui.surface.HudOverlayRegistry",
		"dev.pandasystems.pandalib.ui.fabric.",
		"dev.pandasystems.pandalib.ui.neoforge."
	)

	private val INTERNAL_SURFACE_CLASSES = setOf(
		"dev.pandasystems.pandalib.ui.surface.ComposableScreen",
		"dev.pandasystems.pandalib.ui.surface.ComposableContainerScreen",
		"dev.pandasystems.pandalib.ui.surface.ComposableHudHost"
	)

	fun resolve(candidate: Any, expectedUiParamCount: Int): ResolvedAutoTarget? {
		if (candidate is CallableReference) {
			return resolveCallableReference(candidate, expectedUiParamCount)
		}

		val clazz = candidate.javaClass
		if (clazz.isHidden || clazz.name.contains("\$\$Lambda")) {
			return resolveIndyLambda(candidate, expectedUiParamCount)
		}

		if (canInstantiateOrSingleton(clazz)) {
			return ResolvedAutoTarget.NamedClass(clazz)
		}

		return null
	}

	fun findRelocatedMethod(
		reloadedOwner: Class<*>,
		target: ResolvedAutoTarget.IndyLambda
	): Method? {
		val expectedTotalParams = target.capturedValues.size + target.expectedUiParamCount
		val exact = matchMethod(
			owner = reloadedOwner,
			name = target.implMethodName,
			expectedTotalParams = expectedTotalParams,
			capturedCount = target.capturedValues.size,
			isStatic = target.isStatic
		)
		if (exact != null && target.uiLambdaOrdinal < 0) {
			return exact
		}

		// Check enclosing method bytecode in the reloaded owner in case Kotlin renumbered $lambda$N
		val bytes = readClassBytes(reloadedOwner) ?: return exact
		val model = runCatching { ClassFile.of().parse(bytes) }.getOrNull() ?: return exact
		val enclosing = model.methods().firstOrNull {
			it.methodName().stringValue() == target.enclosingMethodName &&
				it.methodType().stringValue() == target.enclosingMethodDescriptor
		} ?: return exact
		val code = enclosing.code().orElse(null) ?: return exact

		val matchingIndys = ArrayList<InvokeDynamicInstruction>()
		for (element in code.elementList()) {
			if (element is InvokeDynamicInstruction &&
				matchesUiLambda(element, target.expectedUiParamCount, target.capturedValues.size)
			) {
				matchingIndys.add(element)
			}
		}

		val relocated = matchingIndys.getOrNull(target.uiLambdaOrdinal) ?: return exact
		val implHandle = relocated.bootstrapArgs().getOrNull(1) as? DirectMethodHandleDesc ?: return exact
		val relocatedOwnerName = implHandle.owner().descriptorString()
			.removePrefix("L")
			.removeSuffix(";")
			.replace('/', '.')
		val targetOwner = if (relocatedOwnerName == reloadedOwner.name) {
			reloadedOwner
		} else {
			runCatching { reloadedOwner.classLoader?.loadClass(relocatedOwnerName) }.getOrNull() ?: return exact
		}
		val relocatedIsStatic = implHandle.kind() == DirectMethodHandleDesc.Kind.STATIC
		return matchMethod(
			owner = targetOwner,
			name = implHandle.methodName(),
			expectedTotalParams = expectedTotalParams,
			capturedCount = target.capturedValues.size,
			isStatic = relocatedIsStatic
		) ?: exact
	}

	private fun matchMethod(
		owner: Class<*>,
		name: String,
		expectedTotalParams: Int,
		capturedCount: Int,
		isStatic: Boolean
	): Method? {
		val uiScopeIndex = if (isStatic) capturedCount else (capturedCount - 1).coerceAtLeast(0)
		val effectiveParamCount = if (isStatic) expectedTotalParams else expectedTotalParams - 1
		val match = owner.declaredMethods.firstOrNull { method ->
			method.name == name &&
				Modifier.isStatic(method.modifiers) == isStatic &&
				method.parameterCount == effectiveParamCount &&
				uiScopeIndex < method.parameterTypes.size &&
				method.parameterTypes[uiScopeIndex] == UiScope::class.java
		} ?: return null
		match.isAccessible = true
		return match
	}

	private fun resolveCallableReference(
		ref: CallableReference,
		expectedUiParamCount: Int
	): ResolvedAutoTarget? {
		val kFunc = ref as? KFunction<*>
		val javaMethod = runCatching { kFunc?.javaMethod }.getOrNull()
		val ownerClass = javaMethod?.declaringClass
			?: (ref.owner as? ClassBasedDeclarationContainer)?.jClass
			?: return null
		val methodName = javaMethod?.name ?: ref.name
		val bound = ref.boundReceiver
		val receiver = if (bound === CallableReference.NO_RECEIVER) null else bound
		if (javaMethod != null && javaMethod.parameterCount != expectedUiParamCount) {
			return null
		}
		return ResolvedAutoTarget.CallableMethod(
			ownerClass = ownerClass,
			methodName = methodName,
			boundReceiver = receiver
		)
	}

	private fun resolveIndyLambda(
		lambdaInstance: Any,
		expectedUiParamCount: Int
	): ResolvedAutoTarget.IndyLambda? {
		val capturedFields = lambdaInstance.javaClass.declaredFields
			.filter { !Modifier.isStatic(it.modifiers) }
			.sortedBy { fieldOrderKey(it.name) }

		val frames = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk { stream ->
			stream
				.dropWhile { frame -> isInternalFrame(frame.className) }
				.limit(10)
				.toList()
		}

		for (frame in frames) {
			val bci = frame.byteCodeIndex
			if (bci < 0) continue

			val declaringClass = frame.declaringClass
			val bytes = readClassBytes(declaringClass) ?: continue
			val classModel = runCatching { ClassFile.of().parse(bytes) }.getOrNull() ?: continue

			val methodDesc = frame.methodType.toMethodDescriptorString()
			val methodModel = classModel.methods().firstOrNull { method ->
				method.methodName().stringValue() == frame.methodName &&
					method.methodType().stringValue() == methodDesc
			} ?: continue

			val codeModel = methodModel.code().orElse(null) ?: continue
			var currentBci = 0
			val precedingMatches = ArrayList<InvokeDynamicInstruction>()

			for (element in codeModel.elementList()) {
				if (element is Instruction) {
					if (currentBci <= bci &&
						element is InvokeDynamicInstruction &&
						matchesUiLambda(element, expectedUiParamCount, capturedFields.size)
					) {
						precedingMatches.add(element)
					}
					currentBci += element.sizeInBytes()
				}
			}

			val candidate = precedingMatches.lastOrNull() ?: continue
			val ordinal = precedingMatches.size - 1
			val implHandle = candidate.bootstrapArgs().getOrNull(1) as? DirectMethodHandleDesc ?: continue
			val ownerBinaryName = implHandle.owner().descriptorString()
				.removePrefix("L")
				.removeSuffix(";")
				.replace('/', '.')

			val ownerClass = if (ownerBinaryName == declaringClass.name) {
				declaringClass
			} else {
				runCatching { declaringClass.classLoader?.loadClass(ownerBinaryName) }.getOrNull() ?: continue
			}

			val capturedValues = Array<Any?>(capturedFields.size) { idx ->
				val field = capturedFields[idx]
				if (!field.trySetAccessible()) {
					return null
				}
				field.get(lambdaInstance)
			}

			return ResolvedAutoTarget.IndyLambda(
				ownerClass = ownerClass,
				implMethodName = implHandle.methodName(),
				implMethodDescriptor = implHandle.invocationType().descriptorString(),
				isStatic = implHandle.kind() == DirectMethodHandleDesc.Kind.STATIC,
				expectedUiParamCount = expectedUiParamCount,
				enclosingMethodName = frame.methodName,
				enclosingMethodDescriptor = methodDesc,
				uiLambdaOrdinal = ordinal,
				capturedValues = capturedValues
			)
		}

		return null
	}

	private fun matchesUiLambda(
		indy: InvokeDynamicInstruction,
		expectedUiParamCount: Int,
		expectedCapturedCount: Int
	): Boolean {
		if (indy.bootstrapMethod().owner().descriptorString() != LAMBDA_METAFACTORY_DESC) {
			return false
		}
		if (indy.typeSymbol().parameterCount() != expectedCapturedCount) {
			return false
		}
		val args = indy.bootstrapArgs()
		if (args.size < 3) return false
		val instantiatedType = args[2] as? MethodTypeDesc ?: return false
		if (instantiatedType.parameterCount() != expectedUiParamCount) return false
		val firstParamDesc = instantiatedType.parameterType(0).descriptorString()
		return firstParamDesc == UI_SCOPE_DESCRIPTOR || firstParamDesc == "Ljava/lang/Object;"
	}

	private fun isInternalFrame(className: String): Boolean {
		if (className in INTERNAL_SURFACE_CLASSES) return true
		return INTERNAL_FRAME_PREFIXES.any { className.startsWith(it) }
	}

	private fun fieldOrderKey(name: String): Int {
		val match = ARG_FIELD_REGEX.matchEntire(name) ?: return Int.MAX_VALUE
		return match.groupValues[1].toIntOrNull() ?: Int.MAX_VALUE
	}

	private fun canInstantiateOrSingleton(clazz: Class<*>): Boolean {
		val hasInstance = runCatching {
			val field = clazz.getDeclaredField("INSTANCE")
			Modifier.isStatic(field.modifiers)
		}.getOrDefault(false)
		if (hasInstance) return true
		return runCatching { clazz.getDeclaredConstructor(); true }.getOrDefault(false)
	}

	private fun readClassBytes(clazz: Class<*>): ByteArray? {
		val resourceName = clazz.name.replace('.', '/') + ".class"
		clazz.classLoader?.getResourceAsStream(resourceName)?.use { stream ->
			return stream.readAllBytes()
		}
		val root = HotReloadEngine.resolveClassRoot(clazz) ?: return null
		val classFile = root.resolve(resourceName)
		if (Files.isRegularFile(classFile)) {
			return Files.readAllBytes(classFile)
		}
		return null
	}
}
