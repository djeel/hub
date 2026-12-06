package eu.gangui.hub.bugrep;

import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.Messages;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** /bug reports: validation, cooldown, payload, network failure, queue file, i18n. */
final class BugrepTest {

	private static final HubSettings.Language FR = HubSettings.Language.FR;
	private static final HubSettings.Language EN = HubSettings.Language.EN;

	private static final String[] BUG_KEYS = {"cmd.help.bug", "bug.type.title",
		"bug.type.bug.name", "bug.type.bug.lore", "bug.type.exploit.name", "bug.type.exploit.lore",
		"bug.type.map.name", "bug.type.map.lore", "bug.type.idea.name", "bug.type.idea.lore",
		"bug.scope.title", "bug.scope.combats.name", "bug.scope.combats.lore",
		"bug.scope.hub.name", "bug.scope.hub.lore", "bug.scope.hunger_games.name",
		"bug.scope.hunger_games.lore", "bug.scope.rush.name", "bug.scope.rush.lore",
		"bug.scope.website.name", "bug.scope.website.lore", "bug.scope.api.name",
		"bug.scope.api.lore", "bug.scope.network.name", "bug.scope.network.lore", "bug.anvil.title", "bug.details.chat", "bug.details.added",
		"bug.details.cancelled", "bug.details.timeout", "bug.title.range", "bug.details.range",
		"bug.recap.title", "bug.recap.name", "bug.recap.line.type", "bug.recap.line.title",
		"bug.recap.line.details", "bug.recap.line.more", "bug.recap.line.kit",
		"bug.recap.line.map", "bug.recap.line.mode", "bug.recap.line.version",
		"bug.recap.line.date", "bug.recap.line.scope", "bug.recap.empty", "bug.send.name",
		"bug.send.lore", "bug.sending", "bug.sent", "bug.failed", "bug.failed.ratelimit",
		"bug.failed.notfound", "bug.failed.net", "bug.failed.auth", "bug.notoken",
		"bug.queued", "bug.cooldown",
		"anvil.invite", "anvil.slot.name", "anvil.slot.lore", "anvil.confirm.name",
		"anvil.confirm.lore", "anvil.input.empty", "anvil.input.short", "anvil.input.long",
		"anvil.input.charset", "close.name", "close.lore", "previous.name", "previous.lore"};

	@Test
	void titleBoundsAreFiveToEighty() {
		assertEquals("bug.title.range", BugPayload.checkTitle(null));
		assertEquals("bug.title.range", BugPayload.checkTitle("   "));
		assertEquals("bug.title.range", BugPayload.checkTitle("abcd"));
		assertNull(BugPayload.checkTitle("abcde"));
		assertNull(BugPayload.checkTitle("a".repeat(80)));
		assertEquals("bug.title.range", BugPayload.checkTitle("a".repeat(81)));
	}

	@Test
	void detailsStayOptionalWithinTwoThousand() {
		assertNull(BugPayload.checkDetails(null));
		assertNull(BugPayload.checkDetails(""));
		assertNull(BugPayload.checkDetails("Repro : ... | Attendu : ... | Obtenu : ..."));
		assertNull(BugPayload.checkDetails("a".repeat(2000)));
		assertEquals("bug.details.range", BugPayload.checkDetails("a".repeat(2001)));
	}

	@Test
	void contextAppliesToBugExploitMapNeverIdea() {
		assertTrue(BugPayload.wantsContext(BugCategory.BUG));
		assertTrue(BugPayload.wantsContext(BugCategory.EXPLOIT));
		assertTrue(BugPayload.wantsContext(BugCategory.MAP));
		assertFalse(BugPayload.wantsContext(BugCategory.IDEA));
		assertTrue(BugPayload.wantsContext(null));
	}

