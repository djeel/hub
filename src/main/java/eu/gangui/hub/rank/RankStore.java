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
 * Rank persistence with network-wide sharing: when RANK_FILE is set every
 * backend reads and writes the same file, so a grade granted anywhere
 * applies on hub, rush, hg and combats alike.
 * The configured owner is always ADMIN; when no owner is set and the file is
 * empty, the first player to join claims ADMIN (P0 single-server setup).
 *
 * <p>Legacy migration: the pre-unify hub only knew {@code ADMIN}, {@code MOD},
 * {@code VIP} and {@code PLAYER}. {@code VIP} and {@code PLAYER} no longer
 * exist and load as {@code MEMBER}; every other stored grade keeps its name.
 */
public final class RankStore {

	/** Pre-unify hub grades, folded into MEMBER on load. */
	private static final Map<String, Rank> LEGACY = Map.of(
		"VIP", Rank.MEMBER,
		"PLAYER", Rank.MEMBER);

	private final Path file;
	private final String owner;
	private final Map<UUID, Rank> ranks = new HashMap<>();

	public RankStore(Path file, String owner) {
		this.file = file;
		this.owner = owner == null ? "" : owner.trim().toLowerCase(Locale.ROOT);
		load();
	}

	/** Network-wide grades: all backends share one file when RANK_FILE is set. */
	public static Path sharedFile(Path legacyDefault) {
		String env = System.getenv("RANK_FILE");
		return env == null || env.isBlank() ? legacyDefault : Path.of(env);
	}

	public synchronized Rank rankOf(UUID uuid, String username) {
		Rank rank = ranks.get(uuid);
		if (rank != null) return rank;
		if (!owner.isEmpty() && owner.equals(username.toLowerCase(Locale.ROOT))) return Rank.ADMIN;
		if (ranks.isEmpty() && owner.isEmpty()) {
			ranks.put(uuid, Rank.ADMIN);
			save();
			return Rank.ADMIN;
		}
		return Rank.MEMBER;
	}

	public synchronized void setRank(UUID uuid, Rank rank) {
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
				String raw = kv[1].trim();
				Rank rank = Rank.byName(raw);
				if (rank == null) rank = LEGACY.get(raw.toUpperCase(Locale.ROOT));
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
