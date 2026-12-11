package eu.gangui.hub.rank;

import eu.gangui.common.rank.Rank;
import eu.gangui.common.rank.RankStore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Owner rule, safe no-owner default, legacy VIP/PLAYER migration, persistence. */
final class RankStoreTest {

	@Test
	void firstJoinDoesNotClaimAdminWithoutOwner(@TempDir Path tmp) {
		Path file = tmp.resolve("ranks.json");
		RankStore store = new RankStore(file, "");
		UUID uuid = UUID.randomUUID();
		assertEquals(Rank.MEMBER, store.rankOf(uuid, "Alex"));
		assertEquals(Rank.MEMBER, store.rankOf(uuid, "Alex"));
		assertEquals(Rank.MEMBER, store.rankOf(UUID.randomUUID(), "Sam"));
		assertFalse(Files.exists(file), "first join must not create an ADMIN rank");
	}

	@Test
	void configuredOwnerIsAlwaysAdmin(@TempDir Path tmp) {
		RankStore store = new RankStore(tmp.resolve("ranks.json"), "Alex");
		assertEquals(Rank.ADMIN, store.rankOf(UUID.randomUUID(), "alex"));
		assertEquals(Rank.ADMIN, store.rankOf(UUID.randomUUID(), "ALEX"));
		assertEquals(Rank.MEMBER, store.rankOf(UUID.randomUUID(), "Sam"));
	}

	@Test
	void legacyVipAndPlayerMigrateToMember(@TempDir Path tmp) throws Exception {
		UUID vip = UUID.randomUUID();
		UUID player = UUID.randomUUID();
		UUID mod = UUID.randomUUID();
		Path file = tmp.resolve("ranks.json");
		Files.writeString(file, "{\"" + vip + "\":\"VIP\",\"" + player + "\":\"PLAYER\",\"" + mod + "\":\"MOD\"}",
			StandardCharsets.UTF_8);
		RankStore store = new RankStore(file, "owner");
		assertEquals(Rank.MEMBER, store.rankOf(vip, "Vip"));
		assertEquals(Rank.MEMBER, store.rankOf(player, "Player"));
		assertEquals(Rank.MOD, store.rankOf(mod, "Mod"));
	}

	@Test
	void setRankPersistsAcrossReloads(@TempDir Path tmp) {
		Path file = tmp.resolve("ranks.json");
		RankStore store = new RankStore(file, "owner");
		UUID uuid = UUID.randomUUID();
		store.setRank(uuid, Rank.HOST);
		assertEquals(Rank.HOST, new RankStore(file, "owner").rankOf(uuid, "Sam"));
	}

	@Test
	void unknownStoredNamesAreSkipped(@TempDir Path tmp) throws Exception {
		Path file = tmp.resolve("ranks.json");
		Files.writeString(file, "{\"" + UUID.randomUUID() + "\":\"NOPE\"}", StandardCharsets.UTF_8);
		RankStore store = new RankStore(file, "owner");
		assertEquals(Rank.MEMBER, store.rankOf(UUID.randomUUID(), "Sam"));
	}
}
