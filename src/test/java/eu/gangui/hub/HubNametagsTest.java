package eu.gangui.hub;

import java.lang.reflect.Field;
import java.nio.file.Path;

import eu.gangui.common.rank.ChatFormat;
import eu.gangui.common.rank.Rank;
import eu.gangui.common.rank.RankStore;
import eu.gangui.common.rank.TierLadder;
import eu.gangui.common.rank.TierTag;
import eu.gangui.common.teams.NametagTeams;
import eu.gangui.common.teams.TeamColors;
import eu.gangui.hub.text.HubTexts;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket;
import net.minestom.server.network.packet.server.play.EntityPositionAndRotationPacket;
import net.minestom.server.network.packet.server.play.EntityPositionPacket;
import net.minestom.server.network.packet.server.play.EntityPositionSyncPacket;
import net.minestom.server.network.packet.server.play.EntityTeleportPacket;
import net.minestom.server.network.packet.server.play.SetPassengersPacket;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Nametags use scoreboard teams and mounted exact displays by default,
 * with legacy behind a toggle: assign on join, move on grade change, drop on
 * quit, recover mounts on tick without plate teleports. The hub
 * ships no skill backend, so the tier stays UNRANKED and the suffix empty.
 */
@EnvTest
final class HubNametagsTest {

	private static Component expectedPrefix(Rank rank, Player player) {
		return rank.prefix(HubTexts.INSTANCE, HubTexts.lang(HubWelcome.langOf(player)));
	}

	private static Component expectedDisplayName(Rank rank, Player player) {
		return ChatFormat.displayName(rank, TierLadder.Tier.UNRANKED, HubTexts.INSTANCE,
			HubTexts.lang(HubWelcome.langOf(player)), player.getUsername());
	}

	private static RankStore stubRanks(Path dir) throws Exception {
		RankStore store = new RankStore(dir.resolve("ranks.json"), "");
		Field ranks = HubWelcome.class.getDeclaredField("ranks");
		ranks.setAccessible(true);
		ranks.set(null, store);
		return store;
	}

	private static void bindExact() {
		HubNametags.bind(new NametagTeams(MinecraftServer.getTeamManager()));
		HubNametags.bindPlates(new eu.gangui.common.teams.ExactNametags());
		HubNametags.setExact(true);
	}

	private static void clearPlayer(Player player, String... teams) throws Exception {
		HubNametags.plates().detach(player);
		var manager = MinecraftServer.getTeamManager();
		for (String team : teams) {
			var owned = manager.getTeam(team);
			if (owned != null) owned.removeMember(player.getUsername());
			manager.deleteTeam(team);
		}
		HubNametags.bind(null);
		HubNametags.bindPlates(null);
		HubNametags.setExact(true);
		Field ranks = HubWelcome.class.getDeclaredField("ranks");
		ranks.setAccessible(true);
		ranks.set(null, null);
	}

	@Test
	void teamKeyIsSharedAndBounded() {
		assertEquals("nt-mod-unranked", HubNametags.teamKey(Rank.MOD, TierLadder.Tier.UNRANKED));
		assertEquals("nt-member-unranked", HubNametags.teamKey(Rank.MEMBER, TierLadder.Tier.UNRANKED));
		assertEquals("nt-admin-unranked", HubNametags.teamKey(Rank.ADMIN, null));
	}

	@Test
	void tierSuffixStaysEmptyWithoutSkillBackend() {
		assertEquals(Component.empty(), HubNametags.tierSuffix(TierLadder.Tier.UNRANKED));
		assertEquals(Component.empty(), HubNametags.tierSuffix(null));
		assertEquals(Component.space().append(TierTag.tag(TierLadder.Tier.HT2)),
			HubNametags.tierSuffix(TierLadder.Tier.HT2));
	}

