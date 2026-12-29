// From One For All, https://github.com/OFASkyblock/one-for-all (559a939), Copyright (c) 2026 OFASkyblock, MIT license:
// see licenses/one-for-all-MIT.txt. Changed for Universal Tool.
package at.tpollheimer.universaltool.mods;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.screens.Screen;

/**
 * Butcher keeps its settings as public fields on one object (ButcherClient.config, saved to
 * config/butcher.json by its save()). There are no names or descriptions at runtime, only field
 * names, so this sorts the fields into groups by their prefix ("vanguardSpeed" is the Vanguard
 * cutscene's Speed) and names them from what's left. Number ranges are the ones Butcher's menu
 * allows, so a value set here is one Butcher's menu could have set too.
 */
final class ButcherAdapter implements Adapter {
	private static final String CLIENT = "com.butcher.ButcherClient";
	private static final String NOTE = "Butcher has no descriptions to read; /butcher explains each one.";

	/** Bookkeeping fields that aren't settings (first-run flags, migration markers). */
	private static final Set<String> INTERNAL = Set.of("welcomed", "skipHints", "lastStyle", "dianaSizeRaised", "hidesInPercent");

	/** Field prefix, the group's title, where it belongs (for sorting into topics) and its main switch. */
	private record Group(String prefix, String title, List<String> category, String master) {}

	private static final List<Group> GROUPS = List.of(
			new Group("vanguard", "Vanguard Corpse Cutscene", List.of("Mining", "Glacite Mineshafts"), "vanguardAnimation"),
			new Group("nucleus", "Crystal Nucleus Cutscene", List.of("Mining", "Crystal Hollows"), "nucleusAnimation"),
			new Group("automaton", "Automaton Parts Pop-up", List.of("Mining", "Crystal Hollows"), "automatonPopup"),
			new Group("ghost", "Ghost Drop Pop-up", List.of("Mining", "Dwarven Mines"), "ghostAnnounce"),
			new Group("diana", "Diana Cutscene", List.of("Diana"), "dianaAnimation"),
			new Group("blaze", "Inferno Demonlord Cutscene", List.of("Slayers", "Blaze"), "blazeAnimation"),
			new Group("seraph", "Voidgloom Seraph Cutscene", List.of("Slayers", "Enderman"), "seraphAnimation"),
			new Group("rev", "Revenant Horror Cutscene", List.of("Slayers", "Zombie"), "revAnimation"),
			new Group("tara", "Tarantula Broodfather Cutscene", List.of("Slayers", "Spider"), "taraAnimation"),
			new Group("sven", "Sven Packmaster Cutscene", List.of("Slayers", "Wolf"), "svenAnimation"),
			new Group("lava", "Lava Sea Creature Cutscene", List.of("Fishing", "Lava"), "lavaAnimation"),
			new Group("fishing", "Fishing Drop Pop-up", List.of("Fishing"), "fishingAnnounce"),
			new Group("clover", "Lucky Clover Core Pop-up", List.of("Fishing"), "cloverPopup"),
			new Group("dragon", "Ender Dragon Cutscene", List.of("Combat", "Dragons"), "dragonAnimation"),
			new Group("eye", "Summoning Eye Pop-up", List.of("Combat", "Zealots"), "eyePopup"),
			new Group("dungeon", "Necron's Chest Cutscene", List.of("Dungeons", "Floor 7"), "dungeonAnimation"),
			new Group("garden", "Garden Pop-ups", List.of("Garden"), null),
			new Group("ledger", "Ledger Stamps", List.of("Cutscenes"), "ledgerPopups"),
			new Group("gameplay", "Gameplay Window", List.of("Cutscenes"), null));

	/** Scatha's fields have no prefix; its switch is the cutscene style (none, guillotine, cleaver). */
	private static final Group SCATHA = new Group("", "Scatha Cutscene", List.of("Mining", "Crystal Hollows"), null);
	private static final Set<String> SCATHA_FIELDS = Set.of("animationMode", "animationDurationMs", "scopeDurationMs",
			"hideBelowHp", "escapeChance", "petDropFirework", "petHeadPopup", "petFanfare", "petFanfareVolume");

	@Override
	public String name() {
		return "Butcher config";
	}

	@Override
	public boolean supports(ModContainer mod) {
		return "butcher".equals(mod.getMetadata().getId()) && Reflect.findClass(CLIENT) != null;
	}

