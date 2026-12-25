package at.tpollheimer.universaltool.mouse;

import java.io.IOException;
import java.nio.file.Path;

/**
 * An opened mouse the mod can change. {@link MouseDrivers} lists the drivers; {@link MouseService} calls them from its
 * worker thread only, so the calls may block.
 * <p>
 * Rules for every driver: only write what a published protocol describes, never firmware. {@link #save} writes only
 * what changed, reads it back and compares. {@link #ensureBackup} runs before anything can be written. Keep each
 * model's backups apart, so one mouse's backup is never written to another.
 */
public interface MouseDriver extends AutoCloseable {
	/** Shown on the screen: "ROCCAT Kone Aimo". */
	String name();

	/** "1e7d:2e2c", as in {@link MouseFinder.Found#usbId()}. */
	String usbId();

	/** Where it was opened: "/dev/hidraw3". */
	String node();

	MouseCaps caps();

	/** Profiles count from 0. */
	MouseProfile read(int profile) throws IOException;

	/** Writes the changes since {@code before} and checks them. Returns what to tell the player (with ✔ if it's all good). */
	String save(int profile, MouseProfile changed, MouseProfile before) throws IOException;

	int activeProfile() throws IOException;

	void setActiveProfile(int profile) throws IOException;

	/** Backs everything up if there's no backup of this model yet. Returns the file made, or null. */
	Path ensureBackup() throws IOException;

	Path backup() throws IOException;

	/** Writes the newest backup back. Returns the file, or null if there's none. */
	Path restoreLatest() throws IOException;

	@Override
	void close();
}
