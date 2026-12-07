package dev.pandasystems.pandalib.hotreload.agent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.instrument.ClassDefinition;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ReloaderTest {
	@TempDir
	Path directory;

	private Path root;
	private Reloader reloader;
	private final List<Class<?>> loaded = new ArrayList<>();
	/** The class names of each call to redefineClasses. */
	private final List<List<String>> redefinitions = new ArrayList<>();
	private final Loader loader = new Loader();

	private static final class Loader extends ClassLoader {
		Class<?> define(String name, byte[] bytes) {
			return defineClass(name, bytes, 0, bytes.length);
		}
	}

	@BeforeEach
	void setUp() throws IOException {
		root = Files.createDirectories(directory.resolve("classes"));
		Instrumentation instrumentation = (Instrumentation) Proxy.newProxyInstance(
			getClass().getClassLoader(), new Class<?>[]{Instrumentation.class}, (proxy, method, arguments) -> {
				switch (method.getName()) {
					case "getAllLoadedClasses":
						return loaded.toArray(Class<?>[]::new);
					case "redefineClasses":
						List<String> names = new ArrayList<>();
						for (ClassDefinition definition : (ClassDefinition[]) arguments[0]) {
							names.add(definition.getDefinitionClass().getName());
						}
						redefinitions.add(names);
						return null;
					default:
						throw new UnsupportedOperationException(method.getName());
				}
			});
		reloader = new Reloader(instrumentation, List.of(root), false, true);
	}

	private byte[] version(String name, int value) {
		return Compiler.compile(directory, name, "public class " + name + " { public int value() { return " + value + "; } }");
	}

	/** Writes the class file and loads it the way the game would, with the agent watching. */
	private Path load(String name, byte[] bytes) throws IOException {
		Path file = write(name, bytes);
		reloader.transform(loader, name, null, null, bytes);
		loaded.add(loader.define(name, bytes));
		return file;
	}

	private Path write(String name, byte[] bytes) throws IOException {
		return Files.write(root.resolve(name + ".class"), bytes);
	}

	private Reloader.Outcome reload(Path... files) {
		Map<Path, Path> changed = new LinkedHashMap<>();
		for (Path file : files) changed.put(file, root);
		return reloader.reload(changed);
	}

	@Test
	void rewrittenFilesWithTheSameBytesAreSkipped() throws IOException {
		Path a = load("A", version("A", 1));
		Path b = load("B", version("B", 1));
		write("A", version("A", 1));

		Reloader.Outcome outcome = reload(a, b);

		assertTrue(outcome.isEmpty());
		assertEquals(2, outcome.files());
		assertEquals(List.of(), redefinitions);
	}

	@Test
	void oneRealChangeRedefinesExactlyThatClass() throws IOException {
		Path a = load("A", version("A", 1));
		Path b = load("B", version("B", 1));
		Path c = load("C", version("C", 1));
		write("B", version("B", 2));

		Reloader.Outcome outcome = reload(a, b, c);

		assertEquals(List.of("B"), outcome.reloaded());
		assertEquals(3, outcome.files());
		assertEquals(List.of(List.of("B")), redefinitions);
		assertTrue(outcome.details().stream().anyMatch(line -> line.startsWith("A: identical")));
	}

	@Test
	void whatWasLastRedefinedIsWhatLaterFilesAreComparedWith() throws IOException {
		Path a = load("A", version("A", 1));
		write("A", version("A", 2));
		assertEquals(List.of("A"), reload(a).reloaded());

		assertTrue(reload(a).isEmpty());

		write("A", version("A", 1));
		assertEquals(List.of("A"), reload(a).reloaded());
		assertEquals(2, redefinitions.size());
	}

	@Test
	void severalChangesAreOneCall() throws IOException {
		Path a = load("A", version("A", 1));
		Path b = load("B", version("B", 1));
		write("A", version("A", 2));
		write("B", version("B", 2));

		reload(a, b);

		assertEquals(List.of(List.of("A", "B")), redefinitions);
	}

	@Test
	void aChangeThatNeedsARestartIsReportedOnceUntilItChangesAgain() throws IOException {
		Path a = load("A", version("A", 1));
		byte[] changedHierarchy = Compiler.compile(directory, "A",
			"public class A implements Runnable { public void run() {} public int value() { return 1; } }");
		write("A", changedHierarchy);

		assertFalse(reload(a).restartReasons().isEmpty());
		assertTrue(reload(a).isEmpty(), "the same file again");

		write("A", version("A", 1));
		assertTrue(reload(a).isEmpty(), "back to what is loaded");
		write("A", changedHierarchy);
		assertFalse(reload(a).restartReasons().isEmpty());
		assertEquals(List.of(), redefinitions);
	}

	@Test
	void classesThatAreNotLoadedNeedNothing() throws IOException {
		Path a = write("A", version("A", 1));

		assertTrue(reload(a).isEmpty());
		assertEquals(List.of(), redefinitions);
	}

	@Test
	void theMessageCarriesTheCountsAndTimings() {
		Reloader.Outcome outcome = new Reloader.Outcome(List.of("a.B", "a.C"), List.of("two\nlines"), 41,
			1_000_000, 85_000_000, 2_000_000, List.of());

		assertEquals("classes\na.B a.C\ntimings 41 120 85 2\ntwo lines", HotReloadAgent.message(outcome, 120_400_000));
	}
}
