package at.tpollheimer.universaltool.mouse;

import java.io.IOException;

/** An opened HID interface. The first byte of a report is its id. Calls may block. */
interface HidDevice {
	byte[] getFeature(int report, int length) throws IOException;

	void setFeature(byte[] data) throws IOException;

	void close();
}
