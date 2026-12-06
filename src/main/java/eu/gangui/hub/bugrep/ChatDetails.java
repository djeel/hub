package eu.gangui.hub.bugrep;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chat details capture for {@code /bug}: after the title anvil the
 * player has no GUI open and types the details in chat. Several lines
 * are accepted, {@code fin}/{@code ok} validates, {@code annuler}/
 * {@code cancel} aborts, silence for 60s validates whatever was
 * collected. Pure state machine (clock-injected) so unit tests drive
 * time without a server; the module only wires it to chat events.
 */
public final class ChatDetails {

	/** Silence after which the next chat line validates the capture as-is. */
	public static final long TIMEOUT_MS = 60_000L;

	/** Line cap: past this the capture refuses lines until validated. */
	public static final int MAX_LINES = 12;

	/** Chat line handling outcome for one consumed message. */
	public enum Step {
		LINE,
		FULL,
		FINISH,
		CANCEL,
		TIMEOUT
	}

	/** One running capture: collected lines plus the validation deadline. */
	public record Capture(List<String> lines, long deadlineMs) {
	}

	private final Clock clock;
	private final ConcurrentHashMap<UUID, Capture> captures = new ConcurrentHashMap<>();

	public ChatDetails(Clock clock) {
		if (clock == null) throw new IllegalArgumentException("clock is required");
		this.clock = clock;
	}

	/** Starts (or restarts) the capture of one player, dropping any previous lines. */
	public void begin(UUID uuid) {
		if (uuid == null) return;
		captures.put(uuid, new Capture(new ArrayList<>(), clock.millis() + TIMEOUT_MS));
	}

	/** True while a capture runs for one player (expired ones read as absent). */
	public boolean has(UUID uuid) {
		if (uuid == null) return false;
		Capture seen = captures.get(uuid);
		if (seen == null) return false;
		if (clock.millis() > seen.deadlineMs()) {
			captures.remove(uuid, seen);
			return false;
		}
		return true;
	}

	/** Collected line count of one player, 0 when idle. */
	public int count(UUID uuid) {
		Capture seen = uuid == null ? null : captures.get(uuid);
		return seen == null ? 0 : seen.lines().size();
	}

	/** Drops the capture of one player without returning its lines. */
	public void drop(UUID uuid) {
		if (uuid != null) captures.remove(uuid);
	}

	/**
	 * Takes the collected lines of one player and drops the capture.
	 * Empty when idle or already consumed.
	 */
	public List<String> drain(UUID uuid) {
		Capture seen = uuid == null ? null : captures.remove(uuid);
		if (seen == null) return List.of();
		return List.copyOf(seen.lines());
	}

	/**
	 * Consumes one chat line. Null when the player has no running
	 * capture (the caller must let the message through). Expired
	 * captures report {@code TIMEOUT} until drained. Finish and
	 * cancel keywords keep the capture so the caller drains it;
	 * plain lines append unless the line or length cap is hit
	 * ({@code FULL}, line refused).
	 */
	public Step consume(UUID uuid, String raw) {
		if (uuid == null) return null;
		Capture seen = captures.get(uuid);
		if (seen == null) return null;
		if (clock.millis() > seen.deadlineMs()) return Step.TIMEOUT;
		if (isCancel(raw)) return Step.CANCEL;
		if (isFinish(raw)) return Step.FINISH;
		String line = raw == null ? "" : raw.strip();
		if (line.isEmpty()) return Step.LINE;
		if (seen.lines().size() >= MAX_LINES || joinedLength(seen.lines()) + line.length() + 1 > BugPayload.DETAILS_MAX) {
			return Step.FULL;
		}
		seen.lines().add(line);
		return Step.LINE;
	}

	/** Joined capture: lines separated by newlines, no surrounding blank. */
	public static String join(List<String> lines) {
		if (lines == null || lines.isEmpty()) return "";
		return String.join("\n", lines).strip();
	}

	/** Validation keyword: exact match, case-insensitive, FR and EN. */
	public static boolean isFinish(String raw) {
		String text = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
		return text.equals("fin") || text.equals("ok") || text.equals("fini") || text.equals("done");
	}

	/** Abort keyword: exact match, case-insensitive, FR and EN. */
	public static boolean isCancel(String raw) {
		String text = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
		return text.equals("annuler") || text.equals("cancel");
	}

	private static int joinedLength(List<String> lines) {
		int total = 0;
		for (String line : lines) total += line.length() + 1;
		return total;
	}
}
