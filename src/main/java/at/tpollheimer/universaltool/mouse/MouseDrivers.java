package at.tpollheimer.universaltool.mouse;

import java.nio.file.Path;
import java.util.List;

/** Every mouse the mod can change. A new driver gets a line in {@link #ALL}. */
public final class MouseDrivers {
	private interface Opener {
		/** Finds and opens the mouse, or throws a {@link MouseProblem} (NOT_FOUND: try the next driver). */
		MouseDriver open(Path backups) throws MouseProblem;
	}

	private record Entry(int vendor, int product, Opener opener) {
	}

	private static final List<Entry> ALL = List.of(new Entry(KoneAimo.VID, KoneAimo.PID, backups -> new AimoDriver(KoneAimo.open(), backups)));

	private MouseDrivers() {
	}

	public static boolean supports(int vendor, int product) {
		return ALL.stream().anyMatch(e -> e.vendor == vendor && e.product == product);
	}

	/** Opens this model. */
	static MouseDriver open(Path backups, int vendor, int product) throws MouseProblem {
		for (Entry e : ALL) if (e.vendor == vendor && e.product == product) return e.opener.open(backups);
		throw new MouseProblem(MouseProblem.Kind.NOT_SUPPORTED, "not supported yet");
	}

	/** Opens the first supported mouse that's plugged in. */
	static MouseDriver open(Path backups) throws MouseProblem {
		MouseProblem notFound = null;
		for (Entry e : ALL) {
			try {
				return e.opener.open(backups);
			} catch (MouseProblem p) {
				if (p.kind != MouseProblem.Kind.NOT_FOUND) throw p;
				notFound = p;
			}
		}
		throw notFound;
	}
}
