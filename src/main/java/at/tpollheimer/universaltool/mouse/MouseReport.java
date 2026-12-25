package at.tpollheimer.universaltool.mouse;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * The link to a new GitHub issue about a mouse, already filled in. The mod never sends anything itself: the player sees
 * the issue in the browser and submits it there. Links can only be so long, so if a mouse has too many details, the
 * rest goes through the clipboard.
 */
public final class MouseReport {
	static final String NEW_ISSUE = "https://github.com/TPollheimer/Universal-Tool/issues/new";

	private MouseReport() {
	}

	/** Windows hands links on with at most about 2000 characters, GitHub takes about 8000. */
	static int maxLength(Os os) {
		return os == Os.LINUX || os == Os.MAC ? 7500 : 2000;
	}

	/** @param complete all details are in it; if not, the player has to paste {@link MouseFinder.Found#details()} */
	public record Link(String url, boolean complete) {
	}

	/** A mouse the mod can't change yet. */
	public static Link support(MouseFinder.Found mouse, String versions) {
		return support(mouse, versions, maxLength(Os.current()));
	}

	static Link support(MouseFinder.Found mouse, String versions, int max) {
		String name = shorten(mouse.name()), title = "Mouse support: " + name + " (" + mouse.usbId() + ")";
		String body = "Please add support for this mouse.\n\n**Mouse:** " + name + " (USB " + mouse.usbId() + ")\n**System:** " + Os.current().label + ", " + versions + "\n\n";
		String full = link(title, body + "**Details:**\n" + block(mouse.details(true)));
		if (full.length() <= max) return new Link(full, true);
		String paste = "**All details** (the mod copied them, please paste them here with Ctrl+V or Cmd+V):\n\n";
		String some = link(title, body + "**Details:**\n" + block(mouse.details(false)) + "\n" + paste);
		return new Link(some.length() <= max ? some : link(title, body + paste), false);
	}

	/** As a code block, so GitHub shows it as it is. */
	private static String block(String text) {
		return "```\n" + text.replace('`', '\'').strip() + "\n```\n";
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
