package dev.pandasystems.pandalib.hotreload.agent;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ComposableSingletonsTest {
	@TempDir
	Path directory;

	@Test
	void reinitializeAssignsTheFieldsAgainAndKeepsTheInstance() throws Exception {
		byte[] bytes = Compiler.compile(directory, "ComposableSingletons$A", """
			public class ComposableSingletons$A {
				public static final ComposableSingletons$A INSTANCE = new ComposableSingletons$A();
				public static final Object lambda = new Object();
			}
			""");
		byte[] instrumented = ComposableSingletons.instrument(bytes);
		Class<?> type = new ClassLoader(null) {
			Class<?> define() {
				return defineClass("ComposableSingletons$A", instrumented, 0, instrumented.length);
			}
		}.define();

		Object instance = type.getField("INSTANCE").get(null);
		var lambda = type.getField("lambda");
		Object first = lambda.get(null);
		type.getMethod(ComposableSingletons.REINITIALIZE).invoke(null);

		assertSame(instance, type.getField("INSTANCE").get(null));
		assertNotNull(lambda.get(null));
		assertNotSame(first, lambda.get(null));
	}
}
