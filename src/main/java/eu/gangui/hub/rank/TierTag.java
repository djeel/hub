package eu.gangui.hub.rank;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

/**
 * Kit-tier tag worn in front of the pseudo: {@code [HT2]} in the tier
 * color, nothing when unranked. Same tag in the tablist, overhead and
 * chat so a tier reads identically everywhere. Pure, tested.
 *
 * <p>Hub note: every hub player is UNRANKED (no skill backend), so the
 * tag stays empty here; the mapping is ported so a future skill wiring
 * reads exactly like combats.
 */
public final class TierTag {

	private TierTag() {
	}

	/** Tier color: slate low, gold mid, ember high, red-pink HT1. */
	public static TextColor color(TierLadder.Tier tier) {
		if (tier == null) return TextColor.color(0x6D7488);
		return switch (tier) {
			case UNRANKED -> TextColor.color(0x6D7488);
			case LT5, LT4, LT3, LT2, LT1 -> TextColor.color(0x9AA3B2);
			case MT5, MT4, MT3, MT2, MT1 -> TextColor.color(0xFFB300);
			case HT5, HT4, HT3, HT2 -> TextColor.color(0xFC8B4F);
			case HT1 -> TextColor.color(0xFF265C);
		};
	}

	/** Bracket tag ({@code [HT2]}), empty when unranked. */
	public static Component tag(TierLadder.Tier tier) {
		if (tier == null || tier == TierLadder.Tier.UNRANKED) return Component.empty();
		return Component.text("[" + tier.name() + "]", color(tier)).decoration(TextDecoration.BOLD, false);
	}

	/** Tag plus trailing space, empty when unranked. */
	public static Component prefix(TierLadder.Tier tier) {
		if (tier == null || tier == TierLadder.Tier.UNRANKED) return Component.empty();
		return tag(tier).append(Component.space());
	}
}
