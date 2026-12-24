package at.tpollheimer.universaltool.mouse;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.VarHandle;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Linux: devices from /sys (readable by everyone, nothing is sent), feature reports with hidraw's {@code ioctl}. */
final class LinuxHid implements HidSystem {
	private static final int O_RDWR = 2, EACCES = 13, ENOENT = 2;
	private static final int BUS_USB = 3, BUS_BLUETOOTH = 5;

	private static final Linker LINKER = Linker.nativeLinker();
	private static final StructLayout CAPTURE = Linker.Option.captureStateLayout();
	private static final VarHandle ERRNO = CAPTURE.varHandle(MemoryLayout.PathElement.groupElement("errno"));
	private static MethodHandle open, ioctl, close;

	@Override
	public List<Raw> list() {
		List<Raw> out = new ArrayList<>();
		try (Stream<Path> dirs = Files.list(Path.of("/sys/class/hidraw"))) {
			for (Path p : dirs.sorted().toList()) {
				try {
					Raw r = raw("/dev/" + p.getFileName(), Files.readString(p.resolve("device/uevent")), Files.readAllBytes(p.resolve("device/report_descriptor")));
					if (r != null) out.add(r);
				} catch (IOException ignored) {
				}
			}
		} catch (IOException e) {
			return List.of();
		}
		return out;
	}

	/** Null for anything that isn't on USB or Bluetooth (a laptop's touchpad counts as a mouse too, over I2C). */
	static Raw raw(String node, String uevent, byte[] desc) {
		Map<String, String> ev = MouseFinder.uevent(uevent);
		String hidId = ev.get("HID_ID");
		int[] id = MouseFinder.hidId(hidId);
		if (id == null) return null;
		int bus = Integer.parseInt(hidId.substring(0, hidId.indexOf(':')), 16);
		if (bus != BUS_USB && bus != BUS_BLUETOOTH) return null;
		String phys = ev.getOrDefault("HID_PHYS", "");
		return new Raw(node, id[0], id[1], ev.getOrDefault("HID_NAME", "Unknown"), MouseFinder.interfaceNumber(phys),
				id[0] + ":" + id[1] + "@" + phys.replaceAll("/input\\d+$", ""), MouseFinder.isMouse(desc), -1, MouseFinder.summarize(desc), HexFormat.of().formatHex(desc));
	}

	@Override
	public HidDevice open(String node) throws MouseProblem {
		bind();
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment state = arena.allocate(CAPTURE);
			int fd = (int) open.invokeExact(state, arena.allocateFrom(node), O_RDWR, 0);
			if (fd < 0) {
				int errno = (int) ERRNO.get(state, 0L);
				if (errno == EACCES) throw new MouseProblem(MouseProblem.Kind.NO_PERMISSION, "No permission to open " + node);
				if (errno == ENOENT) throw new MouseProblem(MouseProblem.Kind.NOT_FOUND, node + " is gone");
				throw new MouseProblem(MouseProblem.Kind.FAILED, "Couldn't open " + node + " (errno " + errno + ")");
			}
			return new Device(fd);
		} catch (MouseProblem p) {
			throw p;
		} catch (Throwable t) {
			throw new MouseProblem(MouseProblem.Kind.FAILED, "Couldn't open " + node + ": " + t);
		}
	}

	private static synchronized void bind() {
		if (open != null) return;
		var libc = LINKER.defaultLookup();
		Linker.Option errno = Linker.Option.captureCallState("errno");
		open = LINKER.downcallHandle(libc.find("open").orElseThrow(),
				FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT), errno, Linker.Option.firstVariadicArg(2));
		ioctl = LINKER.downcallHandle(libc.find("ioctl").orElseThrow(),
				FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS), errno, Linker.Option.firstVariadicArg(2));
		close = LINKER.downcallHandle(libc.find("close").orElseThrow(), FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
	}

	/**
	 * Checks the native calls work at all: an HID ioctl on /dev/null has to fail with ENOTTY (25), and that errno has
	 * to come back. Returns the errno (for the tests).
	 */
	public static int selfTest() throws Throwable {
		bind();
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment state = arena.allocate(CAPTURE);
			int fd = (int) open.invokeExact(state, arena.allocateFrom("/dev/null"), O_RDWR, 0);
			if (fd < 0) return -1000 - (int) ERRNO.get(state, 0L);
			MemorySegment buf = arena.allocate(3);
			int n = (int) ioctl.invokeExact(state, fd, ioc(0x07, 3), buf);
			int errno = n < 0 ? (int) ERRNO.get(state, 0L) : 0;
			int ignored = (int) close.invokeExact(fd);
			return errno;
		}
	}

	/** _IOC(_IOC_READ|_IOC_WRITE, 'H', nr, size): 0x06 sets a feature report, 0x07 gets one. */
	public static long ioc(int nr, int size) {
		return ((3L << 30) | ((long) size << 16) | ('H' << 8) | nr) & 0xFFFFFFFFL;
	}

	private record Device(int fd) implements HidDevice {
		@Override
		public byte[] getFeature(int report, int length) throws IOException {
			try (Arena arena = Arena.ofConfined()) {
				MemorySegment buf = arena.allocate(length);
				buf.set(ValueLayout.JAVA_BYTE, 0, (byte) report);
				MemorySegment state = arena.allocate(CAPTURE);
				int n = (int) ioctl.invokeExact(state, fd, ioc(0x07, length), buf);
				if (n < 0) throw new IOException("Reading report 0x" + Integer.toHexString(report) + " failed (errno " + (int) ERRNO.get(state, 0L) + ")");
				return buf.asSlice(0, n).toArray(ValueLayout.JAVA_BYTE);
			} catch (IOException e) {
				throw e;
			} catch (Throwable t) {
				throw new IOException(t);
			}
		}

		@Override
		public void setFeature(byte[] data) throws IOException {
			try (Arena arena = Arena.ofConfined()) {
				MemorySegment buf = arena.allocateFrom(ValueLayout.JAVA_BYTE, data);
				MemorySegment state = arena.allocate(CAPTURE);
				int n = (int) ioctl.invokeExact(state, fd, ioc(0x06, data.length), buf);
				if (n < 0) throw new IOException("Writing report 0x" + Integer.toHexString(data[0] & 0xFF) + " failed (errno " + (int) ERRNO.get(state, 0L) + ")");
			} catch (IOException e) {
				throw e;
			} catch (Throwable t) {
				throw new IOException(t);
			}
		}

		@Override
		public void close() {
			try {
				int ignored = (int) LinuxHid.close.invokeExact(fd);
			} catch (Throwable ignored) {
			}
		}
	}
}