	@Test
	void titlesCarryTheirKindPrefix() {
		assertEquals("[BUG-HUB] crash au hub", BugPayload.githubTitle(BugCategory.BUG, "crash au hub"));
		assertEquals("[EXPLOIT-HUB] fly",
			BugPayload.githubTitle(BugCategory.EXPLOIT, "  fly  "));
		assertEquals("[MAP-HUB] trou", BugPayload.githubTitle(BugCategory.MAP, "trou"));
		assertEquals("[IDEA-HUB] jump", BugPayload.githubTitle(BugCategory.IDEA, "jump"));
		assertEquals("[BUG-HUB] xxxxx", BugPayload.githubTitle(null, "xxxxx"));
	}

	@Test
	void titlesCarryScopeTag() {
		assertEquals("[BUG-HUB] trou", BugPayload.githubTitle(BugCategory.BUG, BugScope.HUB, "trou"));
		assertEquals("[MAP-HUNGER-GAMES] spawn",
			BugPayload.githubTitle(BugCategory.MAP, BugScope.HUNGER_GAMES, "spawn"));
		assertEquals("[EXPLOIT-RUSH] fly",
			BugPayload.githubTitle(BugCategory.EXPLOIT, BugScope.RUSH, "fly"));
		assertEquals("[IDEA-WEB] theme", BugPayload.githubTitle(BugCategory.IDEA, BugScope.WEBSITE, "theme"));
		assertEquals("[BUG-API] 500", BugPayload.githubTitle(BugCategory.BUG, BugScope.API, "500"));
		assertEquals("[BUG-NETWORK] hub partout",
			BugPayload.githubTitle(BugCategory.BUG, BugScope.NETWORK, "hub partout"));
		assertEquals("[BUG-HUB] x", BugPayload.githubTitle(null, null, "x"));
	}

	@Test
	void bodyHoldsDescriptionContextAndLabels() {
		BugPayload.Context ctx = new BugPayload.Context("steve", "—",
			"hub", "hub", "95fe8c6", "2026-12-05 21:30 UTC");
		String body = BugPayload.githubBody(BugCategory.BUG, BugScope.HUB, "trou dans le sol", ctx);
		assertTrue(body.startsWith("trou dans le sol"));
		assertTrue(body.contains("steve"));
		assertTrue(body.contains("hub"));
		assertTrue(body.contains("95fe8c6"));
		assertTrue(body.contains("2026-12-05 21:30 UTC"));
		assertTrue(body.contains("player-report"));
		assertTrue(body.contains("bug"));
		assertTrue(BugPayload.githubBody(BugCategory.BUG, "   ",
			ctx).startsWith("(no details)"));
	}

	@Test
	void bodySkipsGameplayContextForIdea() {
		BugPayload.Context ctx = new BugPayload.Context("steve", "—",
			"hub", "hub", "95fe8c6", "2026-12-05 21:30 UTC");
		String body = BugPayload.githubBody(BugCategory.IDEA, BugScope.HUB, "nouveau jump", ctx);
		assertTrue(body.startsWith("nouveau jump"));
		assertTrue(body.contains("steve"));
		assertFalse(body.contains("- Kit :"));
		assertFalse(body.contains("- Map :"));
		assertFalse(body.contains("- Mode :"));
		assertFalse(body.contains("- Version :"));
		assertTrue(body.contains("2026-12-05 21:30 UTC"));
	}

	@Test
	void bodySkipsKitMapModeOffGameScopes() {
		BugPayload.Context ctx = new BugPayload.Context("steve", "—",
			"hub", "hub", "95fe8c6", "2026-12-05 21:30 UTC");
		String game = BugPayload.githubBody(BugCategory.BUG, BugScope.HUB, "trou", ctx);
		assertTrue(game.contains("djeel/hub"));
		assertTrue(game.contains("- Kit :"));
		assertTrue(game.contains("player-report"));
		String web = BugPayload.githubBody(BugCategory.BUG, BugScope.WEBSITE, "le site rame", ctx);
		assertTrue(web.contains("djeel/Website"));
		assertFalse(web.contains("- Kit :"));
		assertTrue(web.contains("- Version :"));
		assertTrue(web.contains("le site rame"));
		String network = BugPayload.githubBody(BugCategory.BUG, BugScope.NETWORK, "/hub partout", ctx);
		assertTrue(network.contains("djeel/combats"));
		assertTrue(network.contains("network"));
		assertFalse(network.contains("- Kit :"));
		assertTrue(network.contains("- Version :"));
	}

