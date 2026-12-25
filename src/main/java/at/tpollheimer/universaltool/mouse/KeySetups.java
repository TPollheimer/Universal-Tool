package at.tpollheimer.universaltool.mouse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import at.tpollheimer.universaltool.util.SafeFiles;

/**
 * Your own named setups for mouse buttons: one key, with Ctrl / Shift / Alt if you like ("Pets" = Ctrl + P). The mouse
 * itself only stores the key; the names live in key-setups.json. One key press each, never a sequence.
 */
public final class KeySetups {
	public static final int MAX_NAME = 24;

	public record Setup(String name, int modifiers, int usage) {
		public String keys() {
			return HidKeys.label(modifiers, usage);
		}
	}

	private final Path file;
	private final List<Setup> list = new ArrayList<>();

	/** Reads the file if there is one. Entries that don't make sense are left out. */
	public KeySetups(Path file) {
		this.file = file;
		if (!Files.exists(file)) return;
		try {
			for (JsonElement e : JsonParser.parseString(Files.readString(file)).getAsJsonArray()) {
				JsonObject o = e.getAsJsonObject();
				put(new Setup(o.get("name").getAsString(), o.get("modifiers").getAsInt(), o.get("key").getAsInt()));
			}
		} catch (IOException | RuntimeException e) {
			// Damaged: keep what was read. The file is only replaced when a setup is saved
		}
	}

	public List<Setup> all() {
		return List.copyOf(list);
	}

	/** Adds a setup, or replaces the one with the same name. An empty name becomes the keys themselves. */
	public Setup save(String name, int modifiers, int usage) throws IOException {
		Setup s = put(new Setup(name, modifiers, usage));
		if (s == null) throw new IOException("the mouse can't send that key");
		write();
		return s;
	}

	public void remove(Setup s) throws IOException {
		if (list.remove(s)) write();
	}

	/** The name you gave this key combination, or null. */
	public String nameOf(int modifiers, int usage) {
		for (Setup s : list) if (s.modifiers == modifiers && s.usage == usage) return s.name;
		return null;
	}

	private Setup put(Setup s) {
		if (s.usage < 4 || s.usage > 255 || s.modifiers < 0 || s.modifiers > 255) return null;
		String name = s.name.strip();
		if (name.length() > MAX_NAME) name = name.substring(0, MAX_NAME).strip();
		Setup clean = new Setup(name.isEmpty() ? s.keys() : name, s.modifiers, s.usage);
		for (int i = 0; i < list.size(); i++) {
			if (list.get(i).name.equalsIgnoreCase(clean.name)) {
				list.set(i, clean);
				return clean;
			}
		}
		list.add(clean);
		return clean;
	}

	private void write() throws IOException {
		JsonArray a = new JsonArray();
		for (Setup s : list) {
			JsonObject o = new JsonObject();
			o.addProperty("name", s.name);
			o.addProperty("modifiers", s.modifiers);
			o.addProperty("key", s.usage);
			a.add(o);
		}
		Files.createDirectories(file.getParent());
		SafeFiles.write(file, new GsonBuilder().setPrettyPrinting().create().toJson(a));
	}
}
