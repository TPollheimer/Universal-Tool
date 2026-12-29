package nofrills.hud.clickgui;

import java.util.List;

import net.minecraft.network.chat.Component;

/** A stand-in for the in-game test, with the names the real mod uses (from its source). Not the real mod. */
public final class ClickGui {
	public static final Feature FEATURE = new Feature();

	public static List<Category> buildCategories() {
		return List.of(new Category());
	}

	public static final class Category {
		public String title = "Dungeons";
		public List<Module> features = List.of(new Module());
	}

	public static final class Feature {
		private boolean value;

		public boolean isActive() {
			return value;
		}

		public void setActive(boolean on) {
			value = on;
		}
	}

	public static final class Module {
		public Component activeText = Component.literal("Key Alert");
		public PlainLabel label = new PlainLabel("Key Alert", "Alerts you when a Wither/Blood key is dropped/obtained.");
		public Feature feature = FEATURE;
		public Object element = null;
		public SettingsScreen options = new SettingsScreen();
	}

	public static final class SettingsScreen {
		public List<Object> settings = List.of(new Separator(), new TitleInput());
	}

	public static final class Separator {
	}

	public static final class TitleInput {
		public List<Object> children() {
			return List.of(new PlainLabel("Dropped Title", "The title to display once a key is dropped."));
		}
	}

	public record PlainLabel(String getText, String getTooltip) {
	}
}
