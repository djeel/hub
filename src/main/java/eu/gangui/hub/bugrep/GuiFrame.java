package eu.gangui.hub.bugrep;

import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.Messages;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minestom.server.component.DataComponents;
import net.minestom.server.inventory.Inventory;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;

/**
 * Minimal hub GUI frame for the {@code /bug} menus: decorative glass
 * on the chest borders, close button on the bottom-right corner.
 * Deco panes are unnamed so the click router ignores them.
 */
public final class GuiFrame {

	private GuiFrame() {
	}

	/** Close corner (bottom-right), identical for every framed menu. */
	public static int closeSlot(int size) {
		return size - 1;
	}

	/** Border slots (first/last row plus both side columns) carry the deco glass. */
	public static boolean isBorder(int size, int slot) {
		if (slot < 0 || slot >= size) return false;
		int col = slot % 9;
		if (col == 0 || col == 8) return true;
		int row = slot / 9;
		return row == 0 || row == size / 9 - 1;
	}

	/** Unnamed deco pane, always black with no lore: the emptiest possible glass. */
	public static ItemStack decoPane(int slot) {
		return ItemStack.of(Material.BLACK_STAINED_GLASS_PANE);
	}

	/** True for unnamed gray/black glass: decorative frame clicks the router must ignore. */
	public static boolean isDeco(ItemStack stack) {
		if (stack == null || stack.isAir()) return false;
		Material material = stack.material();
		if (material != Material.GRAY_STAINED_GLASS_PANE
			&& material != Material.BLACK_STAINED_GLASS_PANE) return false;
		return stack.get(DataComponents.CUSTOM_NAME) == null;
	}

	/** Border slots outside used (content plus corner actions) receive deco glass. */
	public static Set<Integer> decoSlots(int size, Set<Integer> used) {
		Set<Integer> out = new HashSet<>();
		for (int slot = 0; slot < size; slot++) {
			if (isBorder(size, slot) && (used == null || !used.contains(slot))) out.add(slot);
		}
		return out;
	}

	/** Borders every still-empty border slot with deco glass, preserving content and corners. */
	public static void frame(Inventory gui) {
		Set<Integer> used = new HashSet<>();
		for (int slot = 0; slot < gui.getSize(); slot++) {
			if (!gui.getItemStack(slot).isAir()) used.add(slot);
		}
		for (int slot : decoSlots(gui.getSize(), used)) gui.setItemStack(slot, decoPane(slot));
	}

	/** Standard close button: barrier on the bottom-right corner. */
	public static ItemStack closeItem(HubSettings.Language lang) {
		return ItemStack.of(Material.BARRIER)
			.with(DataComponents.CUSTOM_NAME, Messages.get(lang, "close.name"))
			.with(DataComponents.LORE, List.of(Messages.get(lang, "close.lore")));
	}

	/** Standard previous button: arrow with its hint lore. */
	public static ItemStack previousItem(HubSettings.Language lang) {
		return ItemStack.of(Material.ARROW)
			.with(DataComponents.CUSTOM_NAME, Messages.get(lang, "previous.name"))
			.with(DataComponents.LORE, List.of(Messages.get(lang, "previous.lore")));
	}
}
