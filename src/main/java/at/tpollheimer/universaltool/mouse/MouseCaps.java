package at.tpollheimer.universaltool.mouse;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a mouse can do. The screen draws only this: a part that is null (or an empty list) isn't shown.
 *
 * @param profiles  profiles stored on the mouse, at least 1
 * @param pollingHz the polling rates to choose from, empty if it can't be changed
 */
public record MouseCaps(int profiles, Dpi dpi, List<Integer> pollingHz, Lighting lighting, Buttons buttons) {
	/**
	 * @param step    how much − and + change
	 * @param presets values to pick with one click
	 * @param hasXy   the mouse has separate X and Y values (the screen says that they're set together)
	 */
	public record Dpi(int stages, int min, int max, int step, List<Integer> presets, boolean hasXy) {
		public Dpi {
			if (stages < 1 || min > max || step < 1) throw new IllegalArgumentException("Bad DPI range");
			presets = List.copyOf(presets);
		}
	}

	/**
	 * @param effects       effect code -> name, in menu order
	 * @param maxSpeed      speeds go from 1 to this, 0: no speed setting
	 * @param maxBrightness brightness goes from 0 to this, 0: no brightness setting
	 * @param zones         names of the parts with a colour of their own
	 */
	public record Lighting(Map<Integer, String> effects, int maxSpeed, int maxBrightness, List<String> zones) {
		public Lighting {
			effects = ordered(effects);
			zones = List.copyOf(zones);
		}
	}

	/**
	 * Slots 0 to names-1 are the normal layer. With a shift layer, the same buttons follow once more.
	 *
	 * @param shiftLayer    what the button that switches layers is called, null: no second layer
	 * @param actions       action code -> name, in menu order. Single actions only, never macros
	 * @param groups        the same actions in groups, for choosing one
	 * @param disabled      the action code that turns a button off, -1 if there's none
	 * @param shortcut      the action code for one keyboard key, -1 if there's none
	 * @param neverDisabled buttons that can't be turned off (the scroll wheel)
	 */
	public record Buttons(List<String> names, String shiftLayer, Map<Integer, String> actions, List<Group> groups, int disabled, int shortcut, Set<Integer> neverDisabled) {
		public Buttons {
			names = List.copyOf(names);
			actions = ordered(actions);
			groups = List.copyOf(groups);
			for (Group g : groups) for (int code : g.codes) if (!actions.containsKey(code)) throw new IllegalArgumentException("Unknown action " + code + " in " + g.name);
			neverDisabled = Set.copyOf(neverDisabled);
		}
	}

	/** Actions that belong together, with a few words on what they do. */
	public record Group(String name, String hint, List<Integer> codes) {
		public Group {
			codes = List.copyOf(codes);
		}
	}

	public MouseCaps {
		if (profiles < 1) throw new IllegalArgumentException("A mouse has at least 1 profile");
		pollingHz = List.copyOf(pollingHz);
	}

	/** "all 5 profiles", or "the mouse's settings" for a mouse without profiles. */
	public String everything() {
		return profiles == 1 ? "the mouse's settings" : "all " + profiles + " profiles";
	}

	private static Map<Integer, String> ordered(Map<Integer, String> m) {
		return Collections.unmodifiableMap(new LinkedHashMap<>(m));
	}
}
