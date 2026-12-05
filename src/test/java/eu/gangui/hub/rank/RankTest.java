package eu.gangui.hub.rank;

import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.Messages;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 13 house grades: glyphs, levels, permissions, labels, lookup. */
final class RankTest {

	@Test
	void thirteenGradesInListedOrder() {
		assertEquals(13, Rank.values().length);
		assertEquals(Rank.AI, Rank.values()[0]);
		assertEquals(Rank.ENEMY, Rank.values()[12]);
	}

	@Test
	void modGlyphSitsAtE002WithDarkTwin() {
		assertEquals("\uE002", Rank.MOD.glyph());
		assertEquals("\uE102", Rank.MOD.darkGlyph());
		assertEquals("\uE000", Rank.AI.glyph());
		assertEquals("\uE10A", Rank.MEMBER.darkGlyph());
	}

	@Test
	void levelsDriveModeration() {
		assertEquals(3, Rank.AI.level());
		assertEquals(3, Rank.ADMIN.level());
		assertEquals(2, Rank.MOD.level());
		assertEquals(0, Rank.MEMBER.level());
		assertTrue(Rank.AI.canAdministrate());
		assertTrue(Rank.ADMIN.canAdministrate());
		assertFalse(Rank.MOD.canAdministrate());
		assertTrue(Rank.MOD.canModerate());
		assertFalse(Rank.MEMBER.canModerate());
		assertFalse(Rank.BUILD.canModerate());
	}

	@Test
	void byNameIsCaseInsensitiveAndKeepsNullContract() {
		assertEquals(Rank.MOD, Rank.byName("mod"));
		assertEquals(Rank.MOD, Rank.byName("MOD"));
		assertEquals(Rank.MEMBER, Rank.byName("Member"));
		assertNull(Rank.byName(null));
		assertNull(Rank.byName("vip"));
		assertNull(Rank.byName("player"));
		assertNull(Rank.byName("nope"));
	}

	@Test
	void memberPrefixIsEmptyOthersWearGrade() {
		assertTrue(Rank.MEMBER.prefix(HubSettings.Language.FR).equals(net.kyori.adventure.text.Component.empty()));
		assertFalse(Rank.MOD.prefix(HubSettings.Language.FR).equals(net.kyori.adventure.text.Component.empty()));
	}

	@Test
	void labelsAreBoldUppercaseWithExplicitClose() {
		assertEquals("<bold><color:#FFA26E>MOD</color></bold>", Rank.MOD.miniLabel(HubSettings.Language.FR));
		assertEquals("<bold><color:#FF5555>ADMIN</color></bold>", Rank.ADMIN.miniLabel(HubSettings.Language.EN));
		assertTrue(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
			.serialize(Rank.MOD.label(HubSettings.Language.FR)).contains("MOD"));
	}

	@Test
	void coloredWearsGradeColorWithExplicitClose() {
		assertTrue(Rank.MOD.colored("x").contains("#FFA26E"));
		assertTrue(Rank.ADMIN.colored("x").contains("#FF5555"));
		assertTrue(Rank.HOST.colored("x").contains("#FFAA00"));
		assertTrue(Rank.MEMBER.colored("x").contains("#F2F4FA"));
		assertFalse(Rank.MOD.colored("x").contains("</#"));
		assertDoesNotThrow(() -> Messages.mini(Rank.MOD.colored("x")));
	}

	@Test
	void nameColorAndGradeName() {
		assertEquals(net.kyori.adventure.text.format.TextColor.color(0xF2F4FA), Rank.MEMBER.nameColor());
		assertEquals("Member", Rank.MEMBER.gradeName(HubSettings.Language.EN));
	}
}
