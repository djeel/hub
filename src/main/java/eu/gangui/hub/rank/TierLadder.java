package eu.gangui.hub.rank;

import java.util.Collection;
import java.util.Map;

/**
 * MCPvP-style kit tiers over the local OpenSkill ordinal scale.
 *
 * <p>Tiers run LT5 (lowest) to HT1 (highest): five Low, five Mid, five High,
 * plus UNRANKED below zero. Thresholds are constants (not games.yml): they
 * are part of the competitive identity and must move in lockstep with the
 * tests, not with a live-reloaded map config.
 *
 * <p>Scale note (OpenSkill DEFAULT: mu 25, sigma 25/3, ordinal = mu - 3 sigma,
 * fresh ordains at 0.0): one early win pays about +2 to +3 ordinal points
 * (27.6/8.07 gives 3.4), five straight wins reach about 11.7, and a settled
 * account (sigma under 5) moves about +1 per win. Realistic ordinals span
 * roughly -5 to +20, so LT5 opens at 0.0, Mid starts at 5.5 (a short streak),
 * High at 10.5 (sustained winning plus calibration), and HT1 at 17.0 (elite,
 * needs mu ~30+ with sigma ~4).
 *
 * <p>Defense: a tier is sticky. When the current ordinal drops below the
 * tier floor, the next ranked match is flagged defense: a win keeps the tier
 * (defense continues until the ordinal climbs back over the floor), a loss
 * demotes to the natural tier of the new ordinal. Peak never decreases.
 *
 * <p>Hub note: the hub ships no skill backend, so every hub player reads
 * UNRANKED and the tier tag stays hidden (affichage seul). The ladder lives
 * here so chat, tab and plates share the exact combats thresholds.
 */
public final class TierLadder {

	private TierLadder() {
	}

	/** Kit tier, LT5 lowest through HT1 highest. Rank orders them. */
	public enum Tier {
		UNRANKED(-1, Double.NEGATIVE_INFINITY),
		LT5(0, 0.0),
		LT4(1, 1.5),
		LT3(2, 2.5),
		LT2(3, 3.5),
		LT1(4, 4.5),
		MT5(5, 5.5),
		MT4(6, 6.5),
		MT3(7, 7.5),
		MT2(8, 8.5),
		MT1(9, 9.5),
		HT5(10, 10.5),
		HT4(11, 12.0),
		HT3(12, 13.5),
		HT2(13, 15.0),
		HT1(14, 17.0);

		private final int rank;
		private final double floor;

		Tier(int rank, double floor) {
			this.rank = rank;
			this.floor = floor;
		}

		/** Order index: higher is better, UNRANKED is -1. */
		public int rank() {
			return rank;
		}

		/** Ordinal needed to hold this tier. */
		public double floor() {
			return floor;
		}

		/** Display id: tier name, em dash when unranked. */
		public String id() {
			return this == UNRANKED ? "\u2014" : name();
		}

		/** Case-insensitive lookup, UNRANKED for null/blank/unknown. */
		public static Tier byId(String id) {
			if (id == null) return UNRANKED;
			String clean = id.trim();
			if (clean.isEmpty() || clean.equals("\u2014") || clean.equalsIgnoreCase("unranked")) return UNRANKED;
			for (Tier tier : values()) {
				if (tier != UNRANKED && tier.name().equalsIgnoreCase(clean)) return tier;
			}
			return UNRANKED;
		}
	}

	/** Natural tier for an ordinal: highest tier whose floor is met. */
	public static Tier forOrdinal(double ordinal) {
		if (Double.isNaN(ordinal)) return Tier.UNRANKED;
		Tier best = Tier.UNRANKED;
		for (Tier tier : Tier.values()) {
			if (tier != Tier.UNRANKED && ordinal >= tier.floor()) best = tier;
		}
		return best;
	}

	/** True when the ordinal sits below its tier floor: next ranked match is defense. */
	public static boolean isDefense(double ordinal, Tier tier) {
		return tier != null && tier != Tier.UNRANKED && ordinal < tier.floor();
	}

	/** Global title across kits, from breadth plus best tier. */
	public enum Title {
		ROOKIE,
		SPECIALIST,
		ACE,
		MASTER,
		GRANDMASTER;

		/** i18n key suffix holder: {@code tier.title.<code>}. */
		public String key() {
			return "tier.title." + name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	/**
	 * Title rule: Grandmaster holds HT1 (or two kits at HT3+), Master holds
	 * HT3+ (or two kits at MT1+), Ace holds MT1+ (or two kits at MT3+),
	 * Specialist holds any Mid tier, else Rookie.
	 */
	public static Title globalTitle(Collection<Tier> tiers) {
		if (tiers == null || tiers.isEmpty()) return Title.ROOKIE;
		int best = Tier.UNRANKED.rank();
		int ht3 = 0;
		int mt1 = 0;
		int mt3 = 0;
		for (Tier tier : tiers) {
			if (tier == null) continue;
			best = Math.max(best, tier.rank());
			if (tier.rank() >= Tier.HT3.rank()) ht3++;
			if (tier.rank() >= Tier.MT1.rank()) mt1++;
			if (tier.rank() >= Tier.MT3.rank()) mt3++;
		}
		if (best >= Tier.HT1.rank() || ht3 >= 2) return Title.GRANDMASTER;
		if (best >= Tier.HT3.rank() || mt1 >= 2) return Title.MASTER;
		if (best >= Tier.MT1.rank() || mt3 >= 2) return Title.ACE;
		if (best >= Tier.MT5.rank()) return Title.SPECIALIST;
		return Title.ROOKIE;
	}

	/** Map overload (per-kit tiers), null-safe. */
	public static Title globalTitle(Map<String, Tier> byKit) {
		if (byKit == null || byKit.isEmpty()) return Title.ROOKIE;
		return globalTitle(byKit.values());
	}
}
