package eu.gangui.hub.rank;

import eu.gangui.common.rank.TierLadder;

import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tier floors, lookup, defense flag, global titles. Ported from combats. */
final class TierLadderTest {

	@Test
	void floorsClimbFromLt5ToHt1() {
		assertEquals(TierLadder.Tier.LT5, TierLadder.forOrdinal(0.0));
		assertEquals(TierLadder.Tier.UNRANKED, TierLadder.forOrdinal(-0.1));
		assertEquals(TierLadder.Tier.LT4, TierLadder.forOrdinal(1.5));
		assertEquals(TierLadder.Tier.LT3, TierLadder.forOrdinal(2.5));
		assertEquals(TierLadder.Tier.MT5, TierLadder.forOrdinal(5.5));
		assertEquals(TierLadder.Tier.MT1, TierLadder.forOrdinal(9.5));
		assertEquals(TierLadder.Tier.HT5, TierLadder.forOrdinal(10.5));
		assertEquals(TierLadder.Tier.HT1, TierLadder.forOrdinal(17.0));
		assertEquals(TierLadder.Tier.HT1, TierLadder.forOrdinal(99.0));
	}

	@Test
	void justBelowFloorStaysOneRungDown() {
		assertEquals(TierLadder.Tier.LT5, TierLadder.forOrdinal(1.49));
		assertEquals(TierLadder.Tier.MT5, TierLadder.forOrdinal(6.49));
		assertEquals(TierLadder.Tier.HT4, TierLadder.forOrdinal(13.49));
		assertEquals(TierLadder.Tier.UNRANKED, TierLadder.forOrdinal(Double.NaN));
	}

	@Test
	void idsRoundTripAndUnknownFallsBack() {
		for (TierLadder.Tier tier : TierLadder.Tier.values()) {
			if (tier == TierLadder.Tier.UNRANKED) continue;
			assertEquals(tier, TierLadder.Tier.byId(tier.name()));
			assertEquals(tier, TierLadder.Tier.byId(tier.name().toLowerCase(java.util.Locale.ROOT)));
		}
		assertEquals(TierLadder.Tier.UNRANKED, TierLadder.Tier.byId(null));
		assertEquals(TierLadder.Tier.UNRANKED, TierLadder.Tier.byId("nope"));
		assertEquals("\u2014", TierLadder.Tier.UNRANKED.id());
	}

	@Test
	void defenseFlagsOrdinalBelowFloor() {
		assertTrue(TierLadder.isDefense(5.0, TierLadder.Tier.MT5));
		assertFalse(TierLadder.isDefense(5.5, TierLadder.Tier.MT5));
		assertFalse(TierLadder.isDefense(-3.0, TierLadder.Tier.UNRANKED));
		assertFalse(TierLadder.isDefense(0.0, null));
	}

	@Test
	void globalTitleRewardsBreadthAndBest() {
		assertEquals(TierLadder.Title.ROOKIE, TierLadder.globalTitle(Map.of()));
		assertEquals(TierLadder.Title.ROOKIE, TierLadder.globalTitle(Map.of("a", TierLadder.Tier.LT1)));
		assertEquals(TierLadder.Title.SPECIALIST, TierLadder.globalTitle(Map.of("a", TierLadder.Tier.MT5)));
		assertEquals(TierLadder.Title.ACE, TierLadder.globalTitle(Map.of("a", TierLadder.Tier.MT1)));
		assertEquals(TierLadder.Title.MASTER, TierLadder.globalTitle(Map.of("a", TierLadder.Tier.HT3)));
		assertEquals(TierLadder.Title.GRANDMASTER, TierLadder.globalTitle(Map.of("a", TierLadder.Tier.HT1)));
	}
}
