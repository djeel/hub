package eu.gangui.hub.bugrep;

import net.minestom.server.item.Material;

/**
 * Report perimeter behind {@code /bug}: one scope per network repo,
 * except {@code NETWORK} (transverse reports) which falls back to
 * {@code djeel/combats} with the {@code network} label. The scope drives
 * the target repo, the title tag and the extra label. The unset default
 * is the current backend via {@code BUGREP_SCOPE} (hub when unset).
 * Pure data, no server needed.
 */
public enum BugScope {
	COMBATS("djeel/combats", "combats", "COMBATS", "combats", Material.IRON_SWORD, true),
	HUB("djeel/hub", "hub", "HUB", "hub", Material.ENDER_PEARL, true),
	HUNGER_GAMES("djeel/hunger-games", "hunger-games", "HUNGER-GAMES", "hunger_games", Material.BOW, true),
	NETWORK("djeel/combats", "network", "NETWORK", "network", Material.COMPASS, false),
	RUSH("djeel/rush", "rush", "RUSH", "rush", Material.TNT, true),
	WEBSITE("djeel/Website", "website", "WEB", "website", Material.BOOK, false),
	API("djeel/API", "api", "API", "api", Material.CLOCK, false);

	private final String repo;
	private final String label;
	private final String tag;
	private final String langKey;
	private final Material icon;
	private final boolean game;

	BugScope(String repo, String label, String tag, String langKey, Material icon, boolean game) {
		this.repo = repo;
		this.label = label;
		this.tag = tag;
		this.langKey = langKey;
		this.icon = icon;
		this.game = game;
	}

	/** Target GitHub repository, e.g. {@code djeel/hub}. */
	public String repo() {
		return repo;
	}

	/** GitHub label slug for the perimeter. */
	public String label() {
		return label;
	}

	/** Title tag, e.g. {@code HUB} in {@code [BUG-HUB] ...}. */
	public String tag() {
		return tag;
	}

	/** Lang suffix used by {@code bug.scope.<suffix>.name/lore}. */
	public String langKey() {
		return langKey;
	}

	/** Scope-GUI button icon. */
	public Material icon() {
		return icon;
	}

	/** True when kit/map/mode context applies (game backends). */
	public boolean game() {
		return game;
	}

	/**
	 * Current backend scope from {@code BUGREP_SCOPE} (slug or full repo,
	 * case-insensitive), hub when unset or unknown.
	 */
	public static BugScope defaultScope() {
		BugScope found = fromSlug(System.getenv("BUGREP_SCOPE"));
		return found == null ? HUB : found;
	}

	/** Scope by slug or full repo, null when blank or unknown. */
	public static BugScope fromSlug(String raw) {
		if (raw == null || raw.isBlank()) return null;
		String slug = raw.trim().toLowerCase();
		int slash = slug.lastIndexOf('/');
		if (slash >= 0) slug = slug.substring(slash + 1);
		for (BugScope scope : values()) {
			if (scope.label.equals(slug)) return scope;
		}
		return null;
	}
}
