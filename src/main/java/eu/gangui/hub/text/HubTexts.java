package eu.gangui.hub.text;

import eu.gangui.common.text.Lang;
import eu.gangui.common.text.Texts;
import eu.gangui.hub.settings.HubSettings;
import net.kyori.adventure.text.Component;

/**
 * Hub {@link Texts} bridge over the house {@link Messages} bundles.
 * Bundles stay backend-owned (hot-reload, wording); the lib only reads
 * through this instance. Language rule network-wide: FR first, else EN.
 */
public final class HubTexts implements Texts {

	/** Shared bridge instance for call sites. */
	public static final HubTexts INSTANCE = new HubTexts();

	private HubTexts() {
	}

	/** Hub language to lib language: EN stays EN, anything else reads FR. */
	public static Lang lang(HubSettings.Language lang) {
		return lang == HubSettings.Language.EN ? Lang.EN : Lang.FR;
	}

	/** Lib language back to hub language for viewer-keyed broadcasts. */
	public static HubSettings.Language hub(Lang lang) {
		return lang == Lang.EN ? HubSettings.Language.EN : HubSettings.Language.FR;
	}

	@Override
	public String raw(Lang lang, String key) {
		return Messages.raw(hub(lang), key);
	}

	@Override
	public Component get(Lang lang, String key, Object... args) {
		return Messages.get(hub(lang), key, args);
	}

	@Override
	public Component mini(String template) {
		return Messages.mini(template);
	}
}
