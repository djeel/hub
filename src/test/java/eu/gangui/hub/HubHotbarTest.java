package eu.gangui.hub;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lobby hotbar contract: compass slot 0 opens the menu, settings last. */
final class HubHotbarTest {

	@Test
	void menuFirstSettingsLast() {
		assertEquals(0, HubHotbar.SLOT_MENU);
		assertEquals(8, HubHotbar.SLOT_SETTINGS);
		assertEquals(Material.COMPASS, HubHotbar.materialAt(HubHotbar.SLOT_MENU));
		assertEquals(Material.COMPARATOR, HubHotbar.materialAt(HubHotbar.SLOT_SETTINGS));
	}

	@Test
	void middleSlotsStayEmpty() {
		for (int slot = 1; slot < 8; slot++) {
			assertEquals(null, HubHotbar.materialAt(slot));
		}
	}

	@Test
	void onlyTheTwoLobbyItemsAreGuarded() {
		assertTrue(HubHotbar.isHotbarItem(Material.COMPASS));
		assertTrue(HubHotbar.isHotbarItem(Material.COMPARATOR));
		assertFalse(HubHotbar.isHotbarItem(Material.DIAMOND_SWORD));
	}

	@Test
	void hotbarNamesShipInBothBundles() throws Exception {
		for (String code : new String[]{"fr", "en"}) {
			Properties props = new Properties();
			try (InputStream in = HubHotbarTest.class.getResourceAsStream("/lang/" + code + ".properties")) {
				props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
			}
			for (String key : new String[]{"hotbar.menu.name", "hotbar.menu.lore",
				"hotbar.settings.name", "hotbar.settings.lore"}) {
				assertTrue(props.containsKey(key), code + " lacks " + key);
			}
		}
	}
}
