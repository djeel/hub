package eu.gangui.hub.text;

import eu.gangui.hub.settings.HubSettings;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;

/**
 * Hub texts in the house style, French and English. Templates live in
 * {@code /lang/*.properties} with {@code {0}} placeholders; nothing
 * player-facing stays hardcoded in the hub code.
 */
public final class Messages {

	private static final MiniMessage MM = MiniMessage.miniMessage();
	private static final Map<HubSettings.Language, Properties> BUNDLES =
		new EnumMap<>(HubSettings.Language.class);

	static {
		for (HubSettings.Language lang : HubSettings.Language.values()) load(lang);
	}

	private Messages() {
	}

	private static void load(HubSettings.Language lang) {
		Properties props = new Properties();
		String path = "/lang/" + lang.code() + ".properties";
		try (InputStream in = Messages.class.getResourceAsStream(path)) {
			if (in == null) throw new IOException("missing bundle " + path);
			props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new IllegalStateException("Cannot load " + path, e);
		}
		BUNDLES.put(lang, props);
	}

	/** Template with {@code {0}} placeholders filled from plain values or components. */
	public static Component get(HubSettings.Language lang, String key, Object... args) {
		String template = template(lang, key);
		for (int i = 0; i < args.length; i++) {
			Object arg = args[i];
			String insert = arg instanceof Component comp
				? MM.serialize(comp)
				: MM.escapeTags(String.valueOf(arg));
			template = template.replace("{" + i + "}", insert);
		}
		return MM.deserialize(template).decoration(TextDecoration.ITALIC, false);
	}

	/** Raw template, for prefixes and preformatted assembly. */
	public static String raw(HubSettings.Language lang, String key) {
		return template(lang, key);
	}

	private static String template(HubSettings.Language lang, String key) {
		String value = BUNDLES.get(lang).getProperty(key);
		if (value == null && lang != HubSettings.Language.EN) {
			value = BUNDLES.get(HubSettings.Language.EN).getProperty(key);
		}
		if (value == null) return "<red>missing text: " + key;
		return value;
	}
}
