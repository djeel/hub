package eu.gangui.hub.text;

import eu.gangui.common.text.Texts;
import eu.gangui.hub.settings.HubSettings;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Both bundles carry the same keys, and every template parses. */
final class MessagesTest {

	private static final String[] KEYS = {"rank.ai", "rank.admin", "rank.mod", "rank.build",
		"rank.dev", "rank.media", "rank.aether", "rank.lumos", "rank.nox", "rank.host",
		"rank.member", "rank.ally", "rank.enemy",
		"board.rank", "board.rank.none", "board.name", "board.online",
		"tab.header", "tab.online", "tab.footer",
		"chat.hover.hint", "profile.unknown",
		"welcome.body", "welcome.discord", "hub.join", "hub.quit",
		"menu.choose", "menu.settings", "menu.settings.desc", "menu.open",
		"menu.game.rush.desc", "menu.game.hg.desc", "menu.game.combats.desc",
		"settings.title", "settings.language", "settings.language.desc",
		"settings.announcements", "settings.announcements.desc",
		"settings.autoqueue", "settings.autoqueue.desc",
		"settings.particles", "settings.particles.desc",
		"settings.saved", "settings.back", "help.commands",
		"cmd.lang.set", "lang.reload.done", "lang.reload.failed",
		"lang.reload.disabled", "lang.reload.denied", "lang.status",
		"hotbar.menu.name", "hotbar.menu.lore",
		"hotbar.settings.name", "hotbar.settings.lore"};

	@Test
	void frenchAndEnglishCarryTheSameKeys() throws Exception {
		Properties fr = new Properties();
		Properties en = new Properties();
		try (var in = Messages.class.getResourceAsStream("/lang/fr.properties")) {
			fr.load(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
		try (var in = Messages.class.getResourceAsStream("/lang/en.properties")) {
			en.load(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
		for (String key : KEYS) {
			assertTrue(fr.containsKey(key), "fr lacks " + key);
			assertTrue(en.containsKey(key), "en lacks " + key);
		}
	}

	/** The lib key contract stays covered by both hub bundles (adoption gate). */
	@Test
	void libRequiredKeysArePresentInBothBundles() throws Exception {
		Properties fr = new Properties();
		Properties en = new Properties();
		try (var in = Messages.class.getResourceAsStream("/lang/fr.properties")) {
			fr.load(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
		try (var in = Messages.class.getResourceAsStream("/lang/en.properties")) {
			en.load(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
		assertEquals(23, Texts.requiredKeys().size());
		for (String key : Texts.requiredKeys()) {
			assertTrue(fr.containsKey(key), "fr lacks lib key " + key);
			assertTrue(en.containsKey(key), "en lacks lib key " + key);
		}
	}

	@Test
	void templatesParseAndFill() {
		assertTrue(PlainTextComponentSerializer.plainText()
			.serialize(Messages.get(HubSettings.Language.FR, "welcome.body")).contains("/menu"));
		assertTrue(PlainTextComponentSerializer.plainText()
			.serialize(Messages.get(HubSettings.Language.EN, "welcome.body")).contains("/menu"));
		assertEquals("Admin",
			Messages.raw(HubSettings.Language.FR, "rank.admin"));
	}
}