	@Test
	void labelsPairPlayerReportWithKind() {
		assertEquals(List.of("player-report", "bug", "hub"), BugPayload.labelsFor(BugCategory.BUG));
		assertEquals(List.of("player-report", "exploit", "hub"),
			BugPayload.labelsFor(BugCategory.EXPLOIT));
		assertEquals(List.of("player-report", "map", "hub"), BugPayload.labelsFor(BugCategory.MAP));
		assertEquals(List.of("player-report", "idea", "hub"), BugPayload.labelsFor(BugCategory.IDEA));
	}

	@Test
	void labelsFollowScope() {
		assertEquals(List.of("player-report", "bug", "hub"),
			BugPayload.labelsFor(BugCategory.BUG, BugScope.HUB));
		assertEquals(List.of("player-report", "map", "hunger-games"),
			BugPayload.labelsFor(BugCategory.MAP, BugScope.HUNGER_GAMES));
		assertEquals(List.of("player-report", "idea", "website"),
			BugPayload.labelsFor(BugCategory.IDEA, BugScope.WEBSITE));
		assertEquals(List.of("player-report", "bug", "network"),
			BugPayload.labelsFor(BugCategory.BUG, BugScope.NETWORK));
		assertEquals(List.of("player-report", "bug", "hub"),
			BugPayload.labelsFor(null, null));
	}

	@Test
	void issueJsonEscapesAndCarriesLabels() {
		String json = BugPayload.issueJson("[BUG] \"crash\"\nligne2",
			"corps \\ fin", List.of("player-report", "bug"));
		assertTrue(json.contains("[BUG] \\\"crash\\\"\\nligne2"));
		assertTrue(json.contains("corps \\\\ fin"));
		assertTrue(json.contains("\"labels\":[\"player-report\",\"bug\"]"));
		assertTrue(BugPayload.issueJson("t", null, null).contains("\"labels\":[]"));
	}

	@Test
	void responsesMapToOkOrTypedFailures() {
		GithubIssues.Result ok = GithubIssues.parse(201,
			"{\"number\": 42, \"html_url\": \"https://github.com/h/r/issues/42\"}");
		assertTrue(ok.ok());
		assertEquals(42, ok.number());
		assertEquals("https://github.com/h/r/issues/42", ok.url());
		assertFalse(GithubIssues.parse(201, "{}").ok());
		assertEquals("auth", GithubIssues.parse(401, "{}").error());
		assertEquals("auth", GithubIssues.parse(403, "{}").error());
		assertEquals("validation", GithubIssues.parse(422, "{}").error());
		assertEquals("http-500", GithubIssues.parse(500, "{}").error());
	}

	@Test
	void responsesMapRateLimitAndMissingRepo() {
		assertEquals("ratelimit", GithubIssues.parse(429, "{}").error());
		assertEquals("ratelimit", GithubIssues.parse(403,
			"{\"message\": \"API rate limit exceeded for user.\"}").error());
		assertEquals("auth", GithubIssues.parse(403, "{\"message\": \"Resource not accessible.\"}").error());
		assertEquals("notfound", GithubIssues.parse(404, "{\"message\": \"Not Found\"}").error());
		assertEquals("bug.failed.ratelimit", BugrepModule.failureKey(
			new GithubIssues.Result(false, 429, -1, null, "ratelimit")));
		assertEquals("bug.failed.notfound", BugrepModule.failureKey(
			new GithubIssues.Result(false, 404, -1, null, "notfound")));
		assertEquals("bug.failed.net", BugrepModule.failureKey(
			new GithubIssues.Result(false, -1, -1, null, "net")));
		assertEquals("bug.failed.auth", BugrepModule.failureKey(
			new GithubIssues.Result(false, 401, -1, null, "auth")));
		assertEquals("bug.failed", BugrepModule.failureKey(
			new GithubIssues.Result(false, 500, -1, null, "http-500")));
		assertEquals("bug.failed", BugrepModule.failureKey(null));
	}

