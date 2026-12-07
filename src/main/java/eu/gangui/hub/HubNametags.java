package eu.gangui.hub;

import eu.gangui.common.rank.Rank;
import eu.gangui.common.rank.TierLadder;
import eu.gangui.common.rank.TierTag;
import eu.gangui.common.teams.NametagTeams;
import eu.gangui.common.teams.TeamColors;
import eu.gangui.hub.text.HubTexts;
import net.kyori.adventure.text.Component;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;

/**
 * Grade plates over scoreboard teams, thin consumer of {@code eu.gangui.common:teams}.
 *
 * <p>One team per grade (the hub ships no skill backend, so the tier stays
 * {@code UNRANKED} and the suffix is empty): prefix is the rank prefix, color
 * the nearest legacy name color. {@code setDisplayName} is kept for the
 * tab-list line itself (hover card, click); the old metadata plate
 * ({@code DATA_CUSTOM_NAME}) is gone because {@code PLAYER} entities ignore
 * it client-side.
 */
final class HubNametags {

	private static volatile NametagTeams NAMETAGS;

	private HubNametags() {
	}

	/** Server teams, lazily bound. Tests swap a fresh instance via {@link #bind}. */
	static NametagTeams nametags() {
		NametagTeams current = NAMETAGS;
		if (current == null) {
			current = new NametagTeams(MinecraftServer.getTeamManager());
			NAMETAGS = current;
		}
		return current;
	}

	/** Test seam: bind a scratch instance, unbind with {@code bind(null)}. */
	static void bind(NametagTeams teams) {
		NAMETAGS = teams;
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

	/** (Re)assigns a player: call on join, grade change and language switch. */
	static void apply(Player player) {
		Rank rank = HubWelcome.rankOf(player);
		TierLadder.Tier tier = HubWelcome.tierOf(player);
		Component prefix = rank.prefix(HubTexts.INSTANCE, HubTexts.lang(HubWelcome.langOf(player)));
		nametags().assign(player, teamKey(rank, tier), prefix, tierSuffix(tier),
			TeamColors.nearest(rank.nameColor()));
	}

	/** Join: replay existing plates to the newcomer, then publish theirs. */
	static void join(Player player) {
		nametags().sync(player);
		apply(player);
	}

	/** Quit: drop the member so a reconnect never lingers in a stale team. */
	static void quit(Player player) {
		nametags().remove(player);
	}
}
