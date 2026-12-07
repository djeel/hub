package eu.gangui.hub;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.LightingChunk;
import net.minestom.server.instance.anvil.CompatAnvilLoader;
import net.minestom.server.instance.block.Block;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The live contract, against the real map: the hub boot loads HUB_WORLD
 * and drops players on a lit spawn with a floor under it and air to land
 * in. Runs on a temp copy, never the repo source.
 */
@EnvTest
class HubWorldEnvTest {

	/** HUB_WORLD when Anvil-shaped, else the repo's own shipped map. */
	static Path worldSource() {
		String raw = System.getenv("HUB_WORLD");
		if (raw != null && !raw.isBlank()) {
			Path env = Path.of(raw.strip());
			if (Files.isDirectory(env.resolve("region"))) return env;
		}
		Path shipped = Path.of("worlds/hub");
		if (Files.isDirectory(shipped.resolve("region"))) return shipped;
		Path legacy = Path.of("../hunger-games/worlds/hub");
		if (Files.isDirectory(legacy.resolve("region"))) return legacy;
		return null;
	}

	/** HUB_SPAWN, or the map's documented spawn. */
	static Pos spawn() {
		String raw = System.getenv("HUB_SPAWN");
		if (raw != null && !raw.isBlank()) {
			String[] parts = raw.split(",");
			return new Pos(Double.parseDouble(parts[0].trim()),
				Double.parseDouble(parts[1].trim()), Double.parseDouble(parts[2].trim()));
		}
		return new Pos(-29.5, 26.0, 14.5, -115.0f, 0.0f);
	}

	static Path copyWorldToTemp(Path tmp) throws java.io.IOException {
		Path src = worldSource();
		assertNotNull(src, "no hub world found (HUB_WORLD or worlds/hub)");
		Path dst = tmp.resolve("hub");
		try (var walk = Files.walk(src)) {
			for (Path p : (Iterable<Path>) walk::iterator) {
				Path t = dst.resolve(src.relativize(p));
				if (Files.isDirectory(p)) Files.createDirectories(t);
				else Files.copy(p, t, StandardCopyOption.REPLACE_EXISTING);
			}
		}
		return dst;
	}

	@Test
	void hubSpawnStandsOnFloor(Env env, @TempDir Path tmp) throws java.io.IOException {
		CompatAnvilLoader loader = new CompatAnvilLoader(copyWorldToTemp(tmp), Block.IRON_BARS);
		assertTrue(loader.replacements().getOrDefault("minecraft:chain", 0L) > 0,
			"real hub map must exercise the old chain ID compatibility path");
		Instance lobby = env.createEmptyInstance(loader);
		Pos spawn = spawn();
		lobby.loadChunk(spawn.chunkX(), spawn.chunkZ()).join();
		var floor = lobby.getBlock(spawn.blockX(), spawn.blockY() - 2, spawn.blockZ());
		var feet = lobby.getBlock(spawn.blockX(), spawn.blockY() - 1, spawn.blockZ());
		var head = lobby.getBlock(spawn.blockX(), spawn.blockY(), spawn.blockZ());
		env.destroyInstance(lobby);
		assertTrue(floor.isSolid(),
			"hub spawn needs a floor at y=" + (spawn.blockY() - 2) + ", found " + floor);
		assertFalse(feet.isSolid(), "hub spawn drop must be free, found " + feet);
		assertFalse(head.isSolid(), "hub spawn head must be free, found " + head);
	}

	@Test
	void hubSpawnHasSkyLight(Env env, @TempDir Path tmp) throws java.io.IOException {
		CompatAnvilLoader loader = new CompatAnvilLoader(copyWorldToTemp(tmp), Block.IRON_BARS);
		assertTrue(loader.replacements().getOrDefault("minecraft:chain", 0L) > 0,
			"real hub map must exercise the old chain ID compatibility path");
		Instance lobby = env.createEmptyInstance(loader);
		lobby.setChunkSupplier(LightingChunk::new);
		Pos spawn = spawn();
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				lobby.loadChunk(spawn.chunkX() + dx, spawn.chunkZ() + dz).join();
			}
		}
		// Converted maps may ship with no stored light (pitch black):
		// the boot relight must restore daylight at the spawn.
		LightingChunk.relight(lobby, lobby.getChunks());
		int sky = lobby.getSkyLight(spawn.blockX(), spawn.blockY() + 2, spawn.blockZ());
		env.destroyInstance(lobby);
		assertTrue(sky > 0, "hub spawn needs daylight above it, found sky=" + sky);
	}
}