	@Test
	void retryFiresOnceWithoutLabelsOn422() {
		GithubIssues.Result refused = new GithubIssues.Result(false, 422, -1, null, "validation");
		assertTrue(GithubIssues.shouldRetryWithoutLabels(refused, List.of("player-report", "bug")));
		assertFalse(GithubIssues.shouldRetryWithoutLabels(refused, List.of()));
		assertFalse(GithubIssues.shouldRetryWithoutLabels(refused, null));
		GithubIssues.Result missing = new GithubIssues.Result(false, 404, -1, null, "notfound");
		assertFalse(GithubIssues.shouldRetryWithoutLabels(missing, List.of("player-report")));
		GithubIssues.Result ok = new GithubIssues.Result(true, 201, 1, "https://x/y/1", null);
		assertFalse(GithubIssues.shouldRetryWithoutLabels(ok, List.of("player-report")));
		assertFalse(GithubIssues.shouldRetryWithoutLabels(null, List.of("player-report")));
	}

	@Test
	void chatCaptureCollectsFinishesCancelsAndTimesOut() {
		Instant[] now = {Instant.parse("2026-12-05T21:30:00Z")};
		Clock clock = new Clock() {
			@Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
			@Override public Clock withZone(java.time.ZoneId zone) { return this; }
			@Override public Instant instant() { return now[0]; }
		};
		ChatDetails chats = new ChatDetails(clock);
		UUID uuid = UUID.randomUUID();
		assertNull(chats.consume(uuid, "hello"));
		assertThrows(IllegalArgumentException.class, () -> new ChatDetails(null));
		chats.begin(uuid);
		assertTrue(chats.has(uuid));
		assertEquals(ChatDetails.Step.LINE, chats.consume(uuid, "premiere ligne"));
		assertEquals(ChatDetails.Step.LINE, chats.consume(uuid, "   "));
		assertEquals(ChatDetails.Step.LINE, chats.consume(uuid, "deuxieme"));
		assertEquals(2, chats.count(uuid));
		assertEquals(ChatDetails.Step.FINISH, chats.consume(uuid, "fin"));
		assertEquals(List.of("premiere ligne", "deuxieme"), chats.drain(uuid));
		assertEquals(List.of(), chats.drain(uuid));
		chats.begin(uuid);
		assertEquals(ChatDetails.Step.LINE, chats.consume(uuid, "brouillon"));
		assertEquals(ChatDetails.Step.CANCEL, chats.consume(uuid, "ANNULER"));
		assertEquals(List.of("brouillon"), chats.drain(uuid));
		chats.begin(uuid);
		assertEquals(ChatDetails.Step.LINE, chats.consume(uuid, "partiel"));
		now[0] = now[0].plusSeconds(61);
		assertFalse(chats.has(uuid));
		chats.begin(uuid);
		now[0] = now[0].minusSeconds(61);
		assertEquals(ChatDetails.Step.LINE, chats.consume(uuid, "partiel"));
		now[0] = now[0].plusSeconds(122);
		assertEquals(ChatDetails.Step.TIMEOUT, chats.consume(uuid, "trop tard"));
		assertEquals(List.of("partiel"), chats.drain(uuid));
		chats.begin(null);
		assertEquals("", ChatDetails.join(null));
		assertEquals("a\nb", ChatDetails.join(List.of("a", "b")));
		assertTrue(ChatDetails.isFinish(" OK "));
		assertTrue(ChatDetails.isFinish("fini"));
		assertTrue(ChatDetails.isFinish("done"));
		assertFalse(ChatDetails.isFinish("fini par ca"));
		assertTrue(ChatDetails.isCancel("annuler"));
		assertTrue(ChatDetails.isCancel("Cancel"));
		assertFalse(ChatDetails.isCancel("fin"));
	}

