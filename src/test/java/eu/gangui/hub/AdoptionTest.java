package eu.gangui.hub;

import eu.gangui.common.presentation.Theme;
import eu.gangui.common.rank.ChatFormat;
import eu.gangui.common.rank.Rank;
import eu.gangui.common.text.Lang;
import eu.gangui.common.text.Texts;
import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.HubTexts;
import eu.gangui.hub.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Adoption contract: hub bundles satisfy the lib key set and the bridge reads like the old code. */
final class AdoptionTest {

	private static String plain(Component component) {
		return PlainTextComponentSerializer.plainText().serialize(component);
	}

	@Test
	void hubBundlesCarryEveryLibRequiredKey() {
		assertEquals(23, Texts.requiredKeys().size());
		for (HubSettings.Language lang : HubSettings.Language.values()) {
			for (String key : Texts.requiredKeys()) {
				assertFalse(Messages.raw(lang, key).startsWith("<red>missing text"),
					lang + " lacks " + key);
			}
		}
	}

	@Test
	void langMappingIsFrenchFirst() {
		assertEquals(Lang.FR, HubTexts.lang(HubSettings.Language.FR));
		assertEquals(Lang.EN, HubTexts.lang(HubSettings.Language.EN));
		assertEquals(HubSettings.Language.FR, HubTexts.hub(Lang.FR));
		assertEquals(HubSettings.Language.EN, HubTexts.hub(Lang.EN));
	}

	@Test
	void thirteenGradesKeepLevelsAndPermissions() {
		assertEquals(13, Rank.values().length);
		assertEquals(Rank.AI, Rank.values()[0]);
		assertEquals(Rank.ENEMY, Rank.values()[12]);
		assertEquals(3, Rank.AI.level());
		assertEquals(2, Rank.MOD.level());
		assertEquals(0, Rank.MEMBER.level());
		assertTrue(Rank.ADMIN.canAdministrate());
		assertFalse(Rank.MOD.canAdministrate());
		assertTrue(Rank.MOD.canModerate());
		assertFalse(Rank.MEMBER.canModerate());
	}

	@Test
	void legacyRushGradesReadAsMember() {
		assertEquals(Rank.MEMBER, Rank.byName("VIP"));
		assertEquals(Rank.MEMBER, Rank.byName("player"));
		assertEquals(Rank.MOD, Rank.byName("mod"));
		assertNull(Rank.byName("nope"));
		assertNull(Rank.byName(null));
	}

	@Test
	void labelsStayBoldUppercaseWithExplicitClose() {
		assertEquals("<bold><color:#FFA26E>MOD</color></bold>",
			Rank.MOD.miniLabel(HubTexts.INSTANCE, Lang.FR));
		assertEquals("<bold><color:#FF5555>ADMIN</color></bold>",
			Rank.ADMIN.miniLabel(HubTexts.INSTANCE, Lang.EN));
		assertTrue(Rank.MEMBER.prefix(HubTexts.INSTANCE, Lang.FR).equals(Component.empty()));
		assertFalse(Rank.MOD.prefix(HubTexts.INSTANCE, Lang.FR).equals(Component.empty()));
		assertEquals("Member", Rank.MEMBER.gradeName(HubTexts.INSTANCE, Lang.EN));
	}

	@Test
	void tabAndChatReadThroughTheBridge() {
		for (HubSettings.Language lang : HubSettings.Language.values()) {
			Lang mapped = HubTexts.lang(lang);
			assertTrue(plain(Theme.tabHeader(HubTexts.INSTANCE, mapped, 7)).contains("HUB"));
			assertTrue(plain(Theme.tabHeader(HubTexts.INSTANCE, mapped, 7)).contains("7"));
			assertTrue(plain(Theme.tabFooter(HubTexts.INSTANCE, mapped, "")).contains("mc.gangui.eu"));
			assertTrue(plain(ChatFormat.line(Rank.MOD, HubTexts.INSTANCE, mapped, "Alex", "gg")).endsWith("gg"));
		}
	}
}
