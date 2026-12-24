package at.tpollheimer.universaltool.mouse;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.lang.foreign.ValueLayout.JAVA_SHORT;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout.PathElement;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.VarHandle;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Windows: hid.dll, cfgmgr32.dll and kernel32.dll, which are part of Windows. <b>Not tried with a real mouse yet.</b>
 * <p>
 * Windows keeps mice to itself, so they can only be opened without read or write access; feature reports work like that
 * too. How the calls fit together was read in libusb/hidapi (GPL-3.0 / BSD).
 */
final class WindowsHid implements HidSystem {
	private static final Linker LINKER = Linker.nativeLinker();
	private static final StructLayout CAPTURE = Linker.Option.captureStateLayout();
	private static final int SHARE_READ_WRITE = 3, OPEN_EXISTING = 3, CR_SUCCESS = 0, CR_BUFFER_SMALL = 26, HIDP_STATUS_SUCCESS = 0x00110000;
	private static final int ERROR_FILE_NOT_FOUND = 2, ERROR_PATH_NOT_FOUND = 3, ERROR_ACCESS_DENIED = 5, ERROR_INVALID_NAME = 123;
	private static final long INVALID_HANDLE = -1;
	private static final Pattern INTERFACE = Pattern.compile("[&_]mi_([0-9a-f]{2})");