	@Test
	void chatCaptureRefusesPastLineCap() {
		Instant[] now = {Instant.parse("2026-12-05T21:30:00Z")};
		Clock clock = new Clock() {
			@Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
			@Override public Clock withZone(java.time.ZoneId zone) { return this; }
			@Override public Instant instant() { return now[0]; }
		};
		ChatDetails chats = new ChatDetails(clock);
		UUID uuid = UUID.randomUUID();
		chats.begin(uuid);
		for (int i = 0; i < ChatDetails.MAX_LINES; i++) {
			assertEquals(ChatDetails.Step.LINE, chats.consume(uuid, "ligne " + i));
		}
		assertEquals(ChatDetails.Step.FULL, chats.consume(uuid, "une de trop"));
		assertEquals(ChatDetails.MAX_LINES, chats.count(uuid));
		assertEquals(ChatDetails.Step.FINISH, chats.consume(uuid, "ok"));
		assertEquals(ChatDetails.MAX_LINES, chats.drain(uuid).size());
	}

	@Test
	void recapLoreParsesKindNamesAndAdaptsToIdea() {
		BugPayload.Context ctx = new BugPayload.Context("steve", "—",
			"hub", "hub", "95fe8c6", "2026-12-05 21:30 UTC");
		List<Component> idea = BugrepModule.recapLore(FR, BugCategory.IDEA,
			BugScope.HUB, "mon idee", "des details", ctx);
		String plainIdea = plain(idea);
		String serialIdea = MiniMessage.miniMessage().serialize(Component.join(
			net.kyori.adventure.text.JoinConfiguration.separator(Component.text("\n")), idea));
		assertTrue(plainIdea.contains("ɪᴅᴇᴇ"));
		assertFalse(serialIdea.contains("\\<"), "raw MiniMessage tags leak: " + serialIdea);
		assertFalse(plainIdea.contains("Kit"));
		assertFalse(plainIdea.contains("Version"));
		List<Component> bug = BugrepModule.recapLore(FR, BugCategory.BUG,
			BugScope.HUB, "crash", "boom", ctx);
		String plainBug = plain(bug);
		assertTrue(plainBug.contains("Kit"));
		assertTrue(plainBug.contains("hub"));
		assertTrue(plainBug.contains("Version"));
		assertTrue(bug.size() > idea.size());
	}

	@Test
	void recapLoreSplitsMultilineDetails() {
		BugPayload.Context ctx = new BugPayload.Context("steve", "—",
			"hub", "hub", "95fe8c6", "2026-12-05 21:30 UTC");
		List<Component> single = BugrepModule.recapLore(FR, BugCategory.BUG,
			BugScope.HUB, "titre", "une ligne", ctx);
		List<Component> multi = BugrepModule.recapLore(FR, BugCategory.BUG,
			BugScope.HUB, "titre", "ligne un\nligne deux\nligne trois", ctx);
		assertEquals(single.size() + 2, multi.size());
		assertTrue(plain(multi).contains("ligne deux"));
	}

	@Test
	void adminsSkipCooldown() {
		UUID uuid = UUID.randomUUID();
		BugrepModule.COOLDOWNS.mark(uuid);
		assertTrue(BugrepModule.COOLDOWNS.remainingSeconds(uuid) > 0);
		assertEquals(0, BugrepModule.effectiveWait(u -> true, uuid));
		assertTrue(BugrepModule.effectiveWait(u -> false, uuid) > 0);
		assertEquals(0, BugrepModule.effectiveWait(null, null));
		assertTrue(BugrepModule.effectiveWait(null, UUID.randomUUID()) == 0);
	}

