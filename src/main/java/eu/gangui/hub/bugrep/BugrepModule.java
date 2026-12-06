package eu.gangui.hub.bugrep;

import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.Messages;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.minestom.server.command.builder.Command;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Player;
import net.minestom.server.inventory.Inventory;
import net.minestom.server.inventory.InventoryType;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;

/**
 * {@code /bug} player reports: scope GUI (7 perimeters) then kind
 * GUI (4 kinds) then anvil title (required, 5..80) then details typed
 * in chat (several lines, {@code fin}/{@code ok} validates, 60s
 * silence validates as-is, cancellable) then recap GUI with
 * conditional context (kit, map, mode and version on Bug/Exploit/Map
 * game reports only, never on Idea) and send. Send posts a GitHub
 * issue to the scope repo (title prefix plus description/context/
 * labels body) and answers the player with the clickable issue
 * number/URL plus a precise failure reason. Cooldown is 2 minutes per
 * player, exempt for administrate ranks; API failures and missing
 * tokens fall back to a local queue file ({@code bugrep-queue.jsonl})
 * so no report is ever lost.
 *
 * <p>Hub backend: no kit/map/mode gameplay state exists here, so the
 * context carries {@code —}/hub/hub (the HUB scope stays a game
 * perimeter, keeping the recap conditional logic identical to the
 * network reference).
 */
public final class BugrepModule {

	/** Engine backend bound once by the module install (one statement at the register site). */
	public record Env(Function<Player, HubSettings.Language> langOf, Map<UUID, String> gui,
		Function<UUID, String> kitOf, Function<UUID, String> mapOf,
		Function<UUID, String> modeOf, Supplier<Path> dataDir,
		Function<UUID, Boolean> adminOf) {
	}

	/** One in-progress report: scope, then kind, then title, then chat details, then recap. */
	public record Draft(BugScope scope, BugCategory category, String title, String details, long createdAt) {
		/** True once kind and title are set (sendable shape). */
		public boolean ready() {
			return category != null && title != null && !title.isBlank();
		}
	}

	/** Draft lifetime: stale drafts restart at the type GUI. */
	static final long DRAFT_TTL_MS = 15L * 60L * 1000L;
	static final BugCooldowns COOLDOWNS = new BugCooldowns(Clock.systemUTC());
	private static final ChatDetails CHATS = new ChatDetails(Clock.systemUTC());

	private static volatile Env backend;
	private static final Map<UUID, Draft> DRAFTS = new ConcurrentHashMap<>();
	private static volatile String versionCache;

	private BugrepModule() {
	}

	/** Binds the engine backend. Returns the env. */
	public static Env bind(Env env) {
		if (env == null) throw new IllegalArgumentException("env is required");
		backend = env;
		return env;
	}

	static Env backend() {
		Env seen = backend;
		if (seen == null) throw new IllegalStateException("Bugrep backend is not bound");
		return seen;
	}

	/** Builds the {@code /bug} command and binds the backend in one statement. */
	public static Command command(Env env) {
		bind(env);
		Function<Player, HubSettings.Language> langOf = env.langOf();
		Command cmd = new Command("bug");
		cmd.setDefaultExecutor((sender, context) -> {
			if (!(sender instanceof Player player)) return;
			HubSettings.Language lang = langOf.apply(player);
			long wait = effectiveWait(env.adminOf(), player.getUuid());
			if (wait > 0) {
				player.sendMessage(Messages.get(lang, "bug.cooldown", wait));
				return;
			}
			CHATS.drop(player.getUuid());
			DRAFTS.put(player.getUuid(), new Draft(null, null, null, null, Instant.now().toEpochMilli()));
			openScopeGui(player);
		});
		return cmd;
	}

	/**
	 * Remaining send cooldown for one player, 0 when administrate
	 * rights exempt them. Unit tested with plain lambdas.
	 */
	static long effectiveWait(Function<UUID, Boolean> adminOf, UUID uuid) {
		if (uuid != null && adminOf != null && Boolean.TRUE.equals(adminOf.apply(uuid))) return 0;
		return COOLDOWNS.remainingSeconds(uuid);
	}

