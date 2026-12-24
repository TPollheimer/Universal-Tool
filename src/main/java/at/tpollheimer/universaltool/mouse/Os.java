package at.tpollheimer.universaltool.mouse;

import java.util.Locale;

/** The system the game runs on. The screen marks the ones nobody has tried with a real mouse yet. */
public enum Os {
	LINUX("Linux", true), WINDOWS("Windows", false), MAC("macOS", false), OTHER("this system", false);

	public final String label;
	/** Whether the mouse settings were tried on it with a real mouse. */
	public final boolean tested;

	private static volatile Os current = of(System.getProperty("os.name", ""));

	Os(String label, boolean tested) {
		this.label = label;
		this.tested = tested;
	}

	public static Os current() {
		return current;
	}

	/** For the in-game test: what the screen looks like on another system (null: back to the real one). */
	public static void useForTest(Os os) {
		current = os == null ? of(System.getProperty("os.name", "")) : os;
	}

	static Os of(String name) {
		String n = name.toLowerCase(Locale.ROOT);
		if (n.contains("linux")) return LINUX;
		if (n.startsWith("windows")) return WINDOWS;
		if (n.startsWith("mac")) return MAC;
		return OTHER;
	}
}