	@Test
	void assignPutsPlayerInGradeTeam(Env env, @TempDir Path dir) throws Exception {
		Instance lobby = env.createEmptyInstance();
		RankStore store = stubRanks(dir);
		bindExact();
		Player player = env.createPlayer(lobby, new Pos(0.5, 65.0, 0.5));
		String team = HubNametags.teamKey(Rank.MOD, TierLadder.Tier.UNRANKED);
		try {
			store.setRank(player.getUuid(), Rank.MOD);
			HubWelcome.applyRankVisuals(player);
			var owned = MinecraftServer.getTeamManager().getTeam(team);
			assertTrue(owned.getMembers().contains(player.getUsername()));
			assertEquals(expectedPrefix(Rank.MOD, player), owned.getPrefix());
			assertEquals(Component.empty(), owned.getSuffix());
			assertEquals(TeamColors.nearest(Rank.MOD.nameColor()), owned.getTeamColor());
			assertEquals(expectedDisplayName(Rank.MOD, player), player.getDisplayName());
			String plain = PlainTextComponentSerializer.plainText().serialize(
				owned.getPrefix().append(Component.text(player.getUsername())).append(owned.getSuffix()));
			assertTrue(plain.contains("MOD"));
			assertTrue(plain.contains(player.getUsername()));
		} finally {
			clearPlayer(player, team);
			player.remove();
			env.destroyInstance(lobby);
		}
	}

	@Test
	void rankChangeMovesTeamAndRefreshesStyle(Env env, @TempDir Path dir) throws Exception {
		Instance lobby = env.createEmptyInstance();
		RankStore store = stubRanks(dir);
		bindExact();
		Player player = env.createPlayer(lobby, new Pos(0.5, 65.0, 0.5));
		String mod = HubNametags.teamKey(Rank.MOD, TierLadder.Tier.UNRANKED);
		String admin = HubNametags.teamKey(Rank.ADMIN, TierLadder.Tier.UNRANKED);
		try {
			store.setRank(player.getUuid(), Rank.MOD);
			HubWelcome.applyRankVisuals(player);
			store.setRank(player.getUuid(), Rank.ADMIN);
			HubWelcome.applyRankVisuals(player);
			assertTrue(MinecraftServer.getTeamManager().getTeam(admin).getMembers().contains(player.getUsername()));
			assertFalse(MinecraftServer.getTeamManager().getTeam(mod).getMembers().contains(player.getUsername()));
			assertEquals(expectedPrefix(Rank.ADMIN, player),
				MinecraftServer.getTeamManager().getTeam(admin).getPrefix());
			assertEquals(expectedDisplayName(Rank.ADMIN, player), player.getDisplayName());
			var plate = HubNametags.plates().plateOf(player);
			assertTrue(plate != null);
			plate.editEntityMeta(net.minestom.server.entity.metadata.display.TextDisplayMeta.class,
				meta -> assertEquals(HubNametags.plateLine(player, Rank.ADMIN, TierLadder.Tier.UNRANKED),
					meta.getText()));
		} finally {
			clearPlayer(player, mod, admin);
			player.remove();
			env.destroyInstance(lobby);
		}
	}

	@Test
	void joinAssignsPlate(Env env, @TempDir Path dir) throws Exception {
		Instance lobby = env.createEmptyInstance();
		RankStore store = stubRanks(dir);
		bindExact();
		Player player = env.createPlayer(lobby, new Pos(0.5, 65.0, 0.5));
		String team = HubNametags.teamKey(Rank.MOD, TierLadder.Tier.UNRANKED);
		try {
			store.setRank(player.getUuid(), Rank.MOD);
			HubNametags.join(player);
			assertTrue(MinecraftServer.getTeamManager().getTeam(team).getMembers().contains(player.getUsername()));
		} finally {
			clearPlayer(player, team);
			player.remove();
			env.destroyInstance(lobby);
		}
	}

	@Test
	void quitRemovesMember(Env env, @TempDir Path dir) throws Exception {
		Instance lobby = env.createEmptyInstance();
		RankStore store = stubRanks(dir);
		bindExact();
		Player player = env.createPlayer(lobby, new Pos(0.5, 65.0, 0.5));
		String team = HubNametags.teamKey(Rank.MEMBER, TierLadder.Tier.UNRANKED);
		try {
			store.setRank(player.getUuid(), Rank.MEMBER);
			HubNametags.apply(player);
			assertTrue(MinecraftServer.getTeamManager().getTeam(team).getMembers().contains(player.getUsername()));
			HubNametags.quit(player);
			assertFalse(MinecraftServer.getTeamManager().getTeam(team).getMembers().contains(player.getUsername()));
			assertNull(HubNametags.nametags().teamOf(player.getUsername()));
		} finally {
			clearPlayer(player, team);
			player.remove();
			env.destroyInstance(lobby);
		}
	}