	/** Click router for the {@code bugrep:} GUIs. False for foreign ids. */
	public static boolean onGuiClick(Player player, String id, int slot) {
		if (player == null || id == null || !id.startsWith("bugrep:")) return false;
		Env env;
		try {
			env = backend();
		} catch (IllegalStateException unbound) {
			return true;
		}
		if (id.equals("bugrep:scope")) {
			if (slot == GuiFrame.closeSlot(27)) {
				player.closeInventory();
				env.gui().remove(player.getUuid());
				return true;
			}
			BugScope picked = scopeAt(slot);
			if (picked == null) return true;
			DRAFTS.put(player.getUuid(), new Draft(picked, null, null, null, Instant.now().toEpochMilli()));
			openTypeGui(player);
			return true;
		}
		if (id.equals("bugrep:type")) {
			if (slot == GuiFrame.closeSlot(27)) {
				player.closeInventory();
				env.gui().remove(player.getUuid());
				return true;
			}
			BugCategory picked = categoryAt(slot);
			if (picked == null) return true;
			Draft seen = freshDraft(player.getUuid());
			BugScope area = seen == null ? null : seen.scope();
			DRAFTS.put(player.getUuid(), new Draft(area, picked, null, null, Instant.now().toEpochMilli()));
			openTitleAnvil(player, "");
			return true;
		}
		if (id.equals("bugrep:recap")) {
			if (slot == GuiFrame.closeSlot(27)) {
				player.closeInventory();
				env.gui().remove(player.getUuid());
				return true;
			}
			if (slot == 11) {
				openTypeGui(player);
				return true;
			}
			if (slot == 15) {
				send(player);
				return true;
			}
			return true;
		}
		return false;
	}

	/**
	 * Chat hook: while a details capture runs every chat line is
	 * consumed (multi-line details, {@code fin}/{@code ok} validates,
	 * {@code annuler} aborts, 60s silence validates as-is). True when
	 * consumed: the caller must cancel the event.
	 */
	public static boolean onChat(Player player, String raw) {
		if (player == null) return false;
		UUID uuid = player.getUuid();
		Env env;
		try {
			env = backend();
		} catch (IllegalStateException unbound) {
			CHATS.drop(uuid);
			return false;
		}
		HubSettings.Language lang = env.langOf().apply(player);
		ChatDetails.Step step = CHATS.consume(uuid, raw);
		if (step == null) return false;
		switch (step) {
			case LINE -> player.sendMessage(Messages.get(lang, "bug.details.added",
				CHATS.count(uuid), ChatDetails.MAX_LINES));
			case FULL -> player.sendMessage(Messages.get(lang, "bug.details.range"));
			case FINISH -> finishDetailsChat(player, false);
			case CANCEL -> {
				finishDetailsChat(player, true);
				player.sendMessage(Messages.get(lang, "bug.details.cancelled"));
			}
			case TIMEOUT -> {
				finishDetailsChat(player, false);
				player.sendMessage(Messages.get(lang, "bug.details.timeout"));
			}
		}
		return true;
	}

	/** Drops the draft and the chat capture of a quitter (no GUI to close). */
	public static void onQuit(UUID uuid) {
		if (uuid == null) return;
		DRAFTS.remove(uuid);
		CHATS.drop(uuid);
	}

	/** Kind picked at a type-GUI slot, null on deco/empty clicks. */
	static BugCategory categoryAt(int slot) {
		BugCategory[] cats = BugCategory.values();
		int[] slots = {10, 12, 14, 16};
		for (int i = 0; i < slots.length; i++) {
			if (slots[i] == slot) return cats[i];
		}
		return null;
	}

	/** Perimeter picked at a scope-GUI slot, null on deco/empty clicks. */
	static BugScope scopeAt(int slot) {
		BugScope[] scopes = BugScope.values();
		int[] slots = {10, 11, 12, 13, 14, 15, 16};
		for (int i = 0; i < slots.length; i++) {
			if (slots[i] == slot) return scopes[i];
		}
		return null;
	}

	/** Stale drafts restart at the missing choice: scope first, kind next. */
	static void restart(Player player) {
		CHATS.drop(player.getUuid());
		Draft draft = DRAFTS.get(player.getUuid());
		if (draft != null && draft.scope() != null) openTypeGui(player);
		else openScopeGui(player);
	}

