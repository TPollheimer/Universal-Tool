package at.tpollheimer.universaltool.mouse;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Listing and opening devices on Linux, Windows and macOS. CI runs this on all three. */
class HidSystemTest {
	// A plain 3-button mouse, and a keyboard (HID specification, appendix E)
	private static final byte[] MOUSE = HexFormat.of().parseHex("05010902a1010901a1000509190129031500250195037501810295017505810305010930093115812"
			+ "57f750895028106c0c0");
	private static final byte[] KEYBOARD = HexFormat.of().parseHex("05010906a101050719e029e71500250175019508810295017508810195057501050819012905910295017503910195067508150025650507190029658100c0");

	/** The real calls into the system: proves every function is found and takes these arguments. */
	@Test
	void theSystemsOwnCallsWork() throws Throwable {
		HidSystem system = HidSystem.current();
		assertNotNull(system);
		List<HidSystem.Raw> all = system.list();
		System.out.println(Os.current().label + ": " + all.size() + " HID interfaces");
		for (HidSystem.Raw r : all) System.out.println("  " + r);
		String gone = switch (Os.current()) {
			case WINDOWS -> "\\\\?\\hid#vid_1e7d&pid_2e2c&mi_00#nothing#{4d1e55b2-f16f-11cf-88cb-001111000030}";
			case MAC -> "IOKit:1";
			default -> "/dev/hidraw-nothing";
		};
		assertEquals(MouseProblem.Kind.NOT_FOUND, assertThrows(MouseProblem.class, () -> system.open(gone)).kind);
		if (Os.current() == Os.WINDOWS) assertEquals("4d1e55b2-f16f-11cf", WindowsHid.hidGuid());
	}

	@Test
	void systems() {
		assertEquals(Os.LINUX, Os.of("Linux"));
		assertEquals(Os.WINDOWS, Os.of("Windows 11"));
		assertEquals(Os.MAC, Os.of("Mac OS X"));
		assertEquals(Os.OTHER, Os.of("FreeBSD"));
		assertTrue(Os.LINUX.tested);
		assertFalse(Os.WINDOWS.tested);
		assertFalse(Os.MAC.tested);
	}

	@Test
	void miceAreRecognised() {
		assertTrue(MouseFinder.isMouse(MOUSE));
		assertFalse(MouseFinder.isMouse(KEYBOARD));
		assertFalse(MouseFinder.isMouse(new byte[0]));
		assertFalse(MouseFinder.isMouse(HexFormat.of().parseHex("06"))); // cut off
	}

	@Test
	void linuxDevices() {
		String usb = "HID_ID=0003:0000046D:0000C08B\nHID_NAME=Logitech G502 HERO Gaming Mouse\nHID_PHYS=usb-0000:00:14.0-2/input0\n";
		HidSystem.Raw r = LinuxHid.raw("/dev/hidraw0", usb, MOUSE);
		assertEquals(0x046D, r.vendor());
		assertEquals(0xC08B, r.product());
		assertEquals(0, r.number());
		assertTrue(r.mouse());
		assertNotNull(LinuxHid.raw("/dev/hidraw0", usb.replace("0003:", "0005:"), MOUSE)); // Bluetooth
		assertNull(LinuxHid.raw("/dev/hidraw0", usb.replace("0003:", "0018:"), MOUSE)); // a laptop's touchpad
	}

	@Test
	void windowsPaths() {
		assertTrue(WindowsHid.external("\\\\?\\HID#VID_1E7D&PID_2E2C&MI_00&Col02#8&1#{x}"));
		assertTrue(WindowsHid.external("\\\\?\\hid#{00001812-0000}_dev_vid&02046d_pid&b025&col01#1#{x}"));
		assertFalse(WindowsHid.external("\\\\?\\hid#elan1200&col01#5&1#{x}"));
		assertEquals(0, WindowsHid.interfaceNumber("\\\\?\\HID#VID_1E7D&PID_2E2C&MI_00&Col02#8&1#{x}"));
		assertEquals(1, WindowsHid.interfaceNumber("\\\\?\\hid#vid_1e7d&pid_2e2c&mi_01#8&1#{x}"));
		assertEquals(0, WindowsHid.interfaceNumber("\\\\?\\hid#vid_046d&pid_c077#8&1#{x}"));
	}