	@Test
	void exactIsDefaultOn(Env env) {
		Instance lobby = env.createEmptyInstance();
		try {
			assertTrue(HubNametags.isExact());
		} finally {
			env.destroyInstance(lobby);
		}
	}

	@Test
	void applyMountsExactPlateAndConcealsTeam(Env env, @TempDir Path dir) throws Exception {
		Instance lobby = env.createEmptyInstance();
		RankStore store = stubRanks(dir);
		bindExact();
		Player player = env.createPlayer(lobby, new Pos(0.5, 65.0, 0.5));
		String team = HubNametags.teamKey(Rank.MOD, TierLadder.Tier.UNRANKED);
		try {
			store.setRank(player.getUuid(), Rank.MOD);
			HubNametags.apply(player);
			assertEquals(net.minestom.server.network.packet.server.play.TeamsPacket.NameTagVisibility.NEVER,
				MinecraftServer.getTeamManager().getTeam(team).getNameTagVisibility());
			var plate = HubNametags.plates().plateOf(player);
			assertTrue(plate != null);
			assertTrue(player.getPassengers().contains(plate));
			assertEquals(player, plate.getVehicle());
			assertTrue(HubNametags.plates().isAttached(player));
			assertEquals(lobby, plate.getInstance());
			assertEquals(0.5, plate.getPosition().x());
			assertEquals(65.0 + 1.8, plate.getPosition().y());
			assertEquals(0.5, plate.getPosition().z());
			assertEquals(EntityType.TEXT_DISPLAY, plate.getEntityType());
			var text = new java.util.concurrent.atomic.AtomicReference<Component>();
			plate.editEntityMeta(net.minestom.server.entity.metadata.display.TextDisplayMeta.class,
				meta -> {
					text.set(meta.getText());
					assertEquals(new net.minestom.server.coordinate.Vec(0, 0.15, 0), meta.getTranslation());
				});
			assertEquals(HubNametags.plateLine(player, Rank.MOD, TierLadder.Tier.UNRANKED), text.get());
			String plain = PlainTextComponentSerializer.plainText().serialize(text.get());
			assertTrue(plain.contains("MOD"));
			assertTrue(plain.contains(player.getUsername()));
		} finally {
			clearPlayer(player, team);
			player.remove();
			env.destroyInstance(lobby);
		}
	}

	@Test
	void tickUsesMountPacketWithoutPlateMovementPackets(Env env, @TempDir Path dir) throws Exception {
		Instance lobby = env.createEmptyInstance();
		RankStore store = stubRanks(dir);
		bindExact();
		var connection = env.createConnection();
		Player player = connection.connect(lobby, new Pos(0.5, 65.0, 0.5));
		String team = HubNametags.teamKey(Rank.MOD, TierLadder.Tier.UNRANKED);
		var packets = connection.trackIncoming(ServerPacket.class);
		try {
			store.setRank(player.getUuid(), Rank.MOD);
			HubNametags.apply(player);
			var plate = HubNametags.plates().plateOf(player);
			assertTrue(plate != null);
			assertTrue(packets.collect().stream().anyMatch(packet ->
				packet instanceof SetPassengersPacket mount
					&& mount.vehicleEntityId() == player.getEntityId()
					&& mount.passengersId().contains(plate.getEntityId())));
			var movement = connection.trackIncoming(ServerPacket.class);
			player.teleport(new Pos(4.5, 66.0, -3.5)).join();
			for (int tick = 0; tick < 3; tick++) {
				HubNametags.tick(player);
				env.tick();
			}
			assertTrue(movement.collect().stream().noneMatch(packet ->
				(packet instanceof EntityTeleportPacket teleport
					&& teleport.entityId() == plate.getEntityId())
				|| (packet instanceof EntityPositionSyncPacket sync
					&& sync.entityId() == plate.getEntityId())
				|| (packet instanceof EntityPositionPacket pos
					&& pos.entityId() == plate.getEntityId())
				|| (packet instanceof EntityPositionAndRotationPacket rot
					&& rot.entityId() == plate.getEntityId())
				|| (packet instanceof EntityMetaDataPacket meta
					&& meta.entityId() == plate.getEntityId())
				|| (packet instanceof SetPassengersPacket mount
					&& mount.vehicleEntityId() == player.getEntityId())));
			assertEquals(player, plate.getVehicle());
		} finally {
			clearPlayer(player, team);
			player.remove();
			env.destroyInstance(lobby);
		}
	}

