package eu.gangui.hub;

import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.Messages;
import net.minestom.server.entity.Player;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.jspecify.annotations.NullMarked;

/**
 * Lobby hotbar spec: compass on slot 0 opens the game menu, settings item
 * on the last slot opens the settings screen. Empty slots stay empty; item
 * names follow the viewer's language and are repainted on /lang switch.
 */
@NullMarked
public final class HubHotbar {

	static final int SLOT_MENU = 0;
	static final int SLOT_SETTINGS = 8;

	private HubHotbar() {
	}

	static Material materialAt(int slot) {
		if (slot == SLOT_MENU) return Material.COMPASS;
		if (slot == SLOT_SETTINGS) return Material.COMPARATOR;
		return null;
	}

	/** Paints the two hotbar items in the viewer's language. */
	static void give(Player player, HubSettings.Language lang) {
		player.getInventory().setItemStack(SLOT_MENU, ItemStack.of(Material.COMPASS)
			.with(net.minestom.server.component.DataComponents.CUSTOM_NAME,
				Messages.get(lang, "hotbar.menu.name"))
			.with(net.minestom.server.component.DataComponents.LORE, java.util.List.of(
				Messages.get(lang, "hotbar.menu.lore"))));
		player.getInventory().setItemStack(SLOT_SETTINGS, ItemStack.of(Material.COMPARATOR)
			.with(net.minestom.server.component.DataComponents.CUSTOM_NAME,
				Messages.get(lang, "hotbar.settings.name"))
			.with(net.minestom.server.component.DataComponents.LORE, java.util.List.of(
				Messages.get(lang, "hotbar.settings.lore"))));
	}

	/** True for the two lobby items (drop guard, use handler). */
	static boolean isHotbarItem(Material material) {
		return material == Material.COMPASS || material == Material.COMPARATOR;
	}
}
