package eu.gangui.hub.text;

import eu.gangui.hub.settings.HubSettings;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Pulls {@code hub/fr.properties} and {@code hub/en.properties} from a
 * GitHub repo and hot-swaps the live {@link Messages} bundles without a
 * restart. Polling is short (30 s default, never under 15 s) but cheap:
 * per-file ETags are stored and re-sent as {@code If-None-Match}, so an
 * unchanged file answers {@code 304} and costs no rate-limit quota
 * (anonymous: 60 req/h, or 5000 req/h when {@code LANG_GITHUB_TOKEN} is
 * set). Both files are fetched in the same window; a failure keeps the
 * embedded bundles untouched and stays silent unless the state flips. A
 * {@code 429/403} parks polling for 5 minutes with one warning line.
 */
public final class LangSync {

	/** Default poll interval (also used by HubBootstrap env parsing). */
	public static final int DEFAULT_INTERVAL_SECONDS = 30;
	static final int MIN_INTERVAL_SECONDS = 15;
	static final int MAX_INTERVAL_SECONDS = 3600;
	static final long BACKOFF_MILLIS = 5 * 60 * 1000L;
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
	private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);

	/** Poll outcome for logs, /lang status and tests. */
	public enum Outcome {
		APPLIED,
		NOT_MODIFIED,
		FAILED,
		BACKED_OFF,
		DISABLED
	}

	/** One poll window: outcome plus live key counts and a status line. */
	public record Result(Outcome outcome, int frKeys, int enKeys, String detail) {
	}

	/** Validated lang config: repo serving the {@code hub/} bundles. */
	public record Config(String repoUrl, String branch, int intervalSeconds) {
		public boolean enabled() {
			return repoUrl != null && !repoUrl.isBlank()
				&& rawUrl(repoUrl, branch, HubSettings.Language.FR) != null;
		}

		public int effectiveInterval() {
			return clampInterval(intervalSeconds);
		}
	}

	private volatile Config config;
	private final HttpClient http;
	private final java.util.function.Function<HubSettings.Language, String> urlFor;
	private final Map<HubSettings.Language, String> etags = new EnumMap<>(HubSettings.Language.class);
	private final Map<HubSettings.Language, String> lastModified = new EnumMap<>(HubSettings.Language.class);
	private volatile long backoffUntilMillis;
	private volatile boolean lastPollFailed;
	private volatile String lastStatus = "never synced";
	private volatile long lastOkAtMillis;
	private volatile ScheduledExecutorService timer;

	public LangSync(Config config) {
		this(config, HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT)
			.followRedirects(HttpClient.Redirect.NORMAL).build(),
			lang -> rawUrl(config.repoUrl(), config.branch(), lang));
	}

	LangSync(Config config, HttpClient http) {
		this(config, http, lang -> rawUrl(config.repoUrl(), config.branch(), lang));
	}

	/** Tests point the fetch at a local server without touching DNS. */
	LangSync(Config config, java.util.function.Function<HubSettings.Language, String> urlFor) {
		this(config, HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT)
			.followRedirects(HttpClient.Redirect.NORMAL).build(), urlFor);
	}

	LangSync(Config config, HttpClient http,
		java.util.function.Function<HubSettings.Language, String> urlFor) {
		this.config = config;
		this.http = http;
		this.urlFor = urlFor;
	}

	/** Disabled handle for tests and for servers without a lang repo. */
	public static LangSync disabled() {
		return new LangSync(new Config("", "main", DEFAULT_INTERVAL_SECONDS));
	}

	/** Starts the daemon poller; no-op (one line) when disabled. */
	public synchronized void start() {
		if (!config.enabled()) {
			System.out.println("[LANG] sync disabled (lang repo empty): embedded bundles only.");
			return;
		}
		if (timer != null) return;
		int interval = config.effectiveInterval();
		System.out.println("[LANG] sync on: " + config.repoUrl() + " branch " + config.branch()
			+ " every " + interval + "s.");
		timer = Executors.newSingleThreadScheduledExecutor(
			runnable -> {
				Thread thread = new Thread(runnable, "lang-sync");
				thread.setDaemon(true);
				return thread;
			});
		timer.scheduleAtFixedRate(this::pollQuiet, 0, interval, TimeUnit.SECONDS);
	}

	/** Stops the daemon poller (tests, config rewire). */
	public synchronized void stop() {
		if (timer != null) {
			timer.shutdownNow();
			timer = null;
		}
	}

	/**
	 * Reloads the lang config without leaking threads: restarts the
	 * poller only when the effective schedule changed.
	 */
	public synchronized void reconfigure(Config next) {
		boolean wasOn = timer != null;
		boolean intervalChanged = next.effectiveInterval() != config.effectiveInterval();
		boolean targetChanged = !next.repoUrl().strip().equalsIgnoreCase(config.repoUrl().strip())
			|| !next.branch().equals(config.branch());
		config = next;
		if (wasOn && (intervalChanged || targetChanged || !next.enabled())) stop();
		if (!wasOn && next.enabled()) start();
		else if (wasOn && timer == null && next.enabled()) start();
	}

	/** Current config (tests, /lang status). */
	public Config config() {
		return config;
	}

	/** Short human-readable state for /lang status. */
	public String describe() {
		if (!config.enabled()) return "disabled (lang repo empty), embedded bundles "
			+ "fr=" + Messages.keyCount(HubSettings.Language.FR)
			+ " en=" + Messages.keyCount(HubSettings.Language.EN);
		long now = System.currentTimeMillis();
		String state = now < backoffUntilMillis ? "rate-limited, retrying soon"
			: lastPollFailed ? "last poll failed, embedded/local bundles live"
			: lastStatus;
		return config.repoUrl() + " branch " + config.branch() + ", " + state
			+ " (live fr=" + Messages.keyCount(HubSettings.Language.FR)
			+ " en=" + Messages.keyCount(HubSettings.Language.EN) + ")";
	}

	/** Manual override for /lang reload: same window as the poller, always logged. */
	public Result pollManual() {
		Result result = poll();
		if (result.outcome() == Outcome.DISABLED) {
			System.out.println("[LANG] manual reload ignored: sync disabled (lang repo empty).");
		} else if (result.outcome() != Outcome.BACKED_OFF) {
			System.out.println("[LANG] manual reload: " + result.outcome()
				+ " (" + result.detail() + ").");
		}
		return result;
	}

	/** One poll window, never throwing: failures keep the live bundles untouched. */
	public synchronized Result poll() {
		if (!config.enabled())
			return new Result(Outcome.DISABLED, live(HubSettings.Language.FR),
				live(HubSettings.Language.EN), "disabled");
		long now = System.currentTimeMillis();
		if (now < backoffUntilMillis)
			return new Result(Outcome.BACKED_OFF, live(HubSettings.Language.FR),
				live(HubSettings.Language.EN),
				"rate-limited until +" + ((backoffUntilMillis - now) / 1000) + "s");
		Map<HubSettings.Language, Properties> fresh = new EnumMap<>(HubSettings.Language.class);
		boolean changed = false;
		boolean failed = false;
		String failure = "";
		for (HubSettings.Language lang : HubSettings.Language.values()) {
			Fetch fetch;
			try {
				fetch = fetch(lang);
			} catch (Exception broken) {
				failed = true;
				failure = lang.code() + ": " + shortMsg(broken);
				break;
			}
			if (fetch.rateLimited) {
				backoffUntilMillis = now + BACKOFF_MILLIS;
				lastStatus = "rate-limited, retrying soon";
				System.out.println("[LANG] warn: hit GitHub rate limit ("
					+ fetch.status() + " on " + lang.code() + "): parking polls for 5min.");
				return new Result(Outcome.BACKED_OFF, live(HubSettings.Language.FR),
					live(HubSettings.Language.EN),
					failure.isBlank() ? "rate-limited" : failure);
			}
			if (fetch.notModified) continue;
			if (!fetch.ok) {
				failed = true;
				failure = lang.code() + ": http " + fetch.status();
				break;
			}
			Properties props;
			try {
				props = parseBundle(fetch.body());
			} catch (Exception broken) {
				failed = true;
				failure = lang.code() + ": bad bundle (" + shortMsg(broken) + ")";
				break;
			}
			fresh.put(lang, props);
			changed = true;
		}
		if (failed) {
			noteFailure(failure);
			return new Result(Outcome.FAILED, live(HubSettings.Language.FR),
				live(HubSettings.Language.EN), failure);
		}
		if (!changed) {
			noteSuccess("not modified (304), quota intact");
			return new Result(Outcome.NOT_MODIFIED, live(HubSettings.Language.FR),
				live(HubSettings.Language.EN), "not modified");
		}
		Messages.applyOverrides(fresh);
		noteSuccess("reloaded fr=" + live(HubSettings.Language.FR)
			+ " en=" + live(HubSettings.Language.EN));
		return new Result(Outcome.APPLIED, live(HubSettings.Language.FR),
			live(HubSettings.Language.EN), "reloaded");
	}

	private void pollQuiet() {
		try {
			poll();
		} catch (RuntimeException broken) {
			noteFailure(shortMsg(broken));
		}
	}

	private void noteFailure(String detail) {
		if (!lastPollFailed)
			System.out.println("[LANG] poll failed (" + detail + "): keeping live bundles.");
		lastPollFailed = true;
		lastStatus = "last poll failed (" + detail + ")";
	}

	private void noteSuccess(String detail) {
		if (lastPollFailed) System.out.println("[LANG] poll recovered: " + detail + ".");
		lastPollFailed = false;
		lastStatus = detail;
		lastOkAtMillis = System.currentTimeMillis();
	}

	private static int live(HubSettings.Language lang) {
		try {
			return Messages.keyCount(lang);
		} catch (Exception broken) {
			return -1;
		}
	}

	/** One conditional fetch for a language file. */
	private Fetch fetch(HubSettings.Language lang) throws IOException, InterruptedException {
		String url = urlFor.apply(lang);
		if (url == null)
			throw new IOException("unsupported lang repo (want https://github.com/<owner>/<repo>)");
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
			.timeout(REQUEST_TIMEOUT)
			.header("User-Agent", "gangui-hub-lang-sync")
			.header("Accept", "text/plain");
		String etag = etags.get(lang);
		if (etag != null) builder.header("If-None-Match", etag);
		String modified = lastModified.get(lang);
		if (modified != null) builder.header("If-Modified-Since", modified);
		String token = System.getenv("LANG_GITHUB_TOKEN");
		if (token != null && !token.isBlank())
			builder.header("Authorization", "Bearer " + token.strip());
		HttpResponse<byte[]> response = http.send(builder.GET().build(),
			HttpResponse.BodyHandlers.ofByteArray());
		int status = response.statusCode();
		if (status == 304) return Fetch.isNotModified();
		if (status == 429 || status == 403) return Fetch.isRateLimited(status);
		if (status != 200) return Fetch.isFailed(status);
		response.headers().firstValue("ETag").ifPresent(value -> etags.put(lang, value));
		response.headers().firstValue("Last-Modified")
			.ifPresent(value -> lastModified.put(lang, value));
		return Fetch.isOk(response.body());
	}

	private record Fetch(boolean ok, boolean notModified, boolean rateLimited,
		int status, byte[] body) {
		static Fetch isOk(byte[] body) {
			return new Fetch(true, false, false, 200, body);
		}

		static Fetch isNotModified() {
			return new Fetch(false, true, false, 304, null);
		}

		static Fetch isRateLimited(int status) {
			return new Fetch(false, false, true, status, null);
		}

		static Fetch isFailed(int status) {
			return new Fetch(false, false, false, status, null);
		}
	}

	/**
	 * Maps {@code https://github.com/<owner>/<repo>} (or a
	 * {@code raw.githubusercontent.com} base) to the raw hub file URL for
	 * one language. Null when the repo URL is not a supported shape.
	 */
	static String rawUrl(String repoUrl, String branch, HubSettings.Language lang) {
		if (repoUrl == null || branch == null || lang == null) return null;
		String repo = repoUrl.strip();
		if (repo.endsWith("/")) repo = repo.substring(0, repo.length() - 1);
		if (repo.endsWith(".git")) repo = repo.substring(0, repo.length() - 4);
		String at = branch.strip();
		if (at.isEmpty() || !at.matches("[A-Za-z0-9._/\\-]+")) return null;
		String path;
		if (repo.startsWith("https://github.com/")) {
			path = repo.substring("https://github.com/".length());
		} else if (repo.startsWith("https://raw.githubusercontent.com/")) {
			path = repo.substring("https://raw.githubusercontent.com/".length());
		} else {
			return null;
		}
		if (!path.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) return null;
		return "https://raw.githubusercontent.com/" + path + "/" + at
			+ "/hub/" + lang.code() + ".properties";
	}

	/** Parses one bundle; empty or unreadable content fails loudly (caller keeps old). */
	static Properties parseBundle(byte[] body) throws IOException {
		if (body == null || body.length == 0) throw new IOException("empty bundle");
		Properties props = new Properties();
		try (InputStreamReader reader = new InputStreamReader(
			new ByteArrayInputStream(body), StandardCharsets.UTF_8)) {
			props.load(reader);
		}
		if (props.isEmpty()) throw new IOException("empty bundle");
		return props;
	}

	static int clampInterval(int seconds) {
		return Math.max(MIN_INTERVAL_SECONDS, Math.min(MAX_INTERVAL_SECONDS, seconds));
	}

	private static String shortMsg(Exception broken) {
		String message = broken.getMessage();
		if (message == null || message.isBlank()) return broken.getClass().getSimpleName();
		String flat = message.replaceAll("\\s+", " ").strip();
		return flat.length() > 120 ? flat.substring(0, 120) : flat;
	}
}
