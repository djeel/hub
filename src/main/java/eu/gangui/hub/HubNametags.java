package eu.gangui.hub;

import eu.gangui.common.rank.Rank;
import eu.gangui.common.rank.TierLadder;
import eu.gangui.common.rank.TierTag;
import eu.gangui.common.teams.ExactNametags;
import eu.gangui.common.teams.NametagTeams;
import eu.gangui.common.teams.TeamColors;
import eu.gangui.hub.text.HubTexts;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;

/**
 * Grade plates, exact by default, legacy fallback behind a toggle.
 *
 * <p>Scoreboard teams only speak the sixteen legacy colors, so a team entry
 * can never wear MOD orange ({@code #FFA26E}) on the pseudo itself. Exact
 * mode keeps the team (tab list, chat completion) but hides its vanilla
 * plate ({@code nametagVisibility NEVER}) and mounts one packet-backed
 * {@code TEXT_DISPLAY} passenger per player carrying the full
 * {@code prefix + pseudo + suffix} line in exact colors. The client follows
 * the mount, with a small upward display translation; per-tick refresh only
 * recovers lifecycle changes, not ordinary movement. Quit/disconnect removes it.
 * With the toggle off the team plate renders again in nearest-legacy colors
 * and no display spawns.
 *
 * <p>Exact for every grade, MEMBER included: member off-white
 * ({@code #F2F4FA}) is not legacy white either, and mixing modes would split
 * sneak and distance behavior across grades. One display entity per player
 * is negligible next to a lobby.
 */
final class HubNametags {

	/** Live switch, no restart of the service needed to flip it in code. */
	private static volatile boolean exact =
		Boolean.parseBoolean(System.getProperty("gangui.exact-plates", "true"));

	private static volatile NametagTeams NAMETAGS;
	private static volatile ExactNametags PLATES;

	private HubNametags() {
	}

	/** Server teams, lazily bound. Tests swap a scratch instance via {@link #bind}. */
	static NametagTeams nametags() {
		NametagTeams current = NAMETAGS;
		if (current == null) {
			current = new NametagTeams(MinecraftServer.getTeamManager());
			NAMETAGS = current;
		}
		return current;
	}

	/** Exact plates. Tests swap a scratch instance via {@link #bindPlates}. */
	static ExactNametags plates() {
		ExactNametags current = PLATES;
		if (current == null) {
			current = new ExactNametags();
			PLATES = current;
		}
		return current;
	}

	/** Test seam: bind a scratch instance, unbind with {@code bind(null)}. */
	static void bind(NametagTeams teams) {
		NAMETAGS = teams;
	}

	/** Test seam for the mounted plates, unbind with {@code bindPlates(null)}. */
	static void bindPlates(ExactNametags plates) {
		PLATES = plates;
	}

	/** Exact mode on. Default true, overridable with {@code -Dgangui.exact-plates=false}. */
	static boolean isExact() {
		return exact;
	}

	/** Flips the exact mode live; the next {@link #apply} converges every plate. */
	static void setExact(boolean enabled) {
		exact = enabled;
	}

	/** Team key for a grade, shared by every backend adopting teams. */
	static String teamKey(Rank rank, TierLadder.Tier tier) {
		return NametagTeams.teamName(rank.name(), tier == null ? "UNRANKED" : tier.name());
	}

	/**
	 * Tier suffix: a leading space plus the bracket tag, empty when unranked.
	 * The hub has no skill backend so this stays empty; kept for parity with
	 * the shared consumer shape.
	 */
	static Component tierSuffix(TierLadder.Tier tier) {
		if (tier == null || tier == TierLadder.Tier.UNRANKED) return Component.empty();
		return Component.space().append(TierTag.tag(tier));
	}

	/** Full plate line: grade prefix, pseudo in the grade color, tier suffix. */
	static Component plateLine(Player player, Rank rank, TierLadder.Tier tier) {
		Component prefix = rank.prefix(HubTexts.INSTANCE, HubTexts.lang(HubWelcome.langOf(player)));
		Component pseudo = Component.text(player.getUsername(), rank.nameColor()).decoration(TextDecoration.BOLD, false);
		return ExactNametags.line(prefix, pseudo, tierSuffix(tier));
	}

	/** (Re)assigns a player: call on join, grade change, language switch and respawn visuals. */
	static void apply(Player player) {
		Rank rank = HubWelcome.rankOf(player);
		TierLadder.Tier tier = HubWelcome.tierOf(player);
		Component prefix = rank.prefix(HubTexts.INSTANCE, HubTexts.lang(HubWelcome.langOf(player)));
		String team = teamKey(rank, tier);
		Component suffix = tierSuffix(tier);
		if (exact) {
			nametags().assign(player, team, prefix, suffix, TeamColors.nearest(rank.nameColor()));
			nametags().conceal(team);
			plates().attach(player, plateLine(player, rank, tier));
		} else {
			plates().detach(player);
			nametags().assign(player, team, prefix, suffix, TeamColors.nearest(rank.nameColor()));
			nametags().reveal(team);
		}
	}

	/**
	 * Per-tick guard: re-creates a missing plate after respawn or removal;
	 * otherwise recovers instance/mount changes without teleporting the plate
	 * on ordinary movement or changing its translation for sneak.
	 */
	static void tick(Player player) {
		if (!exact) return;
		if (!plates().isAttached(player)) {
			if (player.getInstance() == null) return;
			apply(player);
		} else {
			plates().refresh(player);
		}
	}

	/** Join: replay existing plates to the newcomer, then publish theirs. */
	static void join(Player player) {
		nametags().sync(player);
		apply(player);
	}

	/** Quit: drop the team member and remove the display so nothing lingers. */
	static void quit(Player player) {
		nametags().remove(player);
		plates().detach(player);
	}
}
