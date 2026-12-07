package dev.pandasystems.pandalib.hotreload.agent;

import java.io.File;
import java.lang.instrument.Instrumentation;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.regex.Pattern;

/**
 * Watches the class output directories of a development client and redefines changed classes.
 *
 * <p>The agent is on the system class loader and the library on the mod loader's, where a shared class would exist
 * twice. They talk through a queue of strings kept in {@link System#getProperties()}. Each message is lines: the first
 * is {@code classes} or {@code resources}. For classes the second line lists the redefined classes separated by spaces,
 * the third is {@code timings} with the number of class files looked at and the milliseconds spent detecting,
 * redefining and assigning lambdas, and every further line is a reason to restart.
 */
public final class HotReloadAgent {
	public static final String EVENTS = "pandalib.hotreload.events";
	private static final long QUIET_MILLIS = 100;

	private HotReloadAgent() {
	}

	static void log(String message) {
		System.out.println("[PandaLib hot reload] " + message);
	}

	public static void premain(String args, Instrumentation instrumentation) {
		List<Path> classRoots = paths("pandalib.hotreload.classes");
		List<Path> resourceRoots = paths("pandalib.hotreload.resources");
		if (classRoots.isEmpty() && resourceRoots.isEmpty()) {
			log("nothing to watch");
			return;
		}
		Queue<String> events = new ConcurrentLinkedQueue<>();
		System.getProperties().put(EVENTS, events);

		Reloader reloader = new Reloader(instrumentation, classRoots, Boolean.getBoolean("mixin.hotSwap"),
			Boolean.getBoolean("pandalib.hotreload.verboseTimings"));
		FileWatcher classes = new FileWatcher(classRoots, ".class");
		Map<Path, Path> existing = classes.initialFiles();
		reloader.rememberMixins(existing.keySet(), existing);
		instrumentation.addTransformer(reloader);

		FileWatcher resources = new FileWatcher(resourceRoots, "");
		Thread thread = new Thread(() -> watch(classes, resources, reloader, events), "PandaLib hot reload");
		thread.setDaemon(true);
		thread.start();
		log("watching " + classRoots.size() + " class and " + resourceRoots.size() + " resource directories");
	}

	/** See the class documentation. {@code detectNanos} is from the first changed file to the redefinition. */
	static String message(Reloader.Outcome outcome, long detectNanos) {
		List<String> lines = new ArrayList<>();
		lines.add("classes");
		lines.add(String.join(" ", outcome.reloaded()));
		lines.add("timings " + outcome.files() + " " + detectNanos / 1_000_000 + " "
			+ outcome.redefineNanos() / 1_000_000 + " " + outcome.reinitNanos() / 1_000_000);
		outcome.restartReasons().forEach(reason -> lines.add(reason.replace('\n', ' ')));
		return String.join("\n", lines);
	}

	private static List<Path> paths(String property) {
		return Arrays.stream(System.getProperty(property, "").split(Pattern.quote(File.pathSeparator)))
			.filter(s -> !s.isBlank())
			.map(s -> Path.of(s).toAbsolutePath().normalize())
			.toList();
	}

	private static void watch(FileWatcher classes, FileWatcher resources, Reloader reloader, Queue<String> events) {
		Map<Path, Path> changedClasses = new LinkedHashMap<>();
		boolean changedResources = false;
		long lastChange = 0;
		long firstChange = 0; // of the classes in the batch being collected
		while (true) {
			try {
				Thread.sleep(QUIET_MILLIS / 2);
				Map<Path, Path> newClasses = classes.poll();
				boolean newResources = !resources.poll().isEmpty();
				if (!newClasses.isEmpty() || newResources) {
					if (changedClasses.isEmpty() && !newClasses.isEmpty()) firstChange = System.nanoTime();
					changedClasses.putAll(newClasses);
					changedResources |= newResources;
					lastChange = System.nanoTime();
					continue;
				}
				// Wait for the build to settle, so one compile is one batch.
				if ((changedClasses.isEmpty() && !changedResources) || System.nanoTime() - lastChange < QUIET_MILLIS * 1_000_000) {
					continue;
				}
				if (!changedClasses.isEmpty()) {
					long applying = System.nanoTime();
					Reloader.Outcome outcome = reloader.reload(changedClasses);
					changedClasses = new LinkedHashMap<>();
					outcome.details().forEach(HotReloadAgent::log);
					if (outcome.isEmpty()) {
						// Nothing to apply, so the game is not told: no new compositions and no toast.
						log("no changes to apply (" + outcome.files() + " class files rewritten)");
					} else {
						events.add(message(outcome, applying - firstChange + outcome.prepareNanos()));
					}
				}
				if (changedResources) {
					changedResources = false;
					events.add("resources");
				}
			} catch (InterruptedException e) {
				return;
			} catch (Throwable t) {
				log("failed: " + t);
				t.printStackTrace();
				changedClasses = new LinkedHashMap<>();
				changedResources = false;
			}
		}
	}
}
