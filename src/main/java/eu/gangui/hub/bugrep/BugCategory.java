package eu.gangui.hub.bugrep;

import net.minestom.server.item.Material;

/**
 * Report kind behind {@code /bug}: bug, exploit, map issue or idea.
 * Each kind owns its GitHub title prefix, its lang suffix and its
 * type-GUI icon. Pure data, no server needed.
 */
public enum BugCategory {
	BUG("BUG", "bug", Material.REDSTONE_BLOCK),
	EXPLOIT("EXPLOIT", "exploit", Material.TNT),
	MAP("MAP", "map", Material.MAP),
	IDEA("IDEA", "idea", Material.WRITABLE_BOOK);

	private final String prefix;
	private final String langKey;
	private final Material icon;

	BugCategory(String prefix, String langKey, Material icon) {
		this.prefix = prefix;
		this.langKey = langKey;
		this.icon = icon;
	}

	/** GitHub title prefix, e.g. {@code BUG} in {@code [BUG] ...}. */
	public String prefix() {
		return prefix;
	}

	/** Lang suffix used by {@code bug.type.<suffix>.name/lore}. */
	public String langKey() {
		return langKey;
	}

	/** Type-GUI button icon. */
	public Material icon() {
		return icon;
	}
}
