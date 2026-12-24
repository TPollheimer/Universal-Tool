package at.tpollheimer.universaltool.mouse;

import java.util.List;

/**
 * How one operating system lists and opens HID devices, through Java's foreign function API and libraries the system
 * already has, so the mod ships no native files.
 */
interface HidSystem {
	/**
	 * One HID interface, as the system describes it.
	 *
	 * @param number        USB interface, -1 if unknown
	 * @param group         the same for all interfaces of one device
	 * @param mouse         it moves the pointer
	 * @param featureLength longest feature report in bytes, id included, -1 if unknown
	 * @param descriptorHex the raw report descriptor, empty where the system doesn't give it out
	 */
	record Raw(String node, int vendor, int product, String name, int number, String group, boolean mouse, int featureLength, String summary,
			String descriptorHex) {
	}

	/** Every USB and Bluetooth HID interface. Writes nothing to any device. */
	List<Raw> list();

	HidDevice open(String node) throws MouseProblem;

	/** For the system the game runs on, or null if there's none. */
	static HidSystem current() {
		return switch (Os.current()) {
			case LINUX -> new LinuxHid();
			case WINDOWS -> new WindowsHid();
			case MAC -> new MacHid();
			case OTHER -> null;
		};
	}
}
