package eu.gangui.hub.rank;

import eu.gangui.common.rank.ChatFormat;
import eu.gangui.common.rank.Rank;
import eu.gangui.common.rank.TierLadder;
import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.HubTexts;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chat line hover card, /profile click, single-line nametag. Ported from combats. */
final class ChatFormatTest {

	private static String plain(Component component) {
		return PlainTextComponentSerializer.plainText().serialize(component);
	}

	@Test
	void chatLineCarriesHoverCardAndProfileClick() {
		Component line = ChatFormat.line(Rank.MOD, HubTexts.INSTANCE,
			HubTexts.lang(HubSettings.Language.FR), "Alex", "gg");
		assertTrue(line.hoverEvent() != null);
		String hover = plain((Component) line.hoverEvent().value());
		assertTrue(hover.contains("MOD"));
		assertTrue(hover.contains("profil"));
		assertEquals(ClickEvent.runCommand("/profile Alex"), line.clickEvent());
		assertTrue(plain(line).endsWith("gg"));
	}

	@Test
	void profileCardShowsGradePseudoAndHint() {
		Component card = ChatFormat.profileCard(Rank.ADMIN, HubTexts.INSTANCE,
			HubTexts.lang(HubSettings.Language.EN), "Sam");
		String text = plain(card);
		assertTrue(text.contains("ADMIN"));
		assertTrue(text.contains("Sam"));
		assertTrue(text.contains("profile"));
	}

	@Test
	void nametagFitsOnSinglePlateLine() {
		// Vanilla plates render one line only (a newline is stripped client-side).
		String plate = plain(ChatFormat.nametag(Rank.MOD, TierLadder.Tier.HT2, HubTexts.INSTANCE,
			HubTexts.lang(HubSettings.Language.FR), "Sam"));
		assertTrue(plate.contains("Sam"));
		assertTrue(plate.contains("MOD"));
		assertTrue(plate.contains("[HT2]"));
		assertTrue(!plate.contains("\n"));
	}

	@Test
	void unrankedNametagHasNoTierTag() {
		String plate = plain(ChatFormat.nametag(Rank.MEMBER, TierLadder.Tier.UNRANKED, HubTexts.INSTANCE,
			HubTexts.lang(HubSettings.Language.FR), "Sam"));
		assertTrue(plate.contains("Sam"));
		assertTrue(!plate.contains("["));
	}

	@Test
	void cardIsClickableDisplayName() {
		Component card = ChatFormat.card(Rank.MOD, TierLadder.Tier.UNRANKED, HubTexts.INSTANCE,
			HubTexts.lang(HubSettings.Language.FR), "Alex");
		assertTrue(card.hoverEvent() != null);
		assertEquals(ClickEvent.runCommand("/profile Alex"), card.clickEvent());
		assertTrue(plain(card).endsWith("Alex"));
	}
}
