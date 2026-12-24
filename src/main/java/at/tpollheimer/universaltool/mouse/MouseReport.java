package at.tpollheimer.universaltool.mouse;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * The link to a new GitHub issue about a mouse. The mod never sends anything itself: the player sees the issue in the
 * browser and sends it there. The long details go through the clipboard, since links that long don't open everywhere.
 */
public final class MouseReport {
	static final String NEW_ISSUE = "https://github.com/TPollheimer/Universal-Tool/issues/new";

	private MouseReport() {
	}

	/** A mouse the mod can't change yet. */
	public static String support(MouseFinder.Found mouse, String versions) {
		String name = shorten(mouse.name());
		return link("Mouse support: " + name + " (" + mouse.usbId() + ")", "Please add support for this mouse.\n\n**Mouse:** " + name + " (USB " + mouse.usbId() + ")\n**System:** "
				+ Os.current().label + ", " + versions + "\n\n**Details** (the mod copied them, paste them here with Ctrl+V or Cmd+V):\n\n");
	}

	/** Something doesn't work. {@code mouse} and {@code message} may be null. */
	public static String problem(String mouse, String message, String versions) {
		return link("Mouse settings: problem on " + Os.current().label, "**What happened:**\n\n\n**Mouse:** " + (mouse == null ? "(which one do you have?)" : shorten(mouse)) + "\n**System:** "
				+ Os.current().label + ", " + versions + (message == null || message.isBlank() ? "" : "\n**The mod says:** " + shorten(message)) + "\n");
	}

	private static String link(String title, String body) {
		return NEW_ISSUE + "?title=" + encode(title) + "&body=" + encode(body);
	}

	private static String shorten(String s) {
		return s.length() <= 120 ? s : s.substring(0, 120) + "…";
	}

	private static String encode(String s) {
		return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
	}
}