	@Override
	public void load(ModContainer mod, ModEntry entry, Screen host) {
		Object config = Reflect.getStatic(Reflect.requireClass(CLIENT), "config");
		if (config == null) throw new Reflect.Missing("Butcher's config isn't loaded yet");

		Map<Group, List<Setting>> grouped = new LinkedHashMap<>();
		List<Setting> loose = new ArrayList<>();
		Setting scathaSwitch = scathaSwitch(entry, config);
		if (scathaSwitch != null) grouped.computeIfAbsent(SCATHA, g -> new ArrayList<>()).add(scathaSwitch);

		for (Field field : config.getClass().getFields()) {
			int modifiers = field.getModifiers();
			if (Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers) || Modifier.isFinal(modifiers)) continue;
			if (INTERNAL.contains(field.getName())) continue;
			Group group = groupOf(field.getName());
			// The main switch is called "Enabled" and goes first, so the search sees one feature with options
			boolean master = group != null && field.getName().equals(group.master);
			Setting setting = read(entry, config, field, master ? "Enabled" : label(field.getName(), group));
			if (setting == null) continue;
			if (group == null) {
				loose.add(setting.place(List.of("Cutscenes"), List.of()));
				continue;
			}
			List<Setting> list = grouped.computeIfAbsent(group, g -> new ArrayList<>());
			setting.primary = master;
			if (master) list.add(0, setting);
			else list.add(setting);
		}
		for (Map.Entry<Group, List<Setting>> each : grouped.entrySet()) {
			Group group = each.getKey();
			for (Setting setting : each.getValue()) entry.settings.add(setting.place(group.category, List.of(group.title)));
		}
		entry.settings.addAll(loose);

