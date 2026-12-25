package at.tpollheimer.universaltool.mouse;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Finds every USB and Bluetooth mouse, supported or not, and only reads what the system says about it (name, USB ids,
 * the reports it declares). Nothing is written to a mouse. For one the mod can't change yet, {@link Found#details()}
 * is what it takes to look into supporting it.
 */
public final class MouseFinder {
	/** One HID interface of a found device. */
	public record Interface(String node, int number, String descriptorSummary, String descriptorHex) {
	}

	/** One device (all its interfaces). */
	public record Found(String name, int vendor, int product, List<Interface> interfaces) {
		public String usbId() {
			return String.format("%04x:%04x", vendor, product);
		}

		public boolean supported() {
			return MouseDrivers.supports(vendor, product);
		}

		/** Everything for a support request, as plain text. */
		public String details() {
			return details(true);
		}

		/** Without the raw descriptors it's much shorter. */
		String details(boolean descriptors) {
			StringBuilder b = new StringBuilder();
			b.append(name).append(" (USB ").append(usbId()).append(")\n");
			for (Interface i : interfaces) {
				b.append("interface ").append(i.number()).append(" ").append(i.node()).append(":\n");
				b.append(i.descriptorSummary().indent(2));
				if (descriptors && !i.descriptorHex().isEmpty()) b.append("  descriptor: ").append(i.descriptorHex()).append('\n');
			}
			return b.toString();
		}
	}

	private MouseFinder() {
	}

	/** Every mouse that's plugged in, the most likely ones first. */
	public static List<Found> find() {
		HidSystem system = HidSystem.current();
		return system == null ? List.of() : group(system.list());
	}

	/**
	 * Puts the interfaces of each device together and keeps the devices that have a mouse among them. Keyboards may
	 * have one too, but not as their first interface: those come last.
	 */
	static List<Found> group(List<HidSystem.Raw> all) {
		Map<String, Found> devices = new LinkedHashMap<>();
		Set<String> mice = new HashSet<>(), surely = new HashSet<>();
		for (HidSystem.Raw r : all) {
			devices.computeIfAbsent(r.group(), k -> new Found(cleanName(r.name()), r.vendor(), r.product(), new ArrayList<>())).interfaces()
					.add(new Interface(r.node(), r.number(), r.summary(), r.descriptorHex()));
			if (r.mouse()) mice.add(r.group());
			if (r.mouse() && r.number() <= 0) surely.add(r.group());
		}
		List<Found> out = new ArrayList<>();
		for (boolean first : new boolean[] {true, false}) {
			devices.forEach((k, f) -> {
				if (mice.contains(k) && surely.contains(k) == first) out.add(f);
			});
		}
		return out;
	}

	/** KEY=value lines. */
	static Map<String, String> uevent(String text) {
		Map<String, String> m = new LinkedHashMap<>();
		for (String line : text.split("\n")) {
			int eq = line.indexOf('=');
			if (eq > 0) m.put(line.substring(0, eq), line.substring(eq + 1).trim());
		}
		return m;
	}

	/** "0003:00001E7D:00002E2C" -> {vendor, product}, or null. */
	static int[] hidId(String s) {
		if (s == null) return null;
		String[] parts = s.split(":");
		if (parts.length != 3) return null;
		try {
			return new int[] {Integer.parseInt(parts[1], 16), Integer.parseInt(parts[2], 16)};
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** "usb-0000:00:14.0-2/input1" -> 1 (-1 if not given). */
	static int interfaceNumber(String phys) {
		int i = phys.lastIndexOf("/input");
		if (i < 0) return -1;
		try {
			return Integer.parseInt(phys.substring(i + 6));
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** "ROCCAT ROCCAT Kone Aimo 16K" -> "ROCCAT Kone Aimo 16K". */
	static String cleanName(String name) {
		String[] w = name.trim().split("\\s+");
		if (w.length >= 2 && w[0].equalsIgnoreCase(w[1])) return name.trim().substring(w[0].length()).trim();
		return name.trim();
	}

	/** Whether a report descriptor declares a mouse: an application collection with usage Generic Desktop / Mouse. */
	static boolean isMouse(byte[] d) {
		int page = 0, usage = -1;
		for (int i = 0; i < d.length;) {
			int prefix = d[i] & 0xFF;
			if (prefix == 0xFE) { // long item: skip
				i += 3 + (i + 1 < d.length ? d[i + 1] & 0xFF : 0);
				continue;
			}
			int size = new int[] {0, 1, 2, 4}[prefix & 0x03], value = 0;
			for (int k = 0; k < size && i + 1 + k < d.length; k++) value |= (d[i + 1 + k] & 0xFF) << (8 * k);
			int tag = prefix & 0xFC;
			if (tag == 0x04) page = value;
			else if (tag == 0x08) usage = size == 4 ? value : page << 16 | value;
			else if (tag == 0xA0) {
				if (value == 1 && usage == 0x00010002) return true;
				usage = -1;
			}
			i += 1 + size;
		}
		return false;
	}

	/**
	 * What a HID report descriptor declares, one line per report: its kind (input / output / feature), id and size in
	 * bytes, plus the usage pages (0xFF00 and up are vendor channels, where settings usually travel).
	 */
	static String summarize(byte[] d) {
		Map<String, Integer> bits = new TreeMap<>();
		List<String> pages = new ArrayList<>();
		int reportSize = 0, reportCount = 0, reportId = 0, page = 0;
		ArrayList<int[]> stack = new ArrayList<>();
		for (int i = 0; i < d.length;) {
			int prefix = d[i] & 0xFF;
			if (prefix == 0xFE) { // long item: skip
				int len = i + 1 < d.length ? d[i + 1] & 0xFF : 0;
				i += 3 + len;
				continue;
			}
			int size = new int[] {0, 1, 2, 4}[prefix & 0x03];
			int value = 0;
			for (int k = 0; k < size && i + 1 + k < d.length; k++) value |= (d[i + 1 + k] & 0xFF) << (8 * k);
			int tag = prefix & 0xFC;
			switch (tag) {
				case 0x04 -> {
					page = value;
					String s = String.format("0x%04x", value);
					if (!pages.contains(s)) pages.add(s);
				}
				case 0x74 -> reportSize = value;
				case 0x94 -> reportCount = value;
				case 0x84 -> reportId = value;
				case 0xA4 -> stack.add(new int[] {reportSize, reportCount, reportId, page});
				case 0xB4 -> {
					if (!stack.isEmpty()) {
						int[] s = stack.removeLast();
						reportSize = s[0];
						reportCount = s[1];
						reportId = s[2];
						page = s[3];
					}
				}
				case 0x80, 0x90, 0xB0 -> {
					String kind = tag == 0x80 ? "input" : tag == 0x90 ? "output" : "feature";
					bits.merge(String.format("%s 0x%02x", kind, reportId), reportSize * reportCount, Integer::sum);
				}
				default -> {
				}
			}
			i += 1 + size;
		}
		StringBuilder b = new StringBuilder("usage pages: ").append(String.join(", ", pages)).append('\n');
		for (Map.Entry<String, Integer> e : bits.entrySet()) b.append(e.getKey()).append(": ").append((e.getValue() + 7) / 8).append(" bytes\n");
		return b.toString();
	}
}
