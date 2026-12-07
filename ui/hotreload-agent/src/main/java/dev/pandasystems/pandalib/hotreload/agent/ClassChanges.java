package dev.pandasystems.pandalib.hotreload.agent;

import java.lang.classfile.Annotation;
import java.lang.classfile.AnnotationElement;
import java.lang.classfile.AnnotationValue;
import java.lang.classfile.Attributes;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeElement;
import java.lang.classfile.CodeModel;
import java.lang.classfile.Instruction;
import java.lang.classfile.Label;
import java.lang.classfile.MethodModel;
import java.lang.classfile.instruction.*;
import java.lang.reflect.AccessFlag;
import java.util.*;

/** What differs between two versions of a class, as far as redefining it cannot apply the difference. */
public final class ClassChanges {
	private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";

	private ClassChanges() {
	}

	/** Why a restart is needed to see a change fully. */
	public record Result(boolean hierarchyChanged, List<String> reasons) {
		public boolean needsRestart() {
			return !reasons.isEmpty();
		}
	}

	public static Result compare(byte[] before, byte[] after) {
		ClassModel old = ClassFile.of().parse(before);
		ClassModel now = ClassFile.of().parse(after);
		String name = simpleName(now);
		List<String> reasons = new ArrayList<>();

		boolean hierarchy = !Objects.equals(superName(old), superName(now)) || !interfaces(old).equals(interfaces(now));
		if (hierarchy) reasons.add("class hierarchy of " + name + " changed");

		boolean enumChanged = !enumConstants(old).equals(enumConstants(now));
		if (enumChanged) reasons.add("enum constants of " + name + " changed");

		// An enum's initializer changes along with its constants, and Compose's singletons are initialized again.
		if (!enumChanged && !isComposableSingletons(now.thisClass().asInternalName())
			&& !initializer(old).equals(initializer(now))) {
			reasons.add("static initializer of " + name + " changed");
		}
		return new Result(hierarchy, reasons);
	}

	/** Whether {@code internalName} is one of the Compose compiler's holders of lambda instances. */
	public static boolean isComposableSingletons(String internalName) {
		return internalName.substring(internalName.lastIndexOf('/') + 1).startsWith("ComposableSingletons$");
	}

	public static boolean isMixin(byte[] bytes) {
		return annotations(ClassFile.of().parse(bytes)).stream().anyMatch(a -> a.className().equalsString(MIXIN));
	}

	/** Whether the Mixin targets or injection points differ: everything the annotations of the class and members say. */
	public static boolean mixinTargetsChanged(byte[] before, byte[] after) {
		return !mixinShape(ClassFile.of().parse(before)).equals(mixinShape(ClassFile.of().parse(after)));
	}

	private static String simpleName(ClassModel model) {
		String internal = model.thisClass().asInternalName();
		return internal.substring(internal.lastIndexOf('/') + 1);
	}

	private static String superName(ClassModel model) {
		return model.superclass().map(c -> c.asInternalName()).orElse(null);
	}

	private static Set<String> interfaces(ClassModel model) {
		Set<String> names = new TreeSet<>();
		model.interfaces().forEach(c -> names.add(c.asInternalName()));
		return names;
	}

	private static List<String> enumConstants(ClassModel model) {
		return model.fields().stream()
			.filter(f -> f.flags().has(AccessFlag.ENUM))
			.map(f -> f.fieldName().stringValue())
			.toList();
	}

	/** The static initializer's instructions in a form that ignores line numbers and constant pool order. */
	private static List<String> initializer(ClassModel model) {
		for (MethodModel method : model.methods()) {
			if (!method.methodName().equalsString("<clinit>")) continue;
			CodeModel code = method.code().orElse(null);
			if (code == null) break;
			Map<Label, Integer> labels = new HashMap<>();
			int index = 0;
			for (CodeElement element : code) {
				if (element instanceof LabelTarget target) labels.put(target.label(), index);
				else if (element instanceof Instruction) index++;
			}
			List<String> out = new ArrayList<>();
			for (CodeElement element : code) {
				if (!(element instanceof Instruction instruction)) continue;
				// Compose records how stable a class is here, which says nothing about the program's state.
				if (instruction instanceof FieldInstruction field && field.name().equalsString("$stable") && !out.isEmpty()) {
					out.removeLast();
					continue;
				}
				out.add(render(instruction, labels));
			}
			if (out.equals(List.of("RETURN"))) return List.of();
			return out;
		}
		return List.of();
	}