	/** Loaded on first use, so other systems never look for these libraries. */
	private static final class Lib {
		static final VarHandle LAST_ERROR = CAPTURE.varHandle(PathElement.groupElement("GetLastError"));
		static final SymbolLookup HID = SymbolLookup.libraryLookup("hid.dll", Arena.global()), CFG = SymbolLookup.libraryLookup("cfgmgr32.dll", Arena.global()),
				KERNEL = SymbolLookup.libraryLookup("kernel32.dll", Arena.global());
		static final Linker.Option ERR = Linker.Option.captureCallState("GetLastError");
		static final MethodHandle CREATE_FILE = f(KERNEL, "CreateFileW",
				FunctionDescriptor.of(JAVA_LONG, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS), ERR);
		static final MethodHandle CLOSE = f(KERNEL, "CloseHandle", FunctionDescriptor.of(JAVA_INT, JAVA_LONG));
		static final MethodHandle GUID = f(HID, "HidD_GetHidGuid", FunctionDescriptor.ofVoid(ADDRESS));
		static final MethodHandle ATTRIBUTES = f(HID, "HidD_GetAttributes", FunctionDescriptor.of(JAVA_BYTE, JAVA_LONG, ADDRESS));
		static final MethodHandle PRODUCT = f(HID, "HidD_GetProductString", FunctionDescriptor.of(JAVA_BYTE, JAVA_LONG, ADDRESS, JAVA_INT));
		static final MethodHandle MANUFACTURER = f(HID, "HidD_GetManufacturerString", FunctionDescriptor.of(JAVA_BYTE, JAVA_LONG, ADDRESS, JAVA_INT));
		static final MethodHandle PREPARSED = f(HID, "HidD_GetPreparsedData", FunctionDescriptor.of(JAVA_BYTE, JAVA_LONG, ADDRESS));
		static final MethodHandle FREE_PREPARSED = f(HID, "HidD_FreePreparsedData", FunctionDescriptor.of(JAVA_BYTE, ADDRESS));
		static final MethodHandle CAPS = f(HID, "HidP_GetCaps", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS));
		static final MethodHandle GET_FEATURE = f(HID, "HidD_GetFeature", FunctionDescriptor.of(JAVA_BYTE, JAVA_LONG, ADDRESS, JAVA_INT), ERR);
		static final MethodHandle SET_FEATURE = f(HID, "HidD_SetFeature", FunctionDescriptor.of(JAVA_BYTE, JAVA_LONG, ADDRESS, JAVA_INT), ERR);
		static final MethodHandle LIST_SIZE = f(CFG, "CM_Get_Device_Interface_List_SizeW", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS, JAVA_INT));
		static final MethodHandle LIST = f(CFG, "CM_Get_Device_Interface_ListW", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS, JAVA_INT, JAVA_INT));

		private static MethodHandle f(SymbolLookup lib, String name, FunctionDescriptor d, Linker.Option... options) {
			return LINKER.downcallHandle(lib.find(name).orElseThrow(), d, options);
		}
	}

	/** What HidP_GetCaps says about one part of a device (report lengths in bytes, id included). */
	private record Caps(int usage, int page, int input, int output, int feature) {
	}

	@Override
	public List<Raw> list() {
		List<Raw> out = new ArrayList<>();
		try (Arena arena = Arena.ofConfined()) {
			for (String path : paths(arena)) {
				if (!external(path)) continue;
				long h = create(arena, path, arena.allocate(CAPTURE));
				if (h == INVALID_HANDLE) continue;
				try {
					MemorySegment attr = arena.allocate(12, 4); // HIDD_ATTRIBUTES: size, vendor, product, version
					attr.set(JAVA_INT, 0, 12);
					if ((byte) Lib.ATTRIBUTES.invokeExact(h, attr) == 0) continue;
					int vendor = attr.get(JAVA_SHORT, 4) & 0xFFFF, product = attr.get(JAVA_SHORT, 6) & 0xFFFF;
					Caps c = caps(arena, h);
					if (c == null) continue;
					String name = (string(arena, Lib.MANUFACTURER, h) + " " + string(arena, Lib.PRODUCT, h)).trim();
					out.add(new Raw(path, vendor, product, name.isEmpty() ? "Unknown" : name, interfaceNumber(path), vendor + ":" + product, c.page == 1 && c.usage == 2, c.feature,
							String.format("usage page 0x%04x, usage 0x%04x%nlongest reports: input %d, output %d, feature %d bytes%n", c.page, c.usage, c.input, c.output, c.feature)
									.replace("\r\n", "\n"), ""));
				} finally {
					int ignored = (int) Lib.CLOSE.invokeExact(h);
				}
			}
			return out;
		} catch (Throwable t) {
			throw new IllegalStateException("Couldn't list the mice: " + t, t);
		}
	}

	/** On USB or Bluetooth: built-in devices have no vendor id in their path. */
	static boolean external(String path) {
		String p = path.toLowerCase(Locale.ROOT);
		return p.contains("vid_") || p.contains("vid&");
	}

	/** "\\?\hid#vid_1e7d&pid_2e2c&mi_00#…" -> 0. A device with only one interface doesn't name it: 0 too. */
	static int interfaceNumber(String path) {
		Matcher m = INTERFACE.matcher(path.toLowerCase(Locale.ROOT));
		return m.find() ? Integer.parseInt(m.group(1), 16) : 0;
	}

	/** The id Windows files HID devices under, as text (for the tests). */
	static String hidGuid() throws Throwable {
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment g = arena.allocate(16, 4);
			Lib.GUID.invokeExact(g);
			return String.format("%08x-%04x-%04x", g.get(JAVA_INT, 0), g.get(JAVA_SHORT, 4), g.get(JAVA_SHORT, 6));
		}
	}

	private static List<String> paths(Arena arena) throws Throwable {
		MemorySegment guid = arena.allocate(16, 4), len = arena.allocate(JAVA_INT);
		Lib.GUID.invokeExact(guid);
		for (int tries = 0; tries < 5; tries++) { // the list may grow in between
			int r = (int) Lib.LIST_SIZE.invokeExact(len, guid, MemorySegment.NULL, 0);
			if (r != CR_SUCCESS) throw new IOException("CM_Get_Device_Interface_List_Size: " + r);
			int chars = Math.max(1, len.get(JAVA_INT, 0));
			MemorySegment buf = arena.allocate(2L * chars, 2);
			r = (int) Lib.LIST.invokeExact(guid, MemorySegment.NULL, buf, chars, 0);
			if (r == CR_BUFFER_SMALL) continue;
			if (r != CR_SUCCESS) throw new IOException("CM_Get_Device_Interface_List: " + r);
			List<String> out = new ArrayList<>();
			for (String s : new String(buf.toArray(JAVA_BYTE), StandardCharsets.UTF_16LE).split("\0")) if (!s.isEmpty()) out.add(s);
			return out;
		}
		throw new IOException("the device list keeps changing");
	}

	private static long create(Arena arena, String path, MemorySegment err) throws Throwable {
		return (long) Lib.CREATE_FILE.invokeExact(err, arena.allocateFrom(path, StandardCharsets.UTF_16LE), 0, SHARE_READ_WRITE, MemorySegment.NULL, OPEN_EXISTING, 0,
				MemorySegment.NULL);
	}

	private static Caps caps(Arena arena, long h) throws Throwable {
		MemorySegment p = arena.allocate(ADDRESS);
		if ((byte) Lib.PREPARSED.invokeExact(h, p) == 0) return null;
		MemorySegment data = p.get(ADDRESS, 0);
		try {
			MemorySegment c = arena.allocate(64, 4); // HIDP_CAPS: 32 USHORTs
			if ((int) Lib.CAPS.invokeExact(data, c) != HIDP_STATUS_SUCCESS) return null;
			int[] v = new int[5];
			for (int i = 0; i < 5; i++) v[i] = c.get(JAVA_SHORT, 2L * i) & 0xFFFF;
			return new Caps(v[0], v[1], v[2], v[3], v[4]);
		} finally {
			byte ignored = (byte) Lib.FREE_PREPARSED.invokeExact(data);
		}
	}

	private static String string(Arena arena, MethodHandle which, long h) throws Throwable {
		MemorySegment buf = arena.allocate(2 * 127, 2); // USB strings have at most 126 characters
		if ((byte) which.invokeExact(h, buf, 2 * 126) == 0) return "";
		return buf.getString(0, StandardCharsets.UTF_16LE).trim();
	}

	@Override
	public HidDevice open(String node) throws MouseProblem {
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment err = arena.allocate(CAPTURE);
			long h = create(arena, node, err);
			if (h == INVALID_HANDLE) {
				int e = (int) Lib.LAST_ERROR.get(err, 0L);
				if (e == ERROR_ACCESS_DENIED) throw new MouseProblem(MouseProblem.Kind.NO_PERMISSION, "Windows didn't let the game open the mouse");
				if (e == ERROR_FILE_NOT_FOUND || e == ERROR_PATH_NOT_FOUND || e == ERROR_INVALID_NAME) throw new MouseProblem(MouseProblem.Kind.NOT_FOUND, "The mouse is gone");
				throw new MouseProblem(MouseProblem.Kind.FAILED, "Couldn't open the mouse (Windows error " + e + ")");
			}
			Caps c = caps(arena, h);
			return new Device(h, c == null ? 0 : c.feature);
		} catch (MouseProblem p) {
			throw p;
		} catch (Throwable t) {
			throw new MouseProblem(MouseProblem.Kind.FAILED, "Couldn't open the mouse: " + t);
		}
	}

	/** Windows wants every buffer as long as the device's longest feature report, even for a shorter one. */
	private record Device(long handle, int longest) implements HidDevice {
		@Override
		public byte[] getFeature(int report, int length) throws IOException {
			byte[] request = new byte[Math.max(length, longest)];
			request[0] = (byte) report;
			return java.util.Arrays.copyOf(call(Lib.GET_FEATURE, request, "Reading"), length);
		}

		@Override
		public void setFeature(byte[] data) throws IOException {
			call(Lib.SET_FEATURE, java.util.Arrays.copyOf(data, Math.max(data.length, longest)), "Writing");
		}

		private byte[] call(MethodHandle f, byte[] data, String what) throws IOException {
			try (Arena arena = Arena.ofConfined()) {
				MemorySegment buf = arena.allocateFrom(JAVA_BYTE, data), err = arena.allocate(CAPTURE);
				if ((byte) f.invokeExact(err, handle, buf, data.length) == 0) {
					throw new IOException(what + " report 0x" + Integer.toHexString(data[0] & 0xFF) + " failed (Windows error " + (int) Lib.LAST_ERROR.get(err, 0L) + ")");
				}
				return buf.toArray(JAVA_BYTE);
			} catch (IOException e) {
				throw e;
			} catch (Throwable t) {
				throw new IOException(t);
			}
		}

		@Override
		public void close() {
			try {
				int ignored = (int) Lib.CLOSE.invokeExact(handle);
			} catch (Throwable ignored) {
			}
		}
	}
}
