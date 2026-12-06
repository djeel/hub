package eu.gangui.hub.bugrep;

import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player {@code /bug} send cooldown (2 minutes). Clock-injected
 * so unit tests drive time without sleeping.
 */
public final class BugCooldowns {

	/** Cooldown between two report sends of one player. */
	public static final long COOLDOWN_MS = 120_000L;

	private final Clock clock;
	private final ConcurrentHashMap<UUID, Long> last = new ConcurrentHashMap<>();

	public BugCooldowns(Clock clock) {
		if (clock == null) throw new IllegalArgumentException("clock is required");
		this.clock = clock;
	}

	/**
	 * Remaining cooldown in seconds, rounded up, 0 when the player
	 * may report. Expired entries are purged on read.
	 */
	public long remainingSeconds(UUID uuid) {
		if (uuid == null) return 0;
		Long at = last.get(uuid);
		if (at == null) return 0;
		long left = at + COOLDOWN_MS - clock.millis();
		if (left <= 0) {
			last.remove(uuid, at);
			return 0;
		}
		return (left + 999) / 1000;
	}

	/** Starts (or restarts) the cooldown of one player. */
	public void mark(UUID uuid) {
		if (uuid == null) return;
		last.put(uuid, clock.millis());
	}
}