	static void openScopeGui(Player player) {
		Env env = backend();
		HubSettings.Language lang = env.langOf().apply(player);
		Inventory gui = new Inventory(InventoryType.CHEST_3_ROW, Messages.get(lang, "bug.scope.title"));
		BugScope[] scopes = BugScope.values();
		int[] slots = {10, 11, 12, 13, 14, 15, 16};
		for (int i = 0; i < scopes.length; i++) {
			gui.setItemStack(slots[i], ItemStack.of(scopes[i].icon())
				.with(DataComponents.CUSTOM_NAME,
					Messages.mini(Messages.raw(lang, "bug.scope." + scopes[i].langKey() + ".name")))
				.with(DataComponents.LORE, List.of(
					Messages.mini(Messages.raw(lang, "bug.scope." + scopes[i].langKey() + ".lore")))));
		}
		gui.setItemStack(GuiFrame.closeSlot(gui.getSize()), GuiFrame.closeItem(lang));
		GuiFrame.frame(gui);
		env.gui().put(player.getUuid(), "bugrep:scope");
		player.openInventory(gui);
	}

	static void openTypeGui(Player player) {
		Env env = backend();
		HubSettings.Language lang = env.langOf().apply(player);
		Inventory gui = new Inventory(InventoryType.CHEST_3_ROW, Messages.get(lang, "bug.type.title"));
		BugCategory[] cats = BugCategory.values();
		int[] slots = {10, 12, 14, 16};
		for (int i = 0; i < cats.length; i++) {
			gui.setItemStack(slots[i], ItemStack.of(cats[i].icon())
				.with(DataComponents.CUSTOM_NAME,
					Messages.mini(Messages.raw(lang, "bug.type." + cats[i].langKey() + ".name")))
				.with(DataComponents.LORE, List.of(
					Messages.mini(Messages.raw(lang, "bug.type." + cats[i].langKey() + ".lore")))));
		}
		gui.setItemStack(GuiFrame.closeSlot(gui.getSize()), GuiFrame.closeItem(lang));
		GuiFrame.frame(gui);
		env.gui().put(player.getUuid(), "bugrep:type");
		player.openInventory(gui);
	}

	static void openTitleAnvil(Player player, String initial) {
		AnvilInput.open(player, AnvilInput.Kind.REPORT, "bug.anvil.title", initial,
			BugrepModule::onTitle, BugrepModule::openTypeGui);
	}

	static void onTitle(Player player, String text) {
		Env env = backend();
		HubSettings.Language lang = env.langOf().apply(player);
		String refusal = BugPayload.checkTitle(text);
		if (refusal != null) {
			int len = text == null ? 0 : text.trim().length();
			player.sendMessage(Messages.get(lang, refusal, len));
			openTitleAnvil(player, text == null ? "" : text);
			return;
		}
		Draft draft = freshDraft(player.getUuid());
		BugScope scope = draft == null ? null : draft.scope();
		BugCategory category = draft == null || draft.category() == null ? BugCategory.BUG : draft.category();
		DRAFTS.put(player.getUuid(),
			new Draft(scope, category, text.trim(), null, Instant.now().toEpochMilli()));
		beginDetailsChat(player);
	}

	/** Closes the title anvil and moves the details to chat (no char cap pain). */
	static void beginDetailsChat(Player player) {
		Env env = backend();
		HubSettings.Language lang = env.langOf().apply(player);
		CHATS.begin(player.getUuid());
		player.closeInventory();
		env.gui().remove(player.getUuid());
		player.sendMessage(Messages.get(lang, "bug.details.chat"));
	}

	/** Ends a chat capture: validates the collected lines (or drops them on cancel) and recaps. */
	static void finishDetailsChat(Player player, boolean cancelled) {
		List<String> lines = CHATS.drain(player.getUuid());
		Draft draft = DRAFTS.get(player.getUuid());
		if (draft == null || draft.category() == null || draft.title() == null) {
			restart(player);
			return;
		}
		String details = cancelled ? "" : ChatDetails.join(lines);
		String refusal = BugPayload.checkDetails(details);
		if (refusal != null) {
			Env env = backend();
			player.sendMessage(Messages.get(env.langOf().apply(player), refusal));
			details = "";
		}
		DRAFTS.put(player.getUuid(), new Draft(draft.scope(), draft.category(), draft.title(),
			details, Instant.now().toEpochMilli()));
		openRecap(player);
	}