	@Test
	void cooldownBlocksTwoMinutesThenReleases() {
		Instant[] now = {Instant.parse("2026-12-05T21:30:00Z")};
		Clock clock = new Clock() {
			@Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
			@Override public Clock withZone(java.time.ZoneId zone) { return this; }
			@Override public Instant instant() { return now[0]; }
		};
		BugCooldowns cooldowns = new BugCooldowns(clock);
		UUID player = UUID.randomUUID();
		assertEquals(0, cooldowns.remainingSeconds(player));
		assertEquals(0, cooldowns.remainingSeconds(null));
		cooldowns.mark(player);
		assertEquals(120, cooldowns.remainingSeconds(player));
		now[0] = now[0].plusSeconds(119);
		assertEquals(1, cooldowns.remainingSeconds(player));
		now[0] = now[0].plusSeconds(2);
		assertEquals(0, cooldowns.remainingSeconds(player));
		assertEquals(0, cooldowns.remainingSeconds(player));
		assertThrows(IllegalArgumentException.class, () -> new BugCooldowns(null));
	}

	@Test
	void defaultRepoIsDjeelHub() {
		assertEquals("djeel/hub", GithubIssues.DEFAULT_REPO);
		if (System.getenv("BUGREP_REPO") == null) assertEquals("djeel/hub", GithubIssues.repo());
	}

	@Test
	void scopesPointAtNetworkRepos() {
		assertEquals("djeel/combats", BugScope.COMBATS.repo());
		assertEquals("djeel/hub", BugScope.HUB.repo());
		assertEquals("djeel/hunger-games", BugScope.HUNGER_GAMES.repo());
		assertEquals("djeel/rush", BugScope.RUSH.repo());
		assertEquals("djeel/Website", BugScope.WEBSITE.repo());
		assertEquals("djeel/API", BugScope.API.repo());
		assertEquals("djeel/combats", BugScope.NETWORK.repo());
		assertEquals(BugScope.HUB, BugScope.fromSlug("djeel/hub"));
		assertEquals(BugScope.WEBSITE, BugScope.fromSlug("Website"));
		assertEquals(BugScope.API, BugScope.fromSlug("api"));
		assertEquals(BugScope.NETWORK, BugScope.fromSlug("network"));
		assertEquals("NETWORK", BugScope.NETWORK.tag());
		assertEquals("network", BugScope.NETWORK.label());
		assertFalse(BugScope.NETWORK.game());
		assertNull(BugScope.fromSlug("nope"));
		assertNull(BugScope.fromSlug(null));
		assertNull(BugScope.fromSlug("   "));
		if (System.getenv("BUGREP_SCOPE") == null) assertEquals(BugScope.HUB, BugScope.defaultScope());
	}

	@Test
	void repoFollowsScopeUnlessOverridden() {
		if (System.getenv("BUGREP_REPO") == null) {
			assertEquals("djeel/hub", GithubIssues.repoFor(null));
			assertEquals("djeel/combats", GithubIssues.repoFor(BugScope.COMBATS));
			assertEquals("djeel/hub", GithubIssues.repoFor(BugScope.HUB));
			assertEquals("djeel/hunger-games", GithubIssues.repoFor(BugScope.HUNGER_GAMES));
			assertEquals("djeel/API", GithubIssues.repoFor(BugScope.API));
			assertEquals("djeel/combats", GithubIssues.repoFor(BugScope.NETWORK));
		}
	}

	@Test
	void networkFailureFailsClosedFast() throws Exception {
		GithubIssues.Result result = GithubIssues
			.post("djeel/hub", "dead-token", "[BUG] xxxxx", "yyyyy",
				List.of("player-report", "bug"))
			.get(30, TimeUnit.SECONDS);
		assertNotNull(result);
		assertFalse(result.ok());
	}

	@Test
	void queueFileKeepsUnsentReports(@TempDir Path tmp) throws Exception {
		Path dir = tmp.resolve("data");
		BugrepModule.Env env = new BugrepModule.Env(p -> FR,
			new ConcurrentHashMap<UUID, String>(), uuid -> "—",
			uuid -> "hub", uuid -> "hub", () -> dir, uuid -> false);
		BugPayload.Context ctx = new BugPayload.Context("steve", "—",
			"hub", "hub", "dev", "2026-12-05 21:30 UTC");
		BugrepModule.queueReport(env, ctx, "[BUG] crash", "trou\nligne");
		List<String> lines = Files.readAllLines(dir.resolve("bugrep-queue.jsonl"),
			StandardCharsets.UTF_8);
		assertEquals(1, lines.size());
		assertTrue(lines.get(0).contains("[BUG] crash"));
		assertTrue(lines.get(0).contains("trou\\nligne"));
	}