	private static String render(Instruction instruction, Map<Label, Integer> labels) {
		String operand = switch (instruction) {
			case ConstantInstruction c -> String.valueOf(c.constantValue());
			case FieldInstruction f -> f.owner().asInternalName() + "." + f.name() + ":" + f.type();
			case InvokeInstruction m -> m.owner().asInternalName() + "." + m.name() + ":" + m.type();
			case InvokeDynamicInstruction d -> d.name() + ":" + d.type() + d.bootstrapMethod() + d.bootstrapArgs();
			case NewObjectInstruction n -> n.className().asInternalName();
			case NewReferenceArrayInstruction a -> a.componentType().asInternalName();
			case NewMultiArrayInstruction a -> a.arrayType().asInternalName() + a.dimensions();
			case NewPrimitiveArrayInstruction a -> a.typeKind().toString();
			case TypeCheckInstruction t -> t.type().asInternalName();
			case LoadInstruction l -> String.valueOf(l.slot());
			case StoreInstruction s -> String.valueOf(s.slot());
			case IncrementInstruction i -> i.slot() + "+" + i.constant();
			case BranchInstruction b -> String.valueOf(labels.get(b.target()));
			case TableSwitchInstruction s -> labels.get(s.defaultTarget()) + " " + s.cases().stream().map(c -> c.caseValue() + ">" + labels.get(c.target())).toList();
			case LookupSwitchInstruction s -> labels.get(s.defaultTarget()) + " " + s.cases().stream().map(c -> c.caseValue() + ">" + labels.get(c.target())).toList();
			default -> "";
		};
		return operand.isEmpty() ? instruction.opcode().name() : instruction.opcode().name() + " " + operand;
	}

	private static List<Annotation> annotations(java.lang.classfile.AttributedElement element) {
		List<Annotation> out = new ArrayList<>();
		element.findAttribute(Attributes.runtimeInvisibleAnnotations()).ifPresent(a -> out.addAll(a.annotations()));
		element.findAttribute(Attributes.runtimeVisibleAnnotations()).ifPresent(a -> out.addAll(a.annotations()));
		return out;
	}

	private static List<String> mixinShape(ClassModel model) {
		List<String> out = new ArrayList<>();
		annotations(model).forEach(a -> out.add("class " + render(a)));
		model.fields().forEach(f -> annotations(f).forEach(a -> out.add(f.fieldName().stringValue() + " " + render(a))));
		model.methods().forEach(m -> annotations(m).forEach(a ->
			out.add(m.methodName().stringValue() + m.methodType().stringValue() + " " + render(a))));
		Collections.sort(out);
		return out;
	}

	private static String render(Annotation annotation) {
		// Kotlin's metadata changes with any edit and targets nothing.
		if (annotation.className().equalsString("Lkotlin/Metadata;")) return "";
		StringBuilder out = new StringBuilder(annotation.className().stringValue()).append('(');
		for (AnnotationElement element : annotation.elements()) {
			out.append(element.name().stringValue()).append('=').append(render(element.value())).append(',');
		}
		return out.append(')').toString();
	}

	private static String render(AnnotationValue value) {
		return switch (value) {
			case AnnotationValue.OfString s -> s.stringValue();
			case AnnotationValue.OfConstant c -> String.valueOf(c.resolvedValue());
			case AnnotationValue.OfClass c -> c.className().stringValue();
			case AnnotationValue.OfEnum e -> e.constantName().stringValue();
			case AnnotationValue.OfAnnotation a -> render(a.annotation());
			case AnnotationValue.OfArray a -> a.values().stream().map(ClassChanges::render).toList().toString();
		};
	}
}
