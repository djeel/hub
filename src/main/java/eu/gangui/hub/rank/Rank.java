package eu.gangui.hub.rank;

import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;

/**
 * LuckPerms-style ranks, native to Minestom (no Bukkit API here).
 * ADMIN runs the hub, MOD keeps order, VIP stands out, PLAYER is default.
 * Name and chat color follow the house format: the pseudo wears the grade.
 */
public enum Rank {
	ADMIN("<red>", "#ff5555", 3),
	MOD("<#FFA26E>", "#FFA26E", 2),
	VIP("<gold>", "#ffb300", 1),
	PLAYER("", "#F2F4FA", 0);

	private final String open;
	private final TextColor color;
	private final int level;

	Rank(String open, String nameColor, int level) {
		this.open = open;
		this.color = TextColor.color(Integer.parseInt(nameColor.substring(1), 16));
		this.level = level;
	}

	public int level() {
		return level;
	}

	private String label(HubSettings.Language lang) {
		return Messages.raw(lang, "rank." + name().toLowerCase());
	}

	/** Plain grade name for the board value (off-white, same as pseudo). */
	public String gradeName(HubSettings.Language lang) {
		return label(lang);
	}

	/** Chat/tab prefix in the viewer's language. Empty for plain players. No bold, ever. */
	public Component prefix(HubSettings.Language lang) {
		if (this == PLAYER) return Component.empty();
		return MiniMessage.miniMessage().deserialize(open + label(lang) + " ");
	}

	/** The pseudo wears the grade: name color from the house format. */
	public TextColor nameColor() {
		return color;
	}

	public boolean canModerate() {
		return level >= MOD.level;
	}

	public boolean canAdministrate() {
		return level >= ADMIN.level;
	}

	public static Rank byName(String name) {
		if (name == null) return null;
		for (Rank rank : values()) {
			if (rank.name().equalsIgnoreCase(name)) return rank;
		}
		return null;
	}
}
