package eu.gangui.hub.ui;

import eu.gangui.common.presentation.BoardModel;
import eu.gangui.common.presentation.Theme;
import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.HubTexts;
import eu.gangui.hub.text.Messages;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hub-shape board contract: separators, grade line, stats, gold footer. */
final class BoardModelTest {

	private static String plain(Component component) {
		return PlainTextComponentSerializer.plainText().serialize(component);
	}

	@Test
	void hubLobbyCardShape() {
		List<String> lines = BoardModel.lobbyLines("grade", "pseudo", "online");
		assertEquals(6, lines.size());
		assertEquals(BoardModel.SEPARATOR, lines.get(0));
		assertEquals(BoardModel.SEPARATOR, lines.get(4));
		assertEquals(BoardModel.GOLD_FOOTER, lines.get(5));
		assertEquals(BoardModel.footer(), BoardModel.GOLD_FOOTER);
	}

	@Test
	void statJoinsLabelAndValue() {
		Component rendered = Messages.mini(BoardModel.stat("Pseudo", "Sam"));
		String text = plain(rendered);
		assertTrue(text.contains("Pseudo"));
		assertTrue(text.contains("Sam"));
	}

	@Test
	void tabHeaderCarriesHubNameAndCount() {
		for (HubSettings.Language lang : HubSettings.Language.values()) {
			Component header = Theme.tabHeader(HubTexts.INSTANCE, HubTexts.lang(lang), 7);
			assertTrue(plain(header).contains("HUB"));
			assertTrue(plain(header).contains("7"));
			assertTrue(plain(Theme.tabFooter(HubTexts.INSTANCE, HubTexts.lang(lang), "")).contains("mc.gangui.eu"));
		}
	}
}
