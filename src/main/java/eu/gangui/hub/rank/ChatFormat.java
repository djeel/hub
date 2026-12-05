package eu.gangui.hub.rank;

import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

/** Chat line with rank prefix and kit-tier tag. Pure, tested. */
public final class ChatFormat {

	private ChatFormat() {
	}

	/** Chat line with rank prefix, kit-tier tag, profile hover card and /profile click. */
	public static Component line(Rank rank, TierLadder.Tier tier, HubSettings.Language lang, String username, String message) {
		return rank.prefix(lang)
			.append(TierTag.prefix(tier))
			.append(Component.text(username, rank.nameColor()).decoration(TextDecoration.BOLD, false))
			.append(Component.text(" • ", TextColor.color(0x6D7488)).decoration(TextDecoration.BOLD, false))
			.append(Component.text(message, NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
			.hoverEvent(HoverEvent.showText(profileCard(rank, lang, username)))
			.clickEvent(ClickEvent.runCommand("/profile " + username));
	}

	public static Component line(Rank rank, HubSettings.Language lang, String username, String message) {
		return line(rank, TierLadder.Tier.UNRANKED, lang, username, message);
	}

	/** Hover profile card: dark glyph plus grade in its own color, pseudo, profile hint. */
	public static Component profileCard(Rank rank, HubSettings.Language lang, String username) {
		return Component.text()
			.append(Messages.mini(rank.miniLabel(lang)))
			.append(Component.newline())
			.append(Component.text(username, rank.nameColor()).decoration(TextDecoration.BOLD, false))
			.append(Component.newline())
			.append(Messages.get(lang, "chat.hover.hint"))
			.asComponent();
	}

	/**
	 * Overhead plate: glyph grade, tier and pseudo on ONE line. Vanilla nameplates only
	 * render a single line (a newline is stripped client-side), so the old stacked
	 * plate could never display as two lines.
	 */
	public static Component nametag(Rank rank, TierLadder.Tier tier, HubSettings.Language lang, String username) {
		Component head = rank.prefix(lang);
		boolean bare = head.equals(Component.empty());
		if (tier != null && tier != TierLadder.Tier.UNRANKED) {
			if (!bare) head = head.append(Component.space());
			head = head.append(TierTag.tag(tier));
			bare = false;
		}
		if (!bare) head = head.append(Component.space());
		return head.append(Component.text(username, rank.nameColor()).decoration(TextDecoration.BOLD, false));
	}

	public static Component displayName(Rank rank, TierLadder.Tier tier, HubSettings.Language lang, String username) {
		return rank.prefix(lang)
			.append(TierTag.prefix(tier))
			.append(Component.text(username, rank.nameColor()).decoration(TextDecoration.BOLD, false));
	}

	public static Component displayName(Rank rank, HubSettings.Language lang, String username) {
		return displayName(rank, TierLadder.Tier.UNRANKED, lang, username);
	}

	/** Clickable profile card (hover + /profile click). */
	public static Component card(Rank rank, TierLadder.Tier tier, HubSettings.Language lang, String username) {
		return displayName(rank, tier, lang, username)
			.hoverEvent(HoverEvent.showText(profileCard(rank, lang, username)))
			.clickEvent(ClickEvent.runCommand("/profile " + username));
	}
}