	static void openRecap(Player player) {
		Env env = backend();
		Draft draft = freshDraft(player.getUuid());
		if (draft == null || !draft.ready()) {
			restart(player);
			return;
		}
		HubSettings.Language lang = env.langOf().apply(player);
		BugScope scope = draft.scope() == null ? BugScope.defaultScope() : draft.scope();
		BugPayload.Context ctx = contextOf(env, player);
		Inventory gui = new Inventory(InventoryType.CHEST_3_ROW, Messages.get(lang, "bug.recap.title"));
		gui.setItemStack(11, GuiFrame.previousItem(lang));
		gui.setItemStack(13, ItemStack.of(Material.PAPER)
			.with(DataComponents.CUSTOM_NAME, Messages.get(lang, "bug.recap.name", draft.title()))
			.with(DataComponents.LORE, recapLore(lang, draft.category(), scope,
				draft.title(), draft.details(), ctx)));
		gui.setItemStack(15, ItemStack.of(Material.EMERALD_BLOCK)
			.with(DataComponents.CUSTOM_NAME, Messages.get(lang, "bug.send.name"))
			.with(DataComponents.LORE, List.of(Messages.get(lang, "bug.send.lore"))));
		gui.setItemStack(GuiFrame.closeSlot(gui.getSize()), GuiFrame.closeItem(lang));
		GuiFrame.frame(gui);
		env.gui().put(player.getUuid(), "bugrep:recap");
		player.openInventory(gui);
	}

	/**
	 * Recap lore: header (kind, title, details, multi-line aware) then
	 * the gameplay context only when it applies (Bug/Exploit/Map on a
	 * game perimeter for kit/map/mode, Bug/Exploit/Map for version,
	 * never on Idea) then date and perimeter. Kind and perimeter names
	 * render as parsed MiniMessage components (no raw tags); player
	 * text stays escaped so it can never inject formatting.
	 */
	static List<Component> recapLore(HubSettings.Language lang, BugCategory category, BugScope scope,
		String title, String details, BugPayload.Context ctx) {
		BugCategory safe = category == null ? BugCategory.BUG : category;
		BugScope area = scope == null ? BugScope.defaultScope() : scope;
		Component kindName = Messages.mini(Messages.raw(lang, "bug.type." + safe.langKey() + ".name"));
		Component areaName = Messages.mini(Messages.raw(lang, "bug.scope." + area.langKey() + ".name"));
		List<Component> lines = new ArrayList<>();
		lines.addAll(line(lang, "bug.recap.line.type", kindName));
		lines.addAll(line(lang, "bug.recap.line.title", title == null ? "" : title));
		String shown = details == null || details.isBlank()
			? Messages.raw(lang, "bug.recap.empty") : details.strip();
		String[] parts = shown.split("\n");
		lines.addAll(line(lang, "bug.recap.line.details", parts[0]));
		for (int i = 1; i < parts.length; i++) {
			lines.addAll(line(lang, "bug.recap.line.more", parts[i]));
		}
		if (BugPayload.wantsContext(safe) && area.game()) {
			lines.addAll(line(lang, "bug.recap.line.kit", ctx == null ? "?" : ctx.kit()));
			lines.addAll(line(lang, "bug.recap.line.map", ctx == null ? "?" : ctx.map()));
			lines.addAll(line(lang, "bug.recap.line.mode", ctx == null ? "?" : ctx.mode()));
		}
		if (BugPayload.wantsContext(safe)) {
			lines.addAll(line(lang, "bug.recap.line.version", ctx == null ? "?" : ctx.version()));
		}
		lines.addAll(line(lang, "bug.recap.line.date", ctx == null ? "?" : ctx.date()));
		lines.addAll(line(lang, "bug.recap.line.scope", areaName, area.repo()));
		return lines;
	}

	/** One lore line: the filled template as a single component. */
	static List<Component> line(HubSettings.Language lang, String key, Object... args) {
		return List.of(Messages.get(lang, key, args));
	}

	/** I18n key of the precise send-failure message for one GitHub outcome. */
	static String failureKey(GithubIssues.Result result) {
		String error = result == null || result.error() == null ? "" : result.error();
		return switch (error) {
			case "ratelimit" -> "bug.failed.ratelimit";
			case "notfound" -> "bug.failed.notfound";
			case "net", "request" -> "bug.failed.net";
			case "auth" -> "bug.failed.auth";
			default -> "bug.failed";
		};
	}

