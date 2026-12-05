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
 * player-facing stays hardcoded in the hub code. LangSync hot-swaps the
 * live bundles from GitHub: keys missing remotely keep their embedded
 * value, so a partial file can never blank a line.
 */
public final class Messages {

	private static final MiniMessage MM = MiniMessage.miniMessage();
	private static final Map<HubSettings.Language, Properties> BUNDLES =
		new EnumMap<>(HubSettings.Language.class);
	/** Embedded bundles as shipped in the jar: fallback when remote sync fails. */
	private static final Map<HubSettings.Language, Properties> EMBEDDED =
		new EnumMap<>(HubSettings.Language.class);

	static {
		for (HubSettings.Language lang : HubSettings.Language.values()) load(lang);
		for (HubSettings.Language lang : HubSettings.Language.values()) {
			Properties copy = new Properties();
			copy.putAll(BUNDLES.get(lang));
			EMBEDDED.put(lang, copy);
		}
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

	/** Raw template with {0}, {1}… filled, for plain-string slots. */
	public static String raw(HubSettings.Language lang, String key, Object... args) {
		String filled = template(lang, key);
		for (int i = 0; i < args.length; i++) {
			filled = filled.replace("{" + i + "}", MM.escapeTags(String.valueOf(args[i])));
		}
		return filled;
	}

	/** Renders an already-formatted MiniMessage string (scoreboard lines, team tags). */
	public static Component mini(String template) {
		return MM.deserialize(template).decoration(TextDecoration.ITALIC, false);
	}

	/**
	 * Hot-swaps the live bundles with freshly fetched ones. Overlay
	 * semantics: keys missing remotely keep their embedded value, so a
	 * partial file can never blank a line. Logs one line per reload.
	 */
	public static synchronized void applyOverrides(Map<HubSettings.Language, Properties> fresh) {
		for (HubSettings.Language lang : HubSettings.Language.values()) {
			Properties next = new Properties();
			next.putAll(EMBEDDED.get(lang));
			Properties delta = fresh.get(lang);
			if (delta != null) next.putAll(delta);
			BUNDLES.put(lang, next);
		}
		System.out.println("[LANG] reloaded fr=" + BUNDLES.get(HubSettings.Language.FR).size()
			+ " en=" + BUNDLES.get(HubSettings.Language.EN).size());
	}

	/** Restores the embedded bundles (tests, fallback path). */
	public static synchronized void resetToEmbedded() {
		for (HubSettings.Language lang : HubSettings.Language.values()) {
			Properties copy = new Properties();
			copy.putAll(EMBEDDED.get(lang));
			BUNDLES.put(lang, copy);
		}
	}

	/** Live key count for one language (reload log, /lang status). */
	public static synchronized int keyCount(HubSettings.Language lang) {
		return BUNDLES.get(lang).size();
	}

	private static synchronized String template(HubSettings.Language lang, String key) {
		String value = BUNDLES.get(lang).getProperty(key);
		if (value == null && lang != HubSettings.Language.EN) {
			value = BUNDLES.get(HubSettings.Language.EN).getProperty(key);
		}
		if (value == null) return "<red>missing text: " + key;
		return value;
	}
}
