package at.tpollheimer.universaltool.mouse;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * macOS: IOKit and CoreFoundation, which are part of macOS. <b>Not tried with a real mouse yet.</b> How the calls fit
 * together was read in libusb/hidapi (GPL-3.0 / BSD).
 */
final class MacHid implements HidSystem {
	private static final String NODE = "IOKit:";
	private static final int UTF8 = 0x08000100, SINT32 = 3, FEATURE = 2, SEARCH_PARENTS = 3;
	private static final int NOT_PERMITTED = 0xE00002E2, NOT_PRIVILEGED = 0xE00002C1, EXCLUSIVE = 0xE00002C5;

	/** Loaded on first use, so other systems never look for these libraries. */
	private static final class Lib {
		static final Linker LINKER = Linker.nativeLinker();
		static final SymbolLookup CF = framework("CoreFoundation"), IO = framework("IOKit");
		static final MethodHandle RELEASE = f(CF, "CFRelease", FunctionDescriptor.ofVoid(ADDRESS));
		static final MethodHandle TYPE = f(CF, "CFGetTypeID", FunctionDescriptor.of(JAVA_LONG, ADDRESS));
		static final MethodHandle STRING = f(CF, "CFStringCreateWithCString", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS, JAVA_INT));
		static final MethodHandle GET_STRING = f(CF, "CFStringGetCString", FunctionDescriptor.of(JAVA_BYTE, ADDRESS, ADDRESS, JAVA_LONG, JAVA_INT));
		static final MethodHandle GET_NUMBER = f(CF, "CFNumberGetValue", FunctionDescriptor.of(JAVA_BYTE, ADDRESS, JAVA_LONG, ADDRESS));
		static final MethodHandle DATA_LENGTH = f(CF, "CFDataGetLength", FunctionDescriptor.of(JAVA_LONG, ADDRESS));
		static final MethodHandle DATA_BYTES = f(CF, "CFDataGetBytePtr", FunctionDescriptor.of(ADDRESS, ADDRESS));
		static final MethodHandle SET_COUNT = f(CF, "CFSetGetCount", FunctionDescriptor.of(JAVA_LONG, ADDRESS));
		static final MethodHandle SET_VALUES = f(CF, "CFSetGetValues", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS));
		static final long STRING_TYPE = type("CFStringGetTypeID"), NUMBER_TYPE = type("CFNumberGetTypeID"), DATA_TYPE = type("CFDataGetTypeID");
		static final MethodHandle MANAGER = f(IO, "IOHIDManagerCreate", FunctionDescriptor.of(ADDRESS, ADDRESS, JAVA_INT));
		static final MethodHandle MATCHING = f(IO, "IOHIDManagerSetDeviceMatching", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS));
		static final MethodHandle DEVICES = f(IO, "IOHIDManagerCopyDevices", FunctionDescriptor.of(ADDRESS, ADDRESS));
		static final MethodHandle PROPERTY = f(IO, "IOHIDDeviceGetProperty", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS));
		static final MethodHandle SERVICE = f(IO, "IOHIDDeviceGetService", FunctionDescriptor.of(JAVA_INT, ADDRESS));
		static final MethodHandle ENTRY_ID = f(IO, "IORegistryEntryGetRegistryEntryID", FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS));
		static final MethodHandle SEARCH = f(IO, "IORegistryEntrySearchCFProperty", FunctionDescriptor.of(ADDRESS, JAVA_INT, ADDRESS, ADDRESS, ADDRESS, JAVA_INT));
		static final MethodHandle ID_MATCHING = f(IO, "IORegistryEntryIDMatching", FunctionDescriptor.of(ADDRESS, JAVA_LONG));
		static final MethodHandle FIND_SERVICE = f(IO, "IOServiceGetMatchingService", FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS));
		static final MethodHandle RELEASE_SERVICE = f(IO, "IOObjectRelease", FunctionDescriptor.of(JAVA_INT, JAVA_INT));
		static final MethodHandle CREATE = f(IO, "IOHIDDeviceCreate", FunctionDescriptor.of(ADDRESS, ADDRESS, JAVA_INT));
		static final MethodHandle OPEN = f(IO, "IOHIDDeviceOpen", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT));
		static final MethodHandle CLOSE = f(IO, "IOHIDDeviceClose", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT));
		static final MethodHandle GET_REPORT = f(IO, "IOHIDDeviceGetReport", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, JAVA_LONG, ADDRESS, ADDRESS));
		static final MethodHandle SET_REPORT = f(IO, "IOHIDDeviceSetReport", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, JAVA_LONG, ADDRESS, JAVA_LONG));

		private static SymbolLookup framework(String name) {
			return SymbolLookup.libraryLookup("/System/Library/Frameworks/" + name + ".framework/" + name, Arena.global());
		}

		private static MethodHandle f(SymbolLookup lib, String name, FunctionDescriptor d) {
			return LINKER.downcallHandle(lib.find(name).orElseThrow(), d);
		}

		private static long type(String name) {
			try {
				return (long) f(CF, name, FunctionDescriptor.of(JAVA_LONG)).invokeExact();
			} catch (Throwable t) {
				throw new IllegalStateException(t);
			}
		}
	}

	@Override
	public List<Raw> list() {
		List<Raw> out = new ArrayList<>();
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment manager = (MemorySegment) Lib.MANAGER.invokeExact(MemorySegment.NULL, 0);
			if (isNull(manager)) throw new IOException("no HID manager");
			try {
				Lib.MATCHING.invokeExact(manager, MemorySegment.NULL); // every device
				MemorySegment set = (MemorySegment) Lib.DEVICES.invokeExact(manager);
				if (isNull(set)) return out;
				try {
					int n = Math.toIntExact((long) Lib.SET_COUNT.invokeExact(set));
					MemorySegment all = arena.allocate(ADDRESS, Math.max(1, n));
					Lib.SET_VALUES.invokeExact(set, all);
					for (int i = 0; i < n; i++) {
						Raw r = raw(arena, all.getAtIndex(ADDRESS, i));
						if (r != null) out.add(r);
					}
				} finally {
					Lib.RELEASE.invokeExact(set);
				}
			} finally {
				Lib.RELEASE.invokeExact(manager);
			}
			return out;
		} catch (Throwable t) {
			throw new IllegalStateException("Couldn't list the mice: " + t, t);
		}
	}

	private static Raw raw(Arena arena, MemorySegment dev) throws Throwable {
		String transport = string(arena, property(arena, dev, "Transport"));
		if (!external(transport)) return null;
		int vendor = number(arena, property(arena, dev, "VendorID")), product = number(arena, property(arena, dev, "ProductID"));
		int service = (int) Lib.SERVICE.invokeExact(dev);
		MemorySegment id = arena.allocate(JAVA_LONG);
		if (vendor < 0 || product < 0 || service == 0 || (int) Lib.ENTRY_ID.invokeExact(service, id) != 0) return null;
		String name = (string(arena, property(arena, dev, "Manufacturer")) + " " + string(arena, property(arena, dev, "Product"))).trim();
		byte[] desc = data(property(arena, dev, "ReportDescriptor"));
		// LocationID is the USB port: the same for every interface of one device
		return new Raw(NODE + Long.toUnsignedString(id.get(JAVA_LONG, 0)), vendor, product, name.isEmpty() ? "Unknown" : name, interfaceNumber(arena, service),
				vendor + ":" + product + "@" + number(arena, property(arena, dev, "LocationID")), MouseFinder.isMouse(desc), -1, MouseFinder.summarize(desc),
				HexFormat.of().formatHex(desc));
	}

	/** Built-in trackpads and keyboards use other transports. */
	static boolean external(String transport) {
		return transport.equals("USB") || transport.startsWith("Bluetooth");
	}

	private static int interfaceNumber(Arena arena, int service) throws Throwable {
		MemorySegment plane = arena.allocate(128); // io_name_t
		plane.setString(0, "IOService");
		MemorySegment key = cfString(arena, "bInterfaceNumber");
		MemorySegment ref = MemorySegment.NULL;
		try {
			ref = (MemorySegment) Lib.SEARCH.invokeExact(service, plane, key, MemorySegment.NULL, SEARCH_PARENTS);
			return number(arena, ref);
		} finally {
			Lib.RELEASE.invokeExact(key);
			if (!isNull(ref)) Lib.RELEASE.invokeExact(ref);
		}
	}

	private static boolean isNull(MemorySegment s) {
		return s.address() == 0;
	}

	private static MemorySegment cfString(Arena arena, String s) throws Throwable {
		return (MemorySegment) Lib.STRING.invokeExact(MemorySegment.NULL, arena.allocateFrom(s), UTF8);
	}

	/** Belongs to the device: not to be released. */
	private static MemorySegment property(Arena arena, MemorySegment dev, String name) throws Throwable {
		MemorySegment key = cfString(arena, name);
		try {
			return (MemorySegment) Lib.PROPERTY.invokeExact(dev, key);
		} finally {
			Lib.RELEASE.invokeExact(key);
		}
	}

	private static boolean is(MemorySegment ref, long type) throws Throwable {
		return !isNull(ref) && (long) Lib.TYPE.invokeExact(ref) == type;
	}

	private static String string(Arena arena, MemorySegment ref) throws Throwable {
		if (!is(ref, Lib.STRING_TYPE)) return "";
		MemorySegment buf = arena.allocate(512);
		return (byte) Lib.GET_STRING.invokeExact(ref, buf, 512L, UTF8) == 0 ? "" : buf.getString(0).trim();
	}

	private static int number(Arena arena, MemorySegment ref) throws Throwable {
		if (!is(ref, Lib.NUMBER_TYPE)) return -1;
		MemorySegment out = arena.allocate(JAVA_INT);
		byte exact = (byte) Lib.GET_NUMBER.invokeExact(ref, (long) SINT32, out);
		return out.get(JAVA_INT, 0);
	}

	private static byte[] data(MemorySegment ref) throws Throwable {
		if (!is(ref, Lib.DATA_TYPE)) return new byte[0];
		long n = (long) Lib.DATA_LENGTH.invokeExact(ref);
		return n == 0 ? new byte[0] : ((MemorySegment) Lib.DATA_BYTES.invokeExact(ref)).reinterpret(n).toArray(JAVA_BYTE);
	}

	@Override
	public HidDevice open(String node) throws MouseProblem {
		try {
			MemorySegment match = (MemorySegment) Lib.ID_MATCHING.invokeExact(Long.parseUnsignedLong(node.substring(NODE.length())));
			int service = isNull(match) ? 0 : (int) Lib.FIND_SERVICE.invokeExact(0, match); // releases match itself
			if (service == 0) throw new MouseProblem(MouseProblem.Kind.NOT_FOUND, "The mouse is gone");
			MemorySegment dev;
			try {
				dev = (MemorySegment) Lib.CREATE.invokeExact(MemorySegment.NULL, service);
			} finally {
				int ignored = (int) Lib.RELEASE_SERVICE.invokeExact(service);
			}
			if (isNull(dev)) throw new MouseProblem(MouseProblem.Kind.FAILED, "macOS couldn't open the mouse");
			int r = (int) Lib.OPEN.invokeExact(dev, 0);
			if (r != 0) {
				Lib.RELEASE.invokeExact(dev);
				if (r == NOT_PERMITTED || r == NOT_PRIVILEGED || r == EXCLUSIVE) throw new MouseProblem(MouseProblem.Kind.NO_PERMISSION, "macOS didn't let the game open the mouse");
				throw new MouseProblem(MouseProblem.Kind.FAILED, String.format("Couldn't open the mouse (macOS error 0x%08x)", r));
			}
			return new Device(dev);
		} catch (MouseProblem p) {
			throw p;
		} catch (Throwable t) {
			throw new MouseProblem(MouseProblem.Kind.FAILED, "Couldn't open the mouse: " + t);
		}
	}

	/** Without numbered reports (id 0), macOS leaves the id byte out. */
	private record Device(MemorySegment dev) implements HidDevice {
		@Override
		public byte[] getFeature(int report, int length) throws IOException {
			int skip = report == 0 ? 1 : 0;
			try (Arena arena = Arena.ofConfined()) {
				MemorySegment buf = arena.allocate(length), n = arena.allocate(JAVA_LONG);
				buf.set(JAVA_BYTE, 0, (byte) report);
				n.set(JAVA_LONG, 0, length - skip);
				int r = (int) Lib.GET_REPORT.invokeExact(dev, FEATURE, (long) report, buf.asSlice(skip), n);
				if (r != 0) throw new IOException(String.format("Reading report 0x%x failed (macOS error 0x%08x)", report, r));
				return buf.asSlice(0, Math.min(length, n.get(JAVA_LONG, 0) + skip)).toArray(JAVA_BYTE);
			} catch (IOException e) {
				throw e;
			} catch (Throwable t) {
				throw new IOException(t);
			}
		}

		@Override
		public void setFeature(byte[] data) throws IOException {
			int report = data[0] & 0xFF, skip = report == 0 ? 1 : 0;
			try (Arena arena = Arena.ofConfined()) {
				MemorySegment buf = arena.allocateFrom(JAVA_BYTE, data);
				int r = (int) Lib.SET_REPORT.invokeExact(dev, FEATURE, (long) report, buf.asSlice(skip), (long) data.length - skip);
				if (r != 0) throw new IOException(String.format("Writing report 0x%x failed (macOS error 0x%08x)", report, r));
			} catch (IOException e) {
				throw e;
			} catch (Throwable t) {
				throw new IOException(t);
			}
		}

		@Override
		public void close() {
			try {
				int ignored = (int) Lib.CLOSE.invokeExact(dev, 0);
				Lib.RELEASE.invokeExact(dev);
			} catch (Throwable ignored) {
			}
		}
	}
}
