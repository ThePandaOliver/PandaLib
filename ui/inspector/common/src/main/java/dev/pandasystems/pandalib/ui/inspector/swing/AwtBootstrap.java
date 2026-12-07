package dev.pandasystems.pandalib.ui.inspector.swing;

import java.awt.GraphicsEnvironment;
import java.util.Locale;

/**
 * Minecraft's {@code Main} sets {@code java.awt.headless=true}, which would rule out the inspector's window. AWT reads
 * that property once and keeps the answer, so asking it before {@code Main} runs settles the matter.
 */
public final class AwtBootstrap {
	private AwtBootstrap() {
	}

	/** Whether AWT must not be used at all: its main thread requirement clashes with GLFW's. */
	public static boolean isMac() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("mac");
	}

	public static void beforeMain() {
		try {
			// Also with view=ingame, since the view can be switched while running
			if (isMac()) return;
			// Nothing has set it yet unless it came from the command line, which is then respected
			if ("true".equals(System.getProperty("java.awt.headless"))) return;
			System.setProperty("java.awt.headless", "false");
			GraphicsEnvironment.isHeadless();
		} catch (Throwable t) {
			// The inspector notices later that there is no AWT, and says so
			System.err.println("[PandaLib inspector] Could not prepare AWT: " + t);
		}
	}
}
