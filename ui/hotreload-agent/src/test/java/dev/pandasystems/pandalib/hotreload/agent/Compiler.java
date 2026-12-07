package dev.pandasystems.pandalib.hotreload.agent;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Compiles one source file, plus a stand-in for Mixin's annotations. */
final class Compiler {
	private static final String MIXIN = """
		package org.spongepowered.asm.mixin;
		public @interface Mixin { Class<?>[] value(); }
		""";
	private static final String INJECT = """
		package org.spongepowered.asm.mixin;
		public @interface Inject { String method(); }
		""";

	private Compiler() {
	}

	static byte[] compile(Path directory, String className, String source) {
		try {
			Path work = Files.createDirectories(directory.resolve(UUID.randomUUID().toString()));
			Path mixin = work.resolve("src/org/spongepowered/asm/mixin");
			Files.createDirectories(mixin);
			List<String> arguments = new ArrayList<>(List.of("-d", work.resolve("out").toString()));
			arguments.add(Files.writeString(mixin.resolve("Mixin.java"), MIXIN).toString());
			arguments.add(Files.writeString(mixin.resolve("Inject.java"), INJECT).toString());
			arguments.add(Files.writeString(work.resolve("src/" + className + ".java"), source).toString());
			JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
			if (compiler.run(null, null, null, arguments.toArray(String[]::new)) != 0) {
				throw new IllegalStateException("Compilation of " + className + " failed");
			}
			return Files.readAllBytes(work.resolve("out/" + className + ".class"));
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}
}
