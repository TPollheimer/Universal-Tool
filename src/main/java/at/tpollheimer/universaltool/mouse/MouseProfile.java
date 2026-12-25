package at.tpollheimer.universaltool.mouse;

/**
 * One profile's settings, read from a mouse and changed on the screen. Nothing here talks to the mouse. Only the
 * methods for what {@link #caps()} lists have to work; the rest throw.
 */
public interface MouseProfile {
	MouseCaps caps();

	/** An independent copy to change. */
	MouseProfile copy();

	/** Whether both would be stored the same on the mouse. */
	boolean sameAs(MouseProfile other);

	// ---- DPI and polling rate ----------------------------------------------------------------------------------------

	default int dpi(int stage) {
		throw missing();
	}

	default void setDpi(int stage, int dpi) {
		throw missing();
	}

	default int activeStage() {
		throw missing();
	}

	default void setActiveStage(int stage) {
		throw missing();
	}

	/** In Hz, -1 if the mouse says something unknown. */
	default int pollingHz() {
		throw missing();
	}

	default void setPollingHz(int hz) {
		throw missing();
	}

	// ---- Lighting ----------------------------------------------------------------------------------------------------

	default int effect() {
		throw missing();
	}

	default void setEffect(int code) {
		throw missing();
	}

	default int effectSpeed() {
		throw missing();
	}

	default void setEffectSpeed(int speed) {
		throw missing();
	}

	default int brightness() {
		throw missing();
	}

	default void setBrightness(int brightness) {
		throw missing();
	}

	/** 0xRRGGBB. */
	default int color(String zone) {
		throw missing();
	}

	default void setColor(String zone, int rgb) {
		throw missing();
	}

	// ---- Buttons -----------------------------------------------------------------------------------------------------

	default int action(int slot) {
		throw missing();
	}

	/** Modifiers and usage (HID) only count for the shortcut action. */
	default void setAction(int slot, int action, int modifiers, int usage) {
		throw missing();
	}

	/** The {HID modifier bits, HID key usage} of a slot with the shortcut action. */
	default int[] shortcut(int slot) {
		throw missing();
	}

	/** What a slot does, for the screen. */
	default String describe(int slot) {
		throw missing();
	}

	/** Whether some button does a left click (without one, the mouse can't click in menus). */
	default boolean hasLeftClick() {
		throw missing();
	}

	private static UnsupportedOperationException missing() {
		return new UnsupportedOperationException("This mouse doesn't have that setting");
	}
}
