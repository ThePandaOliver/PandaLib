package dev.pandasystems.pandalib.hotreload.agent;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ClassChangesTest {
	@TempDir
	Path directory;

	private byte[] compile(String name, String source) {
		return Compiler.compile(directory, name, source);
	}

	private ClassChanges.Result compare(String name, String before, String after) {
		return ClassChanges.compare(compile(name, before), compile(name, after));
	}

	@Test
	void bodyChangesNeedNoRestart() {
		var result = compare("A",
			"class A { static final Object X = new Object(); int f() { return 1; } }",
			"class A {\n\n\n static final Object X = new Object();\n int f() { return 2; }\n int g() { return 3; } }");
		assertEquals(List.of(), result.reasons());
		assertFalse(result.hierarchyChanged());
	}

	@Test
	void changedStaticInitializerNeedsRestart() {
		var result = compare("A",
			"class A { static int x = Integer.parseInt(\"1\"); }",
			"class A { static int x = Integer.parseInt(\"2\"); }");
		assertEquals(List.of("static initializer of A changed"), result.reasons());
	}

	@Test
	void addedAndRemovedStaticInitializersNeedRestart() {
		String without = "class A { }";
		String with = "class A { static Object x = new Object(); }";
		assertTrue(compare("A", without, with).needsRestart());
		assertTrue(compare("A", with, without).needsRestart());
	}

	@Test
	void changedEnumConstantsNeedRestart() {
		var added = compare("E", "enum E { A }", "enum E { A, B }");
		assertEquals(List.of("enum constants of E changed"), added.reasons());
		assertTrue(compare("E", "enum E { A, B }", "enum E { A }").needsRestart());
	}

	@Test
	void changedHierarchyNeedsRestart() {
		var superclass = compare("A", "class A { }", "class A extends Thread { }");
		assertTrue(superclass.hierarchyChanged());
		assertEquals(List.of("class hierarchy of A changed"), superclass.reasons());
		assertTrue(compare("A", "class A { }", "class A implements Runnable { public void run() {} }").hierarchyChanged());
	}

	@Test
	void composeSingletonInitializersAreNotReported() {
		var result = compare("ComposableSingletons$A",
			"class ComposableSingletons$A { static Object a = \"a\"; }",
			"class ComposableSingletons$A { static Object a = \"a\"; static Object b = \"b\"; }");
		assertEquals(List.of(), result.reasons());
	}

	@Test
	void mixinsAreRecognisedAndTheirTargetsCompared() {
		String template = """
			import org.spongepowered.asm.mixin.*;
			@Mixin(%s.class)
			class M { @Inject(method = "%s") void inject() { System.out.println(%d); } }
			""";
		byte[] original = compile("M", template.formatted("String", "length", 1));
		assertTrue(ClassChanges.isMixin(original));
		assertFalse(ClassChanges.isMixin(compile("A", "class A { }")));
		assertFalse(ClassChanges.mixinTargetsChanged(original, compile("M", template.formatted("String", "length", 2))));
		assertTrue(ClassChanges.mixinTargetsChanged(original, compile("M", template.formatted("Integer", "length", 1))));
		assertTrue(ClassChanges.mixinTargetsChanged(original, compile("M", template.formatted("String", "isEmpty", 1))));
	}
}
