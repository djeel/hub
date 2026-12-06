package eu.gangui.hub.bugrep;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal GitHub Issues client (create only). Token comes from
 * {@code LANG_GITHUB_TOKEN}, falling back to {@code GITHUB_TOKEN};
 * it is never logged. Repository defaults to the hub backend
 * ({@code djeel/hub}), overridable with {@code BUGREP_REPO}.
 * Each report perimeter ({@code BugScope}) maps to its network repo
 * via {@code repoFor} ({@code NETWORK} shares {@code djeel/combats}
 * with the {@code network} label); the env override wins over scopes.
 * Timeouts stay short (8s connect, 10s request) so a send never
 * hangs the game thread: callers post off-thread. Every failed send
 * logs one server-side warn line (repo, HTTP status, error body
 * snippet, never the token) so a production failure is diagnosable
 * without asking the player.
 */
public final class GithubIssues {

	/** Default target repository: the hub backend. */
	public static final String DEFAULT_REPO = "djeel/hub";
	static final String API = "https://api.github.com";
	static final Pattern NUMBER = Pattern.compile("\"number\"\\s*:\\s*(\\d+)");
	static final Pattern URL = Pattern.compile("\"html_url\"\\s*:\\s*\"([^\"]+)\"");

	/** Create-issue outcome: ok carries the issue number and its URL. */
	public record Result(boolean ok, int status, int number, String url, String error) {
	}

	private GithubIssues() {
	}

	/** Player-report token, null when unset (dev without prod secret). */
	public static String token() {
		String primary = System.getenv("LANG_GITHUB_TOKEN");
		if (primary != null && !primary.isBlank()) return primary;
		String fallback = System.getenv("GITHUB_TOKEN");
		if (fallback != null && !fallback.isBlank()) return fallback;
		return null;
	}

	/** Target repository, {@code BUGREP_REPO} override or the default. */
	public static String repo() {
		String override = System.getenv("BUGREP_REPO");
		if (override != null && !override.isBlank()) return override.trim();
		return DEFAULT_REPO;
	}

	/**
	 * Target repository for a scope, {@code BUGREP_REPO} override wins
	 * over every scope; null scope falls back to the default.
	 */
	public static String repoFor(BugScope scope) {
		String override = System.getenv("BUGREP_REPO");
		if (override != null && !override.isBlank()) return override.trim();
		if (scope == null) return DEFAULT_REPO;
		return scope.repo();
	}

	/**
	 * Creates the issue, retrying once without labels on a 422
	 * (unknown labels on the repo must not lose the report).
	 */
	public static CompletableFuture<Result> post(String repo, String token,
		String title, String body, List<String> labels) {
		List<String> first = labels == null ? List.of() : List.copyOf(labels);
		return send(repo, token, title, body, first).thenCompose(result -> {
			if (shouldRetryWithoutLabels(result, first)) {
				System.out.println("[BUGREP] github retry without labels repo=" + repo);
				return send(repo, token, title, body, List.of());
			}
			return CompletableFuture.completedFuture(result);
		});
	}

	/**
	 * Pure retry decision: a 422 on a labelled send deserves one more
	 * attempt without labels. Unit tested without network.
	 */
	static boolean shouldRetryWithoutLabels(Result result, List<String> labels) {
		return result != null && !result.ok() && result.status() == 422
			&& labels != null && !labels.isEmpty();
	}

	static CompletableFuture<Result> send(String repo, String token,
		String title, String body, List<String> labels) {
		try {
			HttpClient client = HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(8)).build();
			HttpRequest request = HttpRequest.newBuilder(
					URI.create(API + "/repos/" + repo + "/issues"))
				.header("Accept", "application/vnd.github+json")
				.header("Authorization", "Bearer " + token)
				.header("X-GitHub-Api-Version", "2022-11-28")
				.header("User-Agent", "hub-bugrep")
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(
					BugPayload.issueJson(title, body, labels), StandardCharsets.UTF_8))
				.timeout(Duration.ofSeconds(10))
				.build();
			return client.sendAsync(request,
					HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
				.thenApply(response -> {
					Result result = parse(response.statusCode(), response.body());
					if (!result.ok()) {
						System.out.println("[BUGREP] github post failed repo=" + repo
							+ " status=" + response.statusCode()
							+ " error=" + snippet(response.body()));
					}
					return result;
				})
				.exceptionally(broken -> {
					System.out.println("[BUGREP] github post failed repo=" + repo
						+ " status=net error=" + broken.getClass().getSimpleName());
					return new Result(false, -1, -1, null, "net");
				});
		} catch (IllegalArgumentException bad) {
			return CompletableFuture.completedFuture(new Result(false, -1, -1, null, "request"));
		}
	}

	/** Single-line body snippet for the warn log (no token ever flows here). */
	static String snippet(String body) {
		String text = body == null ? "" : body.replaceAll("\\s+", " ").trim();
		if (text.length() > 300) return text.substring(0, 300) + "...";
		return text;
	}

	/**
	 * Pure response mapping: 201 with number+url is ok, 429 (or a
	 * rate-limit 403) is a rate limit, 404 a missing repo, 401 (or a
	 * plain 403) an auth failure, 422 a validation failure, anything
	 * else http-N.
	 */
	static Result parse(int status, String body) {
		String text = body == null ? "" : body;
		if (status == 201) {
			Matcher number = NUMBER.matcher(text);
			Matcher url = URL.matcher(text);
			if (number.find() && url.find()) {
				int id;
				try {
					id = Integer.parseInt(number.group(1));
				} catch (NumberFormatException bad) {
					return new Result(false, status, -1, null, "payload");
				}
				return new Result(true, status, id, url.group(1), null);
			}
			return new Result(false, status, -1, null, "payload");
		}
		if (status == 429) return new Result(false, status, -1, null, "ratelimit");
		if (status == 403) {
			if (text.toLowerCase(Locale.ROOT).contains("rate limit")) {
				return new Result(false, status, -1, null, "ratelimit");
			}
			return new Result(false, status, -1, null, "auth");
		}
		if (status == 401) return new Result(false, status, -1, null, "auth");
		if (status == 404) return new Result(false, status, -1, null, "notfound");
		if (status == 422) return new Result(false, status, -1, null, "validation");
		return new Result(false, status, -1, null, "http-" + status);
	}
}
