package eu.gangui.hub.rank;

import eu.gangui.common.rank.ChatFormat;
import eu.gangui.common.rank.Rank;
import eu.gangui.common.rank.TierLadder;
import eu.gangui.common.rank.TierTag;
import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.HubTexts;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tier tag shape, tier-to-color mapping. Ported from combats. */
final class TierTagTest {

	private static String plain(Component component) {
		return PlainTextComponentSerializer.plainText().serialize(component);
	}

	@Test
	void tagWearsBracketsAndDisappearsWhenUnranked() {
		assertEquals("[HT2]", plain(TierTag.tag(TierLadder.Tier.HT2)));
		assertEquals("[LT5]", plain(TierTag.tag(TierLadder.Tier.LT5)));
		assertEquals("[MT1]", plain(TierTag.tag(TierLadder.Tier.MT1)));
		assertEquals("", plain(TierTag.tag(TierLadder.Tier.UNRANKED)));
		assertEquals("", plain(TierTag.tag(null)));
		assertEquals("", plain(TierTag.prefix(TierLadder.Tier.UNRANKED)));
		assertTrue(plain(TierTag.prefix(TierLadder.Tier.MT1)).startsWith("[MT1]"));
	}

	@Test
	void colorsSplitLowMidHighAndCrownHt1() {
		assertEquals(TextColor.color(0x9AA3B2), TierTag.color(TierLadder.Tier.LT5));
		assertEquals(TextColor.color(0x9AA3B2), TierTag.color(TierLadder.Tier.LT1));
		assertEquals(TextColor.color(0xFFB300), TierTag.color(TierLadder.Tier.MT5));
		assertEquals(TextColor.color(0xFFB300), TierTag.color(TierLadder.Tier.MT1));
		assertEquals(TextColor.color(0xFC8B4F), TierTag.color(TierLadder.Tier.HT5));
		assertEquals(TextColor.color(0xFC8B4F), TierTag.color(TierLadder.Tier.HT2));
		assertEquals(TextColor.color(0xFF265C), TierTag.color(TierLadder.Tier.HT1));
		assertNotEquals(TierTag.color(TierLadder.Tier.MT1), TierTag.color(TierLadder.Tier.HT2));
		assertNotEquals(TierTag.color(TierLadder.Tier.HT2), TierTag.color(TierLadder.Tier.HT1));
	}

	@Test
	void displayNameWearsRankBeforePseudo() {
		String named = plain(ChatFormat.displayName(Rank.MOD, HubTexts.INSTANCE,
			HubTexts.lang(HubSettings.Language.EN), "Alex"));
		assertTrue(named.contains("MOD"));
		assertTrue(named.endsWith("Alex"));
		assertEquals("Steve", plain(ChatFormat.displayName(Rank.MEMBER, HubTexts.INSTANCE,
			HubTexts.lang(HubSettings.Language.FR), "Steve")));
	}
}