	/** Only the part that takes the 126-byte settings report may be opened. */
	@Test
	void theKoneAimosControlInterface() {
		var mousePart = raw("a", 0x1E7D, 0x2E2C, 0, true, 0);
		var other = raw("b", 0x1E7D, 0x2E2C, 1, false, 126);
		var control = raw("c", 0x1E7D, 0x2E2C, 0, false, 126);
		assertEquals("c", KoneAimo.findNode(List.of(mousePart, other, control)));
		assertNull(KoneAimo.findNode(List.of(mousePart, other)));
		assertNull(KoneAimo.findNode(List.of(raw("d", 0x1E7D, 0x2C00, 0, true, 126)))); // another model
		assertEquals("e", KoneAimo.findNode(List.of(raw("e", 0x1E7D, 0x2E2C, 0, true, -1)))); // macOS: not split, length unknown
	}

	@Test
	void devicesAreGroupedAndRealMiceComeFirst() {
		var found = MouseFinder.group(List.of(raw("k0", 1, 1, 0, false, 0), raw("k1", 1, 1, 1, true, 0), // a keyboard with a mouse interface
				raw("p0", 2, 2, 0, false, 0), // a plain keyboard
				raw("m0", 3, 3, 0, true, 0), raw("m1", 3, 3, 1, false, 0)));
		assertEquals(List.of("0003:0003", "0001:0001"), found.stream().map(MouseFinder.Found::usbId).toList());
		assertEquals(2, found.getFirst().interfaces().size());
	}

	private static String decode(String url) {
		String query = URI.create(url).getRawQuery();
		assertEquals(2, query.split("&").length); // nothing in the name breaks out of its parameter
		return URLDecoder.decode(query, StandardCharsets.UTF_8);
	}

	/** A dongle with four interfaces, about as much as a real gaming mouse has: everything is in the link. */
	@Test
	void reportsHaveTheDetailsInThem() {
		var parts = new java.util.ArrayList<MouseFinder.Interface>();
		for (int i = 0; i < 4; i++) parts.add(new MouseFinder.Interface("/dev/hidraw" + i, i, "usage pages: 0x0001, 0xff02\nfeature 0x06: 63 bytes\n", "0601ff0901a1".repeat(35)));
		var f = new MouseFinder.Found("Turtle Beach Kone II Air Dongle", 0x10F5, 0x5007, parts);
		for (Os os : new Os[] {Os.LINUX, Os.MAC}) {
			MouseReport.Link link = MouseReport.support(f, "Universal Tool 1.2.0", MouseReport.maxLength(os));
			assertTrue(link.complete());
			assertTrue(link.url().length() <= 7500);
			assertTrue(decode(link.url()).contains(f.details().strip()));
		}
		// Windows: links are shorter, so the raw descriptors are left out and pasted
		MouseReport.Link windows = MouseReport.support(f, "Universal Tool 1.2.0", MouseReport.maxLength(Os.WINDOWS));
		assertFalse(windows.complete());
		assertTrue(windows.url().length() <= 2000);
		String text = decode(windows.url());
		assertTrue(text.contains("feature 0x06: 63 bytes"), text);
		assertFalse(text.contains("descriptor: "), text);
		assertTrue(text.contains("please paste"), text);
	}

	@Test
	void reportLinks() {
		var f = new MouseFinder.Found("Räzer & Co #1 + \"x\" ```", 0x1532, 0x0099, List.of(new MouseFinder.Interface("/dev/hidraw3", 0, "summary\n".repeat(2000), "aa".repeat(9000))));
		MouseReport.Link link = MouseReport.support(f, "Universal Tool 1.0.0");
		assertFalse(link.complete()); // far too much: only the paste line
		assertTrue(link.url().startsWith("https://github.com/TPollheimer/Universal-Tool/issues/new?title="), link.url());
		assertTrue(link.url().length() < 2000, "too long for Windows: " + link.url().length());
		String text = decode(link.url());
		assertTrue(text.contains("Mouse support: Räzer & Co #1 + \"x\" ``` (1532:0099)"), text);
		assertTrue(text.contains("Universal Tool 1.0.0"), text);
		assertTrue(text.contains("please paste"), text);
		String problem = MouseReport.problem(null, "x".repeat(5000), "v");
		assertTrue(problem.length() < 2000);
		assertNotNull(URI.create(problem));
	}

	private static HidSystem.Raw raw(String node, int vendor, int product, int number, boolean mouse, int feature) {
		return new HidSystem.Raw(node, vendor, product, "Test", number, vendor + ":" + product, mouse, feature, "", "");
	}
}
