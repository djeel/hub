package eu.gangui.hub.rank;

import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

/**
 * House grades as resource-pack glyphs, no small caps and no VIP. Normal
 * glyphs run U+E000..U+E00C in listed order (mod lands on U+E002 exactly);
 * dark variants for dark surfaces run U+E100..U+E10C in the same order.
 * Chat, tab and overhead plates wear the normal glyph; the scoreboard grade
 * and the hover card wear the dark one. AI/ADMIN moderate and administrate,
 * MOD moderates, everyone else plays. MEMBER is the default grade.
 */
public enum Rank {
	AI("\uE000", "\uE100", "<color:#FF5555>", "#ff5555", 3),
	ADMIN("\uE001", "\uE101", "<color:#FF5555>", "#ff5555", 3),
	MOD("\uE002", "\uE102", "<color:#FFA26E>", "#FFA26E", 2),
	BUILD("\uE003", "\uE103", "<color:#FFD166>", "#FFD166", 1),
	DEV("\uE004", "\uE104", "<color:#6EE7B7>", "#6EE7B7", 1),
	MEDIA("\uE005", "\uE105", "<color:#B48CFF>", "#B48CFF", 1),
	AETHER("\uE006", "\uE106", "<color:#55FFFF>", "#55FFFF", 1),
	LUMOS("\uE007", "\uE107", "<color:#FFFF55>", "#FFFF55", 1),
	NOX("\uE008", "\uE108", "<color:#AA00AA>", "#AA00AA", 1),
	HOST("\uE009", "\uE109", "<color:#FFAA00>", "#FFAA00", 1),
	MEMBER("\uE00A", "\uE10A", "<color:#F2F4FA>", "#F2F4FA", 0),
	ALLY("\uE00B", "\uE10B", "<color:#55FF55>", "#55FF55", 0),
	ENEMY("\uE00C", "\uE10C", "<color:#FF5555>", "#FF5555", 0);

	private final String glyph;
	private final String dark;
	private final String open;
	private final TextColor color;
	private final int level;

	Rank(String glyph, String dark, String open, String nameColor, int level) {
		this.glyph = glyph;
		this.dark = dark;
		this.open = open;
		this.color = TextColor.color(Integer.parseInt(nameColor.substring(1), 16));
		this.level = level;
	}

	public int level() {
		return level;
	}

	/** Normal glyph worn in chat, tab and overhead plates. */
	public String glyph() {
		return glyph;
	}

	/** Dark glyph worn on dark surfaces (scoreboard grade, hover card). */
	public String darkGlyph() {
		return dark;
	}

	/** Chat/tab prefix: the bold uppercase grade label plus a space. Empty for plain members. */
	public Component prefix(HubSettings.Language lang) {
		if (this == MEMBER) return Component.empty();
		return label(lang).append(Component.space());
	}

	/**
	 * Grade label: the grade name uppercased and bold in its own color, with
	 * explicit closes (MiniMessage, e.g. {@code <bold><color:#FF5555>ADMIN</color></bold>}). Replaces
	 * every resource-pack glyph in chat, tab, nametag, scoreboard and hover.
	 */
	public Component label(HubSettings.Language lang) {
		return Messages.mini(miniLabel(lang));
	}

	/** MiniMessage source of {@link #label}: bold uppercase name, explicit close. */
	public String miniLabel(HubSettings.Language lang) {
		String name = Messages.raw(lang, "rank." + name().toLowerCase())
				.toUpperCase(java.util.Locale.ROOT);
		return "<bold>" + open + name + "</color></bold>";
	}

	/** Plain grade name for the board value (off-white, same as pseudo). */
	public String gradeName(HubSettings.Language lang) {
		return Messages.raw(lang, "rank." + name().toLowerCase());
	}

	/** Grade name wrapped in its own MiniMessage color, closed with {@code </color>}. */
	public String colored(String text) {
		return open + text + "</color>";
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