	@Test
	void draftFlowScopeThenKindThenTitleThenRecap() {
		BugrepModule.Draft empty = new BugrepModule.Draft(null, null, null, null, 0L);
		assertFalse(empty.ready());
		BugrepModule.Draft scoped = new BugrepModule.Draft(BugScope.HUB, null, null, null, 0L);
		assertFalse(scoped.ready());
		BugrepModule.Draft kindOnly = new BugrepModule.Draft(BugScope.HUB, BugCategory.BUG, null, null, 0L);
		assertFalse(kindOnly.ready());
		BugrepModule.Draft titled = new BugrepModule.Draft(null, BugCategory.EXPLOIT,
			"fly au hub", null, 0L);
		assertTrue(titled.ready());
		BugrepModule.Draft full = new BugrepModule.Draft(BugScope.RUSH, BugCategory.IDEA,
			"nouveau jump", "bloc + epee", 0L);
		assertTrue(full.ready());
		assertEquals(BugCategory.MAP, BugrepModule.categoryAt(14));
		assertNull(BugrepModule.categoryAt(13));
		assertEquals(BugScope.COMBATS, BugrepModule.scopeAt(10));
		assertEquals(BugScope.HUB, BugrepModule.scopeAt(11));
		assertEquals(BugScope.HUNGER_GAMES, BugrepModule.scopeAt(12));
		assertEquals(BugScope.NETWORK, BugrepModule.scopeAt(13));
		assertEquals(BugScope.RUSH, BugrepModule.scopeAt(14));
		assertEquals(BugScope.WEBSITE, BugrepModule.scopeAt(15));
		assertEquals(BugScope.API, BugrepModule.scopeAt(16));
		assertNull(BugrepModule.scopeAt(9));
	}

	@Test
	void versionStampNeverBlank() {
		assertFalse(BugrepModule.versionStamp().isBlank());
		assertFalse(BugrepModule.dateStamp().isBlank());
	}

	@Test
	void bugCommandIsBareAndRunnable() {
		BugrepModule.Env env = new BugrepModule.Env(p -> FR,
			new ConcurrentHashMap<UUID, String>(), uuid -> "—",
			uuid -> "hub", uuid -> "hub",
			() -> Path.of("data"), uuid -> false);
		net.minestom.server.command.builder.Command cmd = BugrepModule.command(env);
		assertEquals("bug", cmd.getName());
		assertTrue(cmd.getSyntaxes().isEmpty(), "/bug takes no arguments");
		assertNotNull(cmd.getDefaultExecutor());
	}

	@Test
	void bugKeysExistInBothBundlesAndParse() throws Exception {
		Properties fr = new Properties();
		Properties en = new Properties();
		try (var in = Messages.class.getResourceAsStream("/lang/fr.properties")) {
			fr.load(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
		try (var in = Messages.class.getResourceAsStream("/lang/en.properties")) {
			en.load(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
		for (String key : BUG_KEYS) {
			assertTrue(fr.containsKey(key), "fr lacks " + key);
			assertTrue(en.containsKey(key), "en lacks " + key);
			assertNotNull(Messages.get(FR, key, "a", "b", "c", "d", "e", "f", "g", "h", "i", "j"));
			assertNotNull(Messages.get(EN, key, "a", "b", "c", "d", "e", "f", "g", "h", "i", "j"));
		}
	}

	private static String plain(List<Component> lines) {
		List<String> out = new ArrayList<>();
		for (Component line : lines) {
			out.add(PlainTextComponentSerializer.plainText().serialize(line));
		}
		return String.join("\n", out);
	}
}