	static void send(Player player) {
		Env env = backend();
		UUID uuid = player.getUuid();
		HubSettings.Language lang = env.langOf().apply(player);
		Draft draft = freshDraft(uuid);
		if (draft == null || !draft.ready()) {
			restart(player);
			return;
		}
		long wait = effectiveWait(env.adminOf(), uuid);
		if (wait > 0) {
			player.sendMessage(Messages.get(lang, "bug.cooldown", wait));
			return;
		}
		BugPayload.Context ctx = contextOf(env, player);
		String details = draft.details() == null ? "" : draft.details();
		BugScope scope = draft.scope() == null ? BugScope.defaultScope() : draft.scope();
		String repo = GithubIssues.repoFor(scope);
		String title = BugPayload.githubTitle(draft.category(), scope, draft.title());
		String body = BugPayload.githubBody(draft.category(), scope, details, ctx);
		List<String> labels = BugPayload.labelsFor(draft.category(), scope);
		player.closeInventory();
		env.gui().remove(uuid);
		DRAFTS.remove(uuid);
		String token = GithubIssues.token();
		if (token == null) {
			queueReport(env, ctx, title, body);
			player.sendMessage(Messages.get(lang, "bug.notoken"));
			player.sendMessage(Messages.get(lang, "bug.queued"));
			return;
		}
		if (!Boolean.TRUE.equals(env.adminOf().apply(uuid))) COOLDOWNS.mark(uuid);
		player.sendMessage(Messages.get(lang, "bug.sending", title));
		GithubIssues.post(repo, token, title, body, labels)
			.whenComplete((result, err) -> {
				HubSettings.Language now = env.langOf().apply(player);
				if (err != null || result == null || !result.ok()) {
					queueReport(env, ctx, title, body);
					if (!player.isOnline()) return;
					player.sendMessage(Messages.get(now, failureKey(result), repo));
					player.sendMessage(Messages.get(now, "bug.queued"));
					return;
				}
				if (!player.isOnline()) return;
				player.sendMessage(Messages.get(now, "bug.sent", result.number(), result.url()));
			});
	}

	static BugPayload.Context contextOf(Env env, Player player) {
		return new BugPayload.Context(player.getUsername(),
			env.kitOf().apply(player.getUuid()), env.mapOf().apply(player.getUuid()),
			env.modeOf().apply(player.getUuid()), versionStamp(), dateStamp());
	}

	static Draft freshDraft(UUID uuid) {
		Draft draft = DRAFTS.get(uuid);
		if (draft == null) return null;
		if (Instant.now().toEpochMilli() - draft.createdAt() > DRAFT_TTL_MS) {
			DRAFTS.remove(uuid);
			return null;
		}
		return draft;
	}

	/**
	 * Appends one unsent report to {@code bugrep-queue.jsonl} in the
	 * data dir. Best effort: failures only log, never throw at the
	 * player.
	 */
	static void queueReport(Env env, BugPayload.Context ctx, String title, String body) {
		try {
			Path dir = env.dataDir().get();
			if (dir == null) return;
			Files.createDirectories(dir);
			Files.writeString(dir.resolve("bugrep-queue.jsonl"),
				queueJson(ctx, title, body) + "\n", StandardCharsets.UTF_8,
				StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (Exception broken) {
			System.out.println("[BUGREP] queue write failed: " + broken.getMessage());
		}
	}

	static String queueJson(BugPayload.Context ctx, String title, String body) {
		String date = ctx == null ? "" : ctx.date();
		String reporter = ctx == null ? "?" : ctx.reporter();
		return "{\"date\":\"" + BugPayload.escape(date) + "\",\"reporter\":\"\""
			+ BugPayload.escape(reporter) + "\",\"title\":\"\""
			+ BugPayload.escape(title == null ? "" : title) + "\",\"body\":\"\""
			+ BugPayload.escape(body == null ? "" : body) + "\"}";
	}

	static String versionStamp() {
		String seen = versionCache;
		if (seen != null) return seen;
		String found = readVersion();
		versionCache = found;
		return found;
	}

	static String readVersion() {
		String pinned = System.getenv("BUGREP_COMMIT");
		if (pinned != null && !pinned.isBlank()) return pinned.trim();
		try {
			Process process = new ProcessBuilder("git", "rev-parse", "--short", "HEAD")
				.redirectErrorStream(true).start();
			boolean done = process.waitFor(2, TimeUnit.SECONDS);
			if (done && process.exitValue() == 0) {
				String out = new String(process.getInputStream().readAllBytes(),
					StandardCharsets.UTF_8).trim();
				if (!out.isEmpty() && out.matches("[0-9a-f]{4,40}")) return out;
			} else {
				process.destroyForcibly();
			}
		} catch (Exception ignored) {
		}
		return "dev";
	}

	static String dateStamp() {
		return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC)
			.format(Instant.now()) + " UTC";
	}
}