		for (Setting s : entry.settings) s.placeholder = NOTE.equals(s.description);
		entry.setSaver(() -> Reflect.call(config, "save"));
		entry.setOpener(ModMenuBridge.plainOpener(entry.id));
	}

	private static Group groupOf(String field) {
		if (SCATHA_FIELDS.contains(field)) return SCATHA;
		for (Group group : GROUPS) {
			if (field.startsWith(group.prefix) && field.length() > group.prefix.length()
					&& Character.isUpperCase(field.charAt(group.prefix.length()))) return group;
		}
		return null;
	}

	/** "vanguardHideChat" in the Vanguard group is "Hide chat"; loose fields keep their whole name. */
	private static String label(String field, Group group) {
		String rest = group == null || group.prefix.isEmpty() ? field : field.substring(group.prefix.length());
		String name = switch (rest) {
			case "HidePct" -> "Hide HUD below (% HP)";
			case "HideBelowM" -> "Hide HUD below (million HP)";
			case "animationDurationMs" -> "Guillotine length (ms)";
			case "scopeDurationMs" -> "Cleaver run length (ms)";
			case "animationMode" -> "Cutscene style";
			case "hideBelowHp" -> "Hide HUD below (hearts)";
			case "escapeChance" -> "Miss chance (%)";
			default -> Texts.pretty(Character.toLowerCase(rest.charAt(0)) + rest.substring(1));
		};
		return name.endsWith(" ms") ? name.substring(0, name.length() - 3) + " (ms)" : name;
	}

	/** Picking a style turns Scatha's cutscene on; off parks the style so on brings it back, as /butcher does. */
	private static Setting scathaSwitch(ModEntry entry, Object config) {
		Field mode = field(config, "animationMode");
		if (mode == null || !mode.getType().isEnum()) return null;
		Field last = field(config, "lastStyle");
		Object none = null;
		Object fallback = null;
		for (Object style : mode.getType().getEnumConstants()) {
			String n = ((Enum<?>) style).name();
			if (n.equals("NONE")) none = style;
			else if (fallback == null || n.equals("SCOPE")) fallback = style;
		}
		if (none == null || fallback == null) return null;
		Object off = none;
		Object defaultStyle = fallback;
		Setting master = Setting.toggle(entry, "Enabled", NOTE, "",
				() -> get(config, mode) != off,
				on -> {
					Object current = get(config, mode);
					if (on && current == off) {
						Object parked = last == null ? null : get(config, last);
						set(config, mode, parked != null && parked != off ? parked : defaultStyle);
					} else if (!on && current != off) {
						if (last != null) set(config, last, current);
						set(config, mode, off);
					}
				});
		master.primary = true;
		return master;
	}

	private static Field field(Object config, String name) {
		try {
			return config.getClass().getField(name);
		} catch (NoSuchFieldException e) {
			return null;
		}
	}

	private static Setting read(ModEntry entry, Object config, Field field, String name) {
		Class<?> type = field.getType();
		if (type == boolean.class || type == Boolean.class) {
			return Setting.toggle(entry, name, NOTE, "", () -> Boolean.TRUE.equals(get(config, field)), on -> set(config, field, on));
		}
		if (type.isEnum()) {
			Object[] constants = type.getEnumConstants();
			return Setting.cycle(entry, name, NOTE, "",
					() -> Texts.enumLabel(get(config, field)),
					direction -> {
						Object current = get(config, field);
						int index = current instanceof Enum<?> e ? e.ordinal() : 0;
						set(config, field, constants[Math.floorMod(index + direction, constants.length)]);
					});
		}
		if (type == int.class) {
			List<String> choices = choices(field.getName());
			if (choices != null) {
				return Setting.cycle(entry, name, NOTE, "",
						() -> {
							int index = (Integer) get(config, field);
							return index >= 0 && index < choices.size() ? choices.get(index) : Integer.toString(index);
						},
						direction -> set(config, field, Math.floorMod((Integer) get(config, field) + direction, choices.size())));
			}
			int[] range = range(field.getName());
			if (range != null) {
				return Setting.slider(entry, name, NOTE, "", range[0], range[1], range[2], true,
						() -> ((Integer) get(config, field)).doubleValue(),
						number -> set(config, field, (int) Math.max(range[0], Math.min(range[1], Math.round(number)))));
			}
		}
		if (Numbers.isNumber(type)) {
			return Setting.text(entry, name, NOTE, "",
					() -> String.valueOf(get(config, field)),
					text -> {
						Object parsed = Numbers.parse(text, type);
						if (parsed == null) return false;
						set(config, field, parsed);
						return true;
					});
		}
		if (type == String.class) {
			return Setting.text(entry, name, NOTE, "", () -> String.valueOf(get(config, field)), text -> {
				set(config, field, text);
				return true;
			});
		}
		return null; // arrays, maps and nested objects stay in Butcher's own menu
	}

	/** Int fields that are really a pick from a list. */
	private static List<String> choices(String field) {
		if (field.endsWith("Busts") || field.equals("nucleusPlain")) return List.of("Whole cutscene", "Short", "None");
		return switch (field) {
			case "gameplayCorner" -> List.of("Off", "Top right", "Top left", "Bottom right", "Bottom left");
			case "chatStyle" -> List.of("[Butcher] text", "Badge");
			case "nucleusStyle" -> List.of("The Vault", "The Gauntlet");
			case "minWorth" -> List.of("Any", "500k", "1M", "2M", "5M", "10M", "25M", "50M", "100M");
			default -> null;
		};
	}

	/** {min, max, step} as Butcher's own menu has them, or null to edit the number as text. */
	private static int[] range(String field) {
		switch (field) {
			case "scopeDurationMs": return new int[] {3000, 16000, 100};
			case "animationDurationMs": return new int[] {800, 5000, 50};
			case "hideBelowHp": return new int[] {1, 10, 1};
			case "escapeChance": return new int[] {0, 100, 5};
			case "backgroundDim": case "vignetteStrength": return new int[] {0, 100, 5};
			case "dianaSize": return new int[] {60, 140, 10};
			case "vanguardNameSize": return new int[] {60, 160, 10};
			case "gameplaySize": return new int[] {50, 200, 10};
			default: break;
		}
		String f = field.toLowerCase(Locale.ROOT);
		if (f.endsWith("volume")) return new int[] {0, 150, 5};
		if (f.endsWith("speed")) return new int[] {50, 200, 10};
		if (f.endsWith("shake") || f.equals("zoomstrength") || f.equals("shakestrength")) return new int[] {0, 200, 10};
		if (f.endsWith("hidepct")) return new int[] {0, f.startsWith("blaze") || f.startsWith("seraph") ? 30 : 20, 1};
		return null;
	}

	private static Object get(Object config, Field field) {
		try {
			return field.get(config);
		} catch (IllegalAccessException e) {
			throw new Reflect.Missing("can't read " + field.getName(), e);
		}
	}

	private static void set(Object config, Field field, Object value) {
		try {
			field.set(config, value);
		} catch (IllegalAccessException e) {
			throw new Reflect.Missing("can't write " + field.getName(), e);
		}
	}
}
