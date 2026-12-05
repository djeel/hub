package eu.gangui.hub.ui;

import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

/**
 * Ember charter art direction, shared with Hunger Games: ember primary on
 * near-black surfaces, slate labels with a dim dot separator, off-white values.
 */
public final class Theme {

	/** Ember-500 primary (message-style palette). */
	public static final TextColor PRIMARY = TextColor.color(0xFC8B4F);

	/** Ember-400 accent for headers. */
	public static final TextColor ACCENT = TextColor.color(0xFFA26E);

	private Theme() {
	}

	/** Bold ember header: scoreboard and tablist titles. */
	public static Component title(String text) {
		return Component.text(text, PRIMARY, TextDecoration.BOLD);
	}

	/** Slate label, dot separator, off-white value. */
	public static Component stat(String label, String value) {
		return Component.text(label, TextColor.color(0xA6AEC2))
			.append(Component.text(" • ", TextColor.color(0x6D7488)))
			.append(Component.text(value, TextColor.color(0xF2F4FA)));
	}

	/** Gray address line for the player list footer. */
	public static Component tabFooter(String address) {
		return Component.text(address, TextColor.color(0xA6AEC2));
	}

	/** MCPvP-Tab header: network name plus live online count. */
	public static Component tabHeader(HubSettings.Language lang, int online) {
		return Messages.get(lang, "tab.header", Messages.get(lang, "tab.online", online));
	}

	/** Player list footer from the lang bundle (house address). */
	public static Component tabFooter(HubSettings.Language lang) {
		return Messages.get(lang, "tab.footer");
	}
}
