package at.tpollheimer.universaltool.mouse;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The ROCCAT Kone Aimo (Remastered / 16K) behind the general interface. It only passes calls on: the bytes are
 * {@link AimoSettings} and {@link AimoButtons}, and saving, checking and backups are {@link MouseService.Session}.
 */
public final class AimoDriver implements MouseDriver {
	public static final MouseCaps CAPS = new MouseCaps(AimoDevice.PROFILES,
			new MouseCaps.Dpi(5, 100, 16000, 100, List.of(400, 800, 1600, 3200), true),
			Arrays.stream(AimoSettings.POLLING_HZ).boxed().toList(),
			new MouseCaps.Lighting(AimoSettings.EFFECTS, 11, 255, List.copyOf(AimoSettings.ZONES.keySet())),
			new MouseCaps.Buttons(List.of(AimoButtons.SLOT_NAMES), "Easy-Shift", AimoButtons.ACTIONS, groups(), 0, AimoButtons.SHORTCUT, wheel()));

	private final MouseService.Session session;

	public AimoDriver(AimoDevice dev, Path backups) {
		session = new MouseService.Session(dev, backups);
	}

	private static List<MouseCaps.Group> groups() {
		return List.of(new MouseCaps.Group("Mouse", "Clicks and side buttons", List.of(1, 2, 3, 4, 8, 7)),
				new MouseCaps.Group("Scroll", "Like turning or tilting the wheel", List.of(13, 14, 9, 10)),
				new MouseCaps.Group("DPI", "Mouse speed: the 5 stages", List.of(21, 22, 20)),
				new MouseCaps.Group("Profile", "Switch the mouse's profile", List.of(17, 18, 16)),
				new MouseCaps.Group("Media", "Music and volume", List.of(35, 33, 34, 36, 38, 39, 37)),
				new MouseCaps.Group("Other", "Second layer, or nothing", List.of(AimoButtons.EASY_SHIFT, 0)));
	}

	private static Set<Integer> wheel() {
		return Arrays.stream(AimoButtons.WHEEL_SLOTS).boxed().collect(Collectors.toSet());
	}

	@Override
	public String name() {
		return "ROCCAT Kone Aimo";
	}

	@Override
	public String usbId() {
		return String.format("%04x:%04x", KoneAimo.VID, KoneAimo.PID);
	}

	@Override
	public String node() {
		return session.dev.node();
	}

	@Override
	public MouseCaps caps() {
		return CAPS;
	}

	@Override
	public MouseProfile read(int profile) throws IOException {
		return new Profile(session.load(profile));
	}

	@Override
	public String save(int profile, MouseProfile changed, MouseProfile before) throws IOException {
		Profile c = (Profile) changed;
		return session.save(profile, c.settings, c.buttons, before == null ? null : ((Profile) before).raw());
	}

	@Override
	public int activeProfile() throws IOException {
		return session.dev.activeProfile();
	}

	@Override
	public void setActiveProfile(int profile) throws IOException {
		session.dev.setActiveProfile(profile);
	}

	@Override
	public Path ensureBackup() throws IOException {
		return session.ensureBackup();
	}

	@Override
	public Path backup() throws IOException {
		return session.backup();
	}

	@Override
	public Path restoreLatest() throws IOException {
		Path latest = session.latestBackup();
		if (latest != null) session.restore(latest);
		return latest;
	}

	@Override
	public void close() {
		session.dev.close();
	}

	/** Reports 6 and 7 of one profile. */
	private static final class Profile implements MouseProfile {
		private final AimoSettings settings;
		private final AimoButtons buttons;

		Profile(MouseService.Profile p) {
			settings = p.settings();
			buttons = p.buttons();
		}

		MouseService.Profile raw() {
			return new MouseService.Profile(settings, buttons);
		}

		@Override
		public MouseCaps caps() {
			return CAPS;
		}

		@Override
		public MouseProfile copy() {
			return new Profile(new MouseService.Profile(new AimoSettings(settings.raw()), new AimoButtons(buttons.raw())));
		}

		@Override
		public boolean sameAs(MouseProfile other) {
			return other instanceof Profile o && Arrays.equals(settings.finish(), o.settings.finish()) && Arrays.equals(buttons.raw(), o.buttons.raw());
		}

		@Override
		public int dpi(int stage) {
			return settings.dpi(true)[stage];
		}

		/** X and Y together; the other stages keep their own X and Y. */
		@Override
		public void setDpi(int stage, int dpi) {
			int[] x = settings.dpi(true), y = settings.dpi(false);
			x[stage] = dpi;
			y[stage] = dpi;
			settings.setDpi(x, true, false);
			settings.setDpi(y, false, true);
		}

		@Override
		public int activeStage() {
			return settings.activeStage();
		}

		@Override
		public void setActiveStage(int stage) {
			settings.setActiveStage(stage);
		}

		@Override
		public int pollingHz() {
			return settings.pollingHz();
		}

		@Override
		public void setPollingHz(int hz) {
			settings.setPollingHz(hz);
		}

		@Override
		public int effect() {
			return settings.effect();
		}

		@Override
		public void setEffect(int code) {
			settings.setEffect(code);
		}

		@Override
		public int effectSpeed() {
			return settings.effectSpeed();
		}

		@Override
		public void setEffectSpeed(int speed) {
			settings.setEffectSpeed(speed);
		}

		@Override
		public int brightness() {
			return settings.brightness();
		}

		@Override
		public void setBrightness(int brightness) {
			settings.setBrightness(brightness);
		}

		@Override
		public int color(String zone) {
			return settings.color(zone);
		}

		@Override
		public void setColor(String zone, int rgb) {
			settings.setColor(zone, rgb);
		}

		@Override
		public int action(int slot) {
			return buttons.action(slot);
		}

		@Override
		public void setAction(int slot, int action, int modifiers, int usage) {
			buttons.setAction(slot, action, modifiers, usage);
		}

		@Override
		public int[] shortcut(int slot) {
			return buttons.shortcut(slot);
		}

		@Override
		public String describe(int slot) {
			return buttons.describe(slot);
		}

		@Override
		public boolean hasLeftClick() {
			return buttons.hasLeftClick();
		}
	}
}
