package dev.pandasystems.pandalib.ui.inspector.swing

import org.lwjgl.glfw.GLFW
import org.lwjgl.glfw.GLFWNativeWin32
import org.lwjgl.system.MemoryStack
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandle

/** What the window needs to know of the game's, in GLFW's coordinates. */
data class GameWindowState(
	/** The visible frame, with its title bar. Meaningless on Wayland. */
	val frame: Rect,
	val minimized: Boolean,
	val focused: Boolean,
	val exclusiveFullscreen: Boolean,
	/** Windows can neither tell nor set their position. */
	val wayland: Boolean,
	val monitors: List<Rect>
)

/** Reads the game window from GLFW, which must happen on the main thread. */
object GameWindow {
	private val windows = System.getProperty("os.name", "").startsWith("Windows")

	/** `DwmGetWindowAttribute`, or null where it is not to be had. */
	private val frameBounds: MethodHandle? by lazy {
		if (!windows) return@lazy null
		runCatching {
			val library = SymbolLookup.libraryLookup("dwmapi", Arena.global())
			Linker.nativeLinker().downcallHandle(
				library.find("DwmGetWindowAttribute").orElseThrow(),
				FunctionDescriptor.of(
					ValueLayout.JAVA_INT,
					ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT
				)
			)
		}.getOrNull()
	}

	fun read(handle: Long): GameWindowState {
		val wayland = GLFW.glfwGetPlatform() == GLFW.GLFW_PLATFORM_WAYLAND
		return GameWindowState(
			// Asking for the position on Wayland only raises a GLFW error
			frame = if (wayland) Rect(0, 0, 0, 0) else visibleFrame(handle),
			minimized = GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE,
			focused = GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE,
			exclusiveFullscreen = GLFW.glfwGetWindowMonitor(handle) != 0L,
			wayland = wayland,
			monitors = monitors(wayland)
		)
	}

	private fun monitors(wayland: Boolean): List<Rect> {
		val monitors = GLFW.glfwGetMonitors() ?: return emptyList()
		return MemoryStack.stackPush().use { stack ->
			val x = stack.mallocInt(1)
			val y = stack.mallocInt(1)
			(0 until monitors.limit()).mapNotNull { index ->
				val monitor = monitors.get(index)
				val mode = GLFW.glfwGetVideoMode(monitor) ?: return@mapNotNull null
				if (wayland) return@mapNotNull Rect(0, 0, mode.width(), mode.height())
				GLFW.glfwGetMonitorPos(monitor, x, y)
				Rect(x.get(0), y.get(0), mode.width(), mode.height())
			}
		}
	}

	private fun visibleFrame(handle: Long): Rect {
		if (GLFW.glfwGetWindowMonitor(handle) == 0L) dwmFrame(handle)?.let { return it }
		return MemoryStack.stackPush().use { stack ->
			val a = stack.mallocInt(1)
			val b = stack.mallocInt(1)
			val c = stack.mallocInt(1)
			val d = stack.mallocInt(1)
			GLFW.glfwGetWindowPos(handle, a, b)
			val x = a.get(0)
			val y = b.get(0)
			GLFW.glfwGetWindowSize(handle, a, b)
			val width = a.get(0)
			val height = b.get(0)
			GLFW.glfwGetWindowFrameSize(handle, a, b, c, d)
			Rect(x - a.get(0), y - b.get(0), width + a.get(0) + c.get(0), height + b.get(0) + d.get(0))
		}
	}

	/**
	 * The frame as drawn. Windows 10 and later give windows invisible borders to resize by, which GLFW's frame size
	 * includes and which would leave a gap.
	 */
	private fun dwmFrame(handle: Long): Rect? {
		val function = frameBounds ?: return null
		return runCatching {
			val window = MemorySegment.ofAddress(GLFWNativeWin32.glfwGetWin32Window(handle))
			Arena.ofConfined().use { arena ->
				val rect = arena.allocate(16L, 4L)
				// 9 is DWMWA_EXTENDED_FRAME_BOUNDS
				val result = function.invoke(window, 9, rect, 16) as Int
				if (result != 0) return@use null
				val (left, top, right, bottom) = (0..3).map { rect.getAtIndex(ValueLayout.JAVA_INT, it.toLong()) }
				Rect(left, top, right - left, bottom - top).takeIf { it.width > 0 && it.height > 0 }
			}
		}.getOrNull()
	}

	/** Exclusive fullscreen windows minimize when they lose focus, which using the inspector's window would cause. */
	fun setAutoIconify(handle: Long, on: Boolean) {
		GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_AUTO_ICONIFY, if (on) GLFW.GLFW_TRUE else GLFW.GLFW_FALSE)
	}
}
