package dev.pandasystems.pandalib.hotreload.agent;

import java.io.IOException;
import java.lang.instrument.ClassDefinition;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps what the project's classes looked like when they were loaded, and redefines them when their files change. */
final class Reloader implements ClassFileTransformer {
	/**
	 * What one batch of changed files led to.
	 *
	 * @param files         the changed class files looked at
	 * @param prepareNanos  reading and comparing them
	 * @param redefineNanos the {@code redefineClasses} call
	 * @param reinitNanos   assigning Compose's lambdas again
	 * @param details       one line for each file, only filled with verbose timings
	 */
	record Outcome(List<String> reloaded, List<String> restartReasons, int files, long prepareNanos, long redefineNanos,
		long reinitNanos, List<String> details) {
		/** Nothing was redefined and there is nothing to tell. */
		boolean isEmpty() {
			return reloaded.isEmpty() && restartReasons.isEmpty();
		}
	}

	private final Instrumentation instrumentation;
	private final List<Path> roots;
	private final boolean mixinHotSwap;
	private final boolean verbose;
	/** Bytes as first loaded: restart-only differences are judged against what the running game started from. */
	private final Map<String, byte[]> original = new ConcurrentHashMap<>();
	/** Bytes as the game has them now: a file with the same ones is skipped, however new its timestamp. */
	private final Map<String, byte[]> current = new ConcurrentHashMap<>();
	/** Bytes already found impossible to apply, so that rewriting the same file does not report them again. */
	private final Map<String, byte[]> rejected = new ConcurrentHashMap<>();
	private final Set<String> mixins = ConcurrentHashMap.newKeySet();

	Reloader(Instrumentation instrumentation, List<Path> roots, boolean mixinHotSwap, boolean verbose) {
		this.instrumentation = instrumentation;
		this.roots = roots;
		this.mixinHotSwap = mixinHotSwap;
		this.verbose = verbose;
	}

	/** Mixin classes are read but never loaded, so they are remembered up front. */
	void rememberMixins(Collection<Path> classFiles, Map<Path, Path> rootOf) {
		for (Path file : classFiles) {
			try {
				byte[] bytes = Files.readAllBytes(file);
				if (ClassChanges.isMixin(bytes)) {
					String name = internalName(rootOf.get(file), file);
					mixins.add(name);
					original.put(name, bytes);
					current.put(name, bytes);
				}
			} catch (IOException | IllegalArgumentException e) {
				HotReloadAgent.log("could not read " + file + ": " + e);
			}
		}
	}

