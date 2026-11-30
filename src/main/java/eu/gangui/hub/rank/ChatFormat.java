package eu.gangui.hub.rank;

import eu.gangui.hub.settings.HubSettings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

/** Chat line and display name with a rank prefix. Pure, unit-testable. */
public final class ChatFormat {

	private ChatFormat() {
	}

	public static Component line(Rank rank, HubSettings.Language lang, String username, String message) {
		return rank.prefix(lang)
			.append(Component.text(username, rank.nameColor()))
			.append(Component.text(" \u2022 ", TextColor.color(0x6D7488)))
			.append(Component.text(message, NamedTextColor.WHITE));
	}

	public static Component displayName(Rank rank, HubSettings.Language lang, String username) {
		return rank.prefix(lang).append(Component.text(username, rank.nameColor()));
	}
}
