package eu.gangui.hub.text;

import eu.gangui.common.text.Texts;
import eu.gangui.hub.settings.HubSettings;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Both bundles carry the same keys, and every template parses. */
final class MessagesTest {

	private static Properties bundle(HubSettings.Language lang) throws Exception {
		Properties props = new Properties();
		String path = "/lang/" + lang.code() + ".properties";
		try (var in = Messages.class.getResourceAsStream(path)) {
			props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
		return props;
	}

	/** FR/EN parity: identical key sets, no blank templates. */
	@Test
	void frenchAndEnglishCarryTheSameKeys() throws Exception {
		Properties fr = bundle(HubSettings.Language.FR);
		Properties en = bundle(HubSettings.Language.EN);
		Set<String> frKeys = new TreeSet<>(fr.stringPropertyNames());
		Set<String> enKeys = new TreeSet<>(en.stringPropertyNames());
		assertEquals(frKeys, enKeys, "FR/EN parity");
		assertTrue(frKeys.size() >= 130, "hub bundle holds the full perimeter, got " + frKeys.size());
		for (String key : frKeys) {
			assertFalse(fr.getProperty(key).isBlank(), "fr blank " + key);
			assertFalse(en.getProperty(key).isBlank(), "en blank " + key);
		}
	}

	/** The lib key contract stays covered by both hub bundles (adoption gate). */
	@Test
	void libRequiredKeysArePresentInBothBundles() throws Exception {
		Properties fr = bundle(HubSettings.Language.FR);
		Properties en = bundle(HubSettings.Language.EN);
		assertEquals(23, Texts.requiredKeys().size());
		for (String key : Texts.requiredKeys()) {
			assertTrue(fr.containsKey(key), "fr lacks lib key " + key);
			assertTrue(en.containsKey(key), "en lacks lib key " + key);
		}
	}

	/** Every template parses as MiniMessage and resolves (no orphan, no broken tag). */
	@Test
	void everyTemplateParsesAndResolves() throws Exception {
		for (HubSettings.Language lang : HubSettings.Language.values()) {
			Properties props = bundle(lang);
			for (String key : new TreeSet<>(props.stringPropertyNames())) {
				String filled = props.getProperty(key).replaceAll("\\{\\d+\\}", "x");
				assertDoesNotThrow(() -> Messages.mini(filled), lang + " unparsable " + key);
				assertFalse(Messages.raw(lang, key).startsWith("<red>missing text"),
					lang + " missing " + key);
			}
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
