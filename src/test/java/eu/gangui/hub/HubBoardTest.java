package eu.gangui.hub;

import eu.gangui.common.rank.Rank;
import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.HubTexts;
import eu.gangui.hub.text.Messages;
import java.util.List;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hub-shape board assembly: grade line per rank, pseudo and online stats. */
final class HubBoardTest {

	@Test
	void hubLinesCarryGradePseudoAndOnline() {
		List<String> lines = HubWelcome.hubLines(Rank.MOD, HubSettings.Language.FR, "Sam", "3");
		assertEquals(6, lines.size());
		assertTrue(lines.get(1).contains(
			Rank.MOD.miniLabel(HubTexts.INSTANCE, HubTexts.lang(HubSettings.Language.FR))));
		assertTrue(PlainTextComponentSerializer.plainText()
			.serialize(Messages.mini(lines.get(2))).contains("Sam"));
		assertTrue(PlainTextComponentSerializer.plainText()
			.serialize(Messages.mini(lines.get(3))).contains("3"));
	}

	@Test
	void memberGradeLineFallsBackToPlainRankName() {
		String grade = HubWelcome.gradeLine(Rank.MEMBER, HubSettings.Language.FR);
		assertTrue(PlainTextComponentSerializer.plainText().serialize(Messages.mini(grade))
			.contains(Messages.raw(HubSettings.Language.FR, "board.rank.none")));
		String mod = HubWelcome.gradeLine(Rank.MOD, HubSettings.Language.EN);
		assertTrue(mod.contains(
			Rank.MOD.miniLabel(HubTexts.INSTANCE, HubTexts.lang(HubSettings.Language.EN))));
	}
}
