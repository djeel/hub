package eu.gangui.hub.rank;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Rank persistence: {@code ranks.json} maps player UUID to rank name.
 * No owner configured: the first player to join claims ADMIN (P0 single-server setup).
 */
public final class RankStore {

	private final Path file;
	private final Map<UUID, Rank> ranks = new HashMap<>();

	public RankStore(Path file) {
		this.file = file;
		load();
	}

	/** Network-wide grades: all backends share one file when RANK_FILE is set. */
	public static Path sharedFile(Path legacyDefault) {
		String env = System.getenv("RANK_FILE");
		return env == null || env.isBlank() ? legacyDefault : Path.of(env);
	}

	public Rank rankOf(UUID uuid, String username) {
		Rank rank = ranks.get(uuid);
		if (rank != null) return rank;
		if (ranks.isEmpty()) {
			ranks.put(uuid, Rank.ADMIN);
			save();
			return Rank.ADMIN;
		}
		return Rank.PLAYER;
	}

	public void setRank(UUID uuid, Rank rank) {
		ranks.put(uuid, rank);
		save();
	}

	private void load() {
		try {
			if (!Files.isRegularFile(file)) return;
			String json = Files.readString(file, StandardCharsets.UTF_8);
			for (String part : json.replace("{", "").replace("}", "").split(",")) {
				String[] kv = part.replace("\"", "").trim().split(":");
				if (kv.length != 2) continue;
				Rank rank = Rank.byName(kv[1].trim());
				if (rank == null) continue;
				ranks.put(UUID.fromString(kv[0].trim()), rank);
			}
		} catch (IOException | IllegalArgumentException ignored) {
		}
	}

	private void save() {
		try {
			if (file.getParent() != null) Files.createDirectories(file.getParent());
			StringBuilder json = new StringBuilder("{");
			boolean first = true;
			for (Map.Entry<UUID, Rank> e : ranks.entrySet()) {
				if (!first) json.append(",");
				first = false;
				json.append("\"").append(e.getKey()).append("\":\"").append(e.getValue().name()).append("\"");
			}
			Files.writeString(file, json.append("}").toString(), StandardCharsets.UTF_8);
		} catch (IOException ignored) {
		}
	}
}
