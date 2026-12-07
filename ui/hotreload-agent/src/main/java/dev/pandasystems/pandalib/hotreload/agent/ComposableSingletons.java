package dev.pandasystems.pandalib.hotreload.agent;

import java.lang.classfile.ClassBuilder;
import java.lang.classfile.ClassElement;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeElement;
import java.lang.classfile.FieldModel;
import java.lang.classfile.Instruction;
import java.lang.classfile.MethodModel;
import java.lang.classfile.instruction.FieldInstruction;
import java.lang.classfile.instruction.NewObjectInstruction;
import java.lang.constant.ConstantDescs;
import java.lang.constant.MethodTypeDesc;
import java.lang.reflect.AccessFlag;
import java.util.ArrayList;
import java.util.List;

/**
 * The Compose compiler keeps lambdas without captures in static fields of {@code ComposableSingletons$...} classes,
 * assigned by the static initializer. Redefining a class does not run that again, so a lambda added by an edit would
 * stay null. This gives each such class a method that assigns the lambdas again.
 */
public final class ComposableSingletons {
	public static final String REINITIALIZE = "$pandalib$reinitialize";

	private ComposableSingletons() {
	}

	public static byte[] instrument(byte[] bytes) {
		ClassFile classFile = ClassFile.of();
		ClassModel model = classFile.parse(bytes);
		String self = model.thisClass().asInternalName();
		List<CodeElement> body = new ArrayList<>();
		for (MethodModel method : model.methods()) {
			if (method.methodName().equalsString("<clinit>")) method.code().ifPresent(code -> code.forEach(body::add));
		}
		if (body.isEmpty()) return bytes;
		removeInstanceCreation(body, self);

		return classFile.transformClass(model, new java.lang.classfile.ClassTransform() {
			@Override
			public void accept(ClassBuilder builder, ClassElement element) {
				if (element instanceof FieldModel field && field.flags().has(AccessFlag.STATIC)
					&& field.flags().has(AccessFlag.FINAL) && !field.fieldName().equalsString("INSTANCE")) {
					builder.withField(field.fieldName().stringValue(), field.fieldTypeSymbol(),
						field.flags().flagsMask() & ~ClassFile.ACC_FINAL);
				} else {
					builder.with(element);
				}
			}

			@Override
			public void atEnd(ClassBuilder builder) {
				builder.withMethodBody(REINITIALIZE, MethodTypeDesc.of(ConstantDescs.CD_void),
					ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC | ClassFile.ACC_SYNTHETIC,
					code -> body.forEach(element -> {
						if (element instanceof Instruction instruction) code.with(instruction);
					}));
			}
		});
	}

	/** Leaves the object itself alone: only its fields are assigned again. */
	private static void removeInstanceCreation(List<CodeElement> body, String self) {
		int start = -1;
		for (int i = 0; i < body.size(); i++) {
			CodeElement element = body.get(i);
			if (element instanceof NewObjectInstruction created && created.className().asInternalName().equals(self)) {
				start = i;
			} else if (start >= 0 && element instanceof FieldInstruction field && field.name().equalsString("INSTANCE")) {
				body.subList(start, i + 1).clear();
				return;
			}
		}
	}
}
