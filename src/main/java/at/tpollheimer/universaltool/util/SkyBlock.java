package at.tpollheimer.universaltool.util;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;

/**
 * The little the mod needs to know about Hypixel SkyBlock, read straight from the game (no Skyblocker needed): an
 * item's SkyBlock id and data, and whether you're on SkyBlock (its sidebar says so).
 */
public final class SkyBlock {
	private SkyBlock() {
	}

	/** The item's SkyBlock data ("ExtraAttributes"), empty for vanilla items. */
	public static CompoundTag data(ItemStack stack) {
		CustomData d = stack.get(DataComponents.CUSTOM_DATA);
		return d == null ? new CompoundTag() : d.copyTag();
	}

	/** The item's SkyBlock id, e.g. ASPECT_OF_THE_VOID ("" for vanilla items). */
	public static String itemId(ItemStack stack) {
		return data(stack).getStringOr("id", "");
	}

	/** A whole-number value from the item's SkyBlock data (e.g. ethermerge), or 0. */
	public static int intValue(ItemStack stack, String key) {
		return data(stack).getIntOr(key, 0);
	}

	/** Whether the sidebar's title says SKYBLOCK. */
	public static boolean isOn() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return false;
		Objective o = mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
		return o != null && isSkyBlockTitle(o.getDisplayName().getString());
	}

	/** "SKYBLOCK", "SKYBLOCK CO-OP", "SKYBLOCK GUEST"… (formatting codes and decorations ignored). */
	public static boolean isSkyBlockTitle(String title) {
		return title.replaceAll("§.", "").toUpperCase(java.util.Locale.ROOT).contains("SKYBLOCK");
	}
}