	@Test
	void fallbackOffRevealsLegacyAndSpawnsNothing(Env env, @TempDir Path dir) throws Exception {
		Instance lobby = env.createEmptyInstance();
		RankStore store = stubRanks(dir);
		bindExact();
		HubNametags.setExact(false);
		Player player = env.createPlayer(lobby, new Pos(0.5, 65.0, 0.5));
		String team = HubNametags.teamKey(Rank.MOD, TierLadder.Tier.UNRANKED);
		try {
			store.setRank(player.getUuid(), Rank.MOD);
			HubNametags.apply(player);
			assertEquals(net.minestom.server.network.packet.server.play.TeamsPacket.NameTagVisibility.ALWAYS,
				MinecraftServer.getTeamManager().getTeam(team).getNameTagVisibility());
			assertTrue(player.getPassengers().isEmpty());
			assertNull(HubNametags.plates().plateOf(player));
			assertEquals(0, HubNametags.plates().size());
			assertTrue(MinecraftServer.getTeamManager().getTeam(team).getMembers().contains(player.getUsername()));
		} finally {
			clearPlayer(player, team);
			player.remove();
			env.destroyInstance(lobby);
		}
	}

	@Test
	void quitDetachesPlate(Env env, @TempDir Path dir) throws Exception {
		Instance lobby = env.createEmptyInstance();
		RankStore store = stubRanks(dir);
		bindExact();
		Player player = env.createPlayer(lobby, new Pos(0.5, 65.0, 0.5));
		String team = HubNametags.teamKey(Rank.MOD, TierLadder.Tier.UNRANKED);
		try {
			store.setRank(player.getUuid(), Rank.MOD);
			HubNametags.apply(player);
			var plate = HubNametags.plates().plateOf(player);
			assertTrue(HubNametags.plates().isAttached(player));
			HubNametags.quit(player);
			assertFalse(player.getPassengers().contains(plate));
			assertNull(plate.getVehicle());
			assertTrue(plate.isRemoved());
			assertNull(HubNametags.plates().plateOf(player));
			assertEquals(0, HubNametags.plates().size());
			assertFalse(MinecraftServer.getTeamManager().getTeam(team).getMembers().contains(player.getUsername()));
		} finally {
			clearPlayer(player, team);
			player.remove();
			env.destroyInstance(lobby);
		}
	}

	@Test
	void tickRestoresDetachedPlateAndKeepsMountThroughMovementAndSneak(Env env, @TempDir Path dir) throws Exception {
		Instance lobby = env.createEmptyInstance();
		RankStore store = stubRanks(dir);
		bindExact();
		Player player = env.createPlayer(lobby, new Pos(0.5, 65.0, 0.5));
		String team = HubNametags.teamKey(Rank.MOD, TierLadder.Tier.UNRANKED);
		try {
			store.setRank(player.getUuid(), Rank.MOD);
			HubNametags.apply(player);
			var removed = HubNametags.plates().plateOf(player);
			HubNametags.plates().detach(player);
			assertTrue(removed.isRemoved());
			assertFalse(HubNametags.plates().isAttached(player));
			HubNametags.tick(player);
			assertTrue(HubNametags.plates().isAttached(player));
			var plate = HubNametags.plates().plateOf(player);
			assertFalse(removed == plate);
			player.teleport(new Pos(7.5, 68.0, -3.5)).join();
			HubNametags.tick(player);
			assertEquals(plate, HubNametags.plates().plateOf(player));
			assertEquals(7.5, plate.getPosition().x());
			assertEquals(68.0 + 1.8, plate.getPosition().y());
			assertEquals(-3.5, plate.getPosition().z());
			player.getEntityMeta().setSneaking(true);
			HubNametags.tick(player);
			assertEquals(68.0 + 1.8, plate.getPosition().y());
			plate.editEntityMeta(net.minestom.server.entity.metadata.display.TextDisplayMeta.class,
				meta -> assertEquals(new net.minestom.server.coordinate.Vec(0, 0.15, 0), meta.getTranslation()));
			assertTrue(player.getPassengers().contains(plate));
			assertEquals(player, plate.getVehicle());
		} finally {
			clearPlayer(player, team);
			player.remove();
			env.destroyInstance(lobby);
		}
	}
}