	@Override
	public byte[] transform(ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] bytes) {
		if (loader == null || name == null) return null;
		try {
			Path file = find(name);
			if (file == null) return null; // not the project's: neither remembered nor touched
			if (redefined == null && !original.containsKey(name)) {
				byte[] onDisk = Files.readAllBytes(file);
				original.put(name, onDisk);
				current.put(name, onDisk);
			}
			return ClassChanges.isComposableSingletons(name) ? ComposableSingletons.instrument(bytes) : null;
		} catch (Throwable t) {
			// A throwing transformer is silently ignored by the JVM.
			HotReloadAgent.log("could not prepare " + name + ": " + t);
			return null;
		}
	}

	private Path find(String internalName) {
		for (Path root : roots) {
			Path file = root.resolve(internalName + ".class");
			if (Files.isRegularFile(file)) return file;
		}
		return null;
	}

	static String internalName(Path root, Path file) {
		String relative = root.relativize(file).toString().replace('\\', '/');
		return relative.substring(0, relative.length() - ".class".length());
	}

	Outcome reload(Map<Path, Path> changed) {
		long start = System.nanoTime();
		Map<String, List<Class<?>>> loaded = new HashMap<>();
		for (Class<?> type : instrumentation.getAllLoadedClasses()) {
			if (type.getClassLoader() != null && !type.isArray() && !type.isHidden()) {
				loaded.computeIfAbsent(type.getName().replace('.', '/'), k -> new ArrayList<>()).add(type);
			}
		}

		Set<String> reasons = new LinkedHashSet<>();
		List<ClassDefinition> definitions = new ArrayList<>();
		Map<String, byte[]> applying = new HashMap<>();
		List<String> details = new ArrayList<>();

		changed.forEach((file, root) -> {
			String name = internalName(root, file);
			long began = System.nanoTime();
			String result = prepare(file, name, loaded.getOrDefault(name, List.of()), definitions, applying, reasons);
			if (verbose) details.add(name.replace('/', '.') + ": " + result + " (" + millis(System.nanoTime() - began) + ")");
		});

		long prepared = System.nanoTime();
		List<Class<?>> redefined = redefine(definitions, applying, reasons);
		long applied = System.nanoTime();
		for (Class<?> type : redefined) {
			String name = type.getName().replace('.', '/');
			current.put(name, applying.get(name));
			rejected.remove(name);
			if (!ClassChanges.isComposableSingletons(name)) continue;
			long began = System.nanoTime();
			reinitialize(type, reasons);
			if (verbose) details.add(type.getName() + ": lambdas assigned (" + millis(System.nanoTime() - began) + ")");
		}
		long done = System.nanoTime();

		return new Outcome(redefined.stream().map(Class::getName).distinct().sorted().toList(), List.copyOf(reasons),
			changed.size(), prepared - start, applied - prepared, done - applied, details);
	}

	private static String millis(long nanos) {
		return String.format(Locale.ROOT, "%.1f ms", nanos / 1_000_000.0);
	}

	/** Decides what to do with one changed file, adding to the batch if it has to be redefined. Returns what it did. */
	private String prepare(Path file, String name, List<Class<?>> types, List<ClassDefinition> definitions,
		Map<String, byte[]> applying, Set<String> reasons) {
		String shortName = name.substring(name.lastIndexOf('/') + 1);
		try {
			byte[] bytes = Files.readAllBytes(file);
			if (Arrays.equals(bytes, current.get(name))) {
				rejected.remove(name);
				return "identical, skipped";
			}
			if (Arrays.equals(bytes, rejected.get(name))) return "unchanged since it was reported, skipped";
			byte[] first = original.get(name);

			if (mixins.contains(name) || ClassChanges.isMixin(bytes)) {
				String reason = null;
				if (first == null) {
					reason = "new Mixin " + shortName;
				} else if (ClassChanges.mixinTargetsChanged(first, bytes)) {
					reason = "Mixin targets or injection points of " + shortName + " changed";
				} else if (!mixinHotSwap) {
					if (Arrays.equals(first, bytes)) return "as loaded, skipped";
					reason = "Mixin " + shortName + " changed (Mixin hotswap is off)";
				}
				if (reason != null) {
					reasons.add(reason);
					rejected.put(name, bytes);
					return "needs a restart";
				}
			} else if (first != null && !types.isEmpty()) {
				ClassChanges.Result result = ClassChanges.compare(first, bytes);
				reasons.addAll(result.reasons());
				if (result.hierarchyChanged()) {
					rejected.put(name, bytes);
					return "needs a restart";
				}
			}

			// A class that is not loaded yet needs nothing: it is read from disk when first used.
			if (types.isEmpty()) return "not loaded";
			for (Class<?> type : types) definitions.add(new ClassDefinition(type, bytes));
			applying.put(name, bytes);
			return "redefine, " + bytes.length + " bytes";
		} catch (Throwable t) {
			reasons.add(shortName + " could not be read: " + t.getMessage());
			return "could not be read";
		}
	}

	private List<Class<?>> redefine(List<ClassDefinition> definitions, Map<String, byte[]> applying, Set<String> reasons) {
		if (definitions.isEmpty()) return List.of();
		try {
			instrumentation.redefineClasses(definitions.toArray(ClassDefinition[]::new));
			return definitions.stream().<Class<?>>map(ClassDefinition::getDefinitionClass).toList();
		} catch (Throwable batchFailure) {
			// One class the JVM refuses fails the whole batch, so apply what can be applied.
			List<Class<?>> applied = new ArrayList<>();
			for (ClassDefinition definition : definitions) {
				try {
					instrumentation.redefineClasses(definition);
					applied.add(definition.getDefinitionClass());
				} catch (Throwable t) {
					String name = definition.getDefinitionClass().getName().replace('.', '/');
					rejected.put(name, applying.get(name));
					reasons.add(definition.getDefinitionClass().getSimpleName() + " cannot be redefined: " + t.getClass().getSimpleName()
						+ (t.getMessage() == null ? "" : " (" + t.getMessage() + ")"));
				}
			}
			return applied;
		}
	}

	private void reinitialize(Class<?> type, Set<String> reasons) {
		try {
			Module module = type.getModule();
			if (module.isNamed()) {
				instrumentation.redefineModule(module, Set.of(), Map.of(),
					Map.of(type.getPackageName(), Set.of(Reloader.class.getModule())), Set.of(), Map.of());
			}
			Method method = type.getDeclaredMethod(ComposableSingletons.REINITIALIZE);
			method.setAccessible(true);
			method.invoke(null);
		} catch (NoSuchMethodException ignored) {
			// No lambdas to assign.
		} catch (Throwable t) {
			reasons.add("lambdas of " + type.getSimpleName() + " could not be set up: " + t);
		}
	}
}
