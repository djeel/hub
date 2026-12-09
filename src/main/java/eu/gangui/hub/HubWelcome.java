package eu.gangui.hub;

import eu.gangui.common.presentation.BoardModel;
import eu.gangui.common.chat.NetworkChatEnvelope;
import eu.gangui.common.presentation.GradeLine;
import eu.gangui.common.presentation.Theme;
import eu.gangui.common.rank.ChatFormat;
import eu.gangui.common.rank.Rank;
import eu.gangui.common.rank.RankStore;
import eu.gangui.common.rank.TierLadder;
import eu.gangui.hub.binding.MinestomCanvas;
import eu.gangui.hub.menu.GameMenu;
import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.settings.SettingsMenu;
import eu.gangui.hub.settings.SettingsStore;
import eu.gangui.hub.text.HubTexts;
import eu.gangui.hub.text.Messages;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.chubbyduck.canvas.Canvas;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.event.GlobalEventHandler;
import net.minestom.server.event.item.ItemDropEvent;
import net.minestom.server.event.player.PlayerChatEvent;
import net.minestom.server.event.player.PlayerDisconnectEvent;
import net.minestom.server.event.player.PlayerRespawnEvent;
import net.minestom.server.event.player.PlayerTickEvent;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.item.Material;
import net.minestom.server.scoreboard.Sidebar;
import net.minestom.server.timer.TaskSchedule;
import org.jspecify.annotations.NullMarked;

/**
 * Hub welcome pack: title, chat message, tab list, boss bar, join sound,
 * join/quit feed, overhead nametag and sidebar scoreboard.
 * Text follows the network language files (hub.* keys, FR-first).
 */
@NullMarked
public final class HubWelcome {

	private static final Map<UUID, Sidebar> BOARDS = new ConcurrentHashMap<>();
	private static final Map<UUID, HubSettings.Language> BLANGS =
		new ConcurrentHashMap<>();
	private static final Map<UUID, List<String>> LAST_LINES = new ConcurrentHashMap<>();
	private static final Map<UUID, String> LAST_TAB = new ConcurrentHashMap<>();

	private static RankStore ranks;
	private static SettingsStore settings;

	/** Must be called once at boot, before {@link #install}. */
	public static void init(final Path dataDir) {
		ranks = new RankStore(RankStore.sharedFile(dataDir.resolve("ranks.json")), owner());
		settings = new SettingsStore(dataDir.resolve("settings"));
	}

	/** Network owner from {@code OWNER}: always ADMIN on every backend. */
	static String owner() {
		String owner = System.getenv("OWNER");
		return owner == null ? "" : owner.trim();
	}

	public static HubSettings.Language langOf(final Player player) {
		HubSettings.Language fallback = HubSettings.Language.FR;
		SettingsStore store = settings;
		if (store == null) return fallback;
		return store.load(player.getUuid()).language();
	}

	public static Rank rankOf(final Player player) {
		RankStore store = ranks;
		if (store == null) return Rank.MEMBER;
		return store.rankOf(player.getUuid(), player.getUsername());
	}

	/**
	 * Visible tier of a player. The hub ships no skill backend, so the tag
	 * stays UNRANKED (affichage seul); ChatFormat hides the tag entirely.
	 */
	static TierLadder.Tier tierOf(final Player player) {
		return TierLadder.Tier.UNRANKED;
	}

	/**
	 * First-join language detection: when the player has no saved settings
	 * yet, the client locale decides (English only on {@code en}, French
	 * otherwise) and is persisted, so the settings screen already shows it.
	 */
	static void detectLanguage(final Player player) {
		SettingsStore store = settings;
		if (store == null || store.exists(player.getUuid())) return;
		HubSettings.Language detected = HubSettings.Language.FR;
		try {
			java.util.Locale locale = player.getLocale();
			if (locale != null && locale.getLanguage().equalsIgnoreCase("en")) {
				detected = HubSettings.Language.EN;
			}
		} catch (RuntimeException ignored) {
			// No locale yet (tests, early login): French first.
		}
		HubSettings current = store.load(player.getUuid());
		store.save(player.getUuid(), new HubSettings(detected, current.announcements(),
			current.autoQueue(), current.density()));
	}

	/** Persists a language switch and repaints board, nametag and hotbar. */
	static void setLanguage(final Player player, final HubSettings.Language lang) {
		SettingsStore store = settings;
		if (store != null) {
			HubSettings current = store.load(player.getUuid());
			store.save(player.getUuid(), new HubSettings(lang, current.announcements(),
				current.autoQueue(), current.density()));
		}
		BLANGS.put(player.getUuid(), lang);
		applyRankVisuals(player);
		refreshTabHeader(player);
		refreshBoards();
		if (HubBootstrap.HUB != null && player.getInstance() == HubBootstrap.HUB) {
			HubHotbar.give(player, lang);
		}
	}

	private HubWelcome() {
	}

	/**
	 * Rank visuals: tab-list name wears grade plus tier; the scoreboard team
	 * holds the same entry for vanilla fallback while exact mode conceals its
	 * nametag and mounts a text display to the player ({@link HubNametags}).
	 *
	 * <p>Why teams and not player entity metadata: {@code PLAYER} entities ignore
	 * {@code DATA_CUSTOM_NAME} client-side, so the old {@code setNametag}
	 * metadata write rendered nothing above the head. Scoreboard teams supply
	 * prefix/suffix/color for fallback and tab/chat completion; exact displays
	 * preserve the full grade color above the player.
	 */
	static void applyRankVisuals(final Player player) {
		Rank rank = rankOf(player);
		TierLadder.Tier tier = tierOf(player);
		HubSettings.Language lang = langOf(player);
		player.setDisplayName(ChatFormat.displayName(rank, tier, HubTexts.INSTANCE, HubTexts.lang(lang),
			player.getUsername()));
		HubNametags.apply(player);
		if (rank.canModerate()) {
			player.setAllowFlying(true);
		}
	}


	/**
	 * MCPvP-Tab header/footer: network name, live online count, house address.
	 * Differential like the board: resent only when lang or count moves.
	 */
	static void refreshTabHeader(final Player player) {
		HubSettings.Language lang = langOf(player);
		int online = MinecraftServer.getConnectionManager().getOnlinePlayers().size();
		String key = lang.name() + "|" + online;
		if (key.equals(LAST_TAB.get(player.getUuid()))) return;
		LAST_TAB.put(player.getUuid(), key);
		player.sendPlayerListHeaderAndFooter(
			Theme.tabHeader(HubTexts.INSTANCE, HubTexts.lang(lang), online),
			Theme.tabFooter(HubTexts.INSTANCE, HubTexts.lang(lang), ""));
	}

	/** Registers hub chat format, quit feed, hotbar guard and hotbar use. */
	public static void install(final GlobalEventHandler events) {
		events.addListener(PlayerChatEvent.class, event -> {
			Player player = event.getPlayer();
			if (eu.gangui.hub.bugrep.BugrepModule.onChat(player, event.getRawMessage())) {
				event.setCancelled(true);
				return;
			}
			event.setCancelled(true);
			String raw = event.getRawMessage();
			Component line = ChatFormat.line(rankOf(player), tierOf(player),
				HubTexts.INSTANCE, HubTexts.lang(langOf(player)), player.getUsername(), raw);
			player.sendPluginMessage("gangui:chat",
				NetworkChatEnvelope.encode(raw, line));
		});
		events.addListener(PlayerDisconnectEvent.class, event -> {
			Player left = event.getPlayer();
			eu.gangui.hub.bugrep.AnvilInput.drop(left.getUuid());
			eu.gangui.hub.bugrep.BugrepModule.onQuit(left.getUuid());
			HubNametags.quit(left);
			BOARDS.remove(left.getUuid());
			BLANGS.remove(left.getUuid());
			LAST_LINES.remove(left.getUuid());
			LAST_TAB.remove(left.getUuid());
			refreshBoards();
			Rank leftRank = rankOf(left);
			String leftName = left.getUsername();
			broadcastLang(viewerLang -> Messages.get(viewerLang, "hub.quit",
				ChatFormat.displayName(leftRank, TierLadder.Tier.UNRANKED, HubTexts.INSTANCE,
					HubTexts.lang(viewerLang), leftName)));
		});
		events.addListener(PlayerRespawnEvent.class, event -> {
			applyRankVisuals(event.getPlayer());
		});
		events.addListener(PlayerTickEvent.class, event -> {
			HubNametags.tick(event.getPlayer());
		});
		events.addListener(ItemDropEvent.class, event -> {
			if (HubHotbar.isHotbarItem(event.getItemStack().material())) {
				event.setCancelled(true);
			}
		});
		events.addListener(PlayerUseItemEvent.class, event -> {
			Player player = event.getPlayer();
			if (HubBootstrap.HUB != null && player.getInstance() != HubBootstrap.HUB) return;
			Material material = event.getItemStack().material();
			if (material == Material.COMPASS) {
				if (HubBootstrap.MENU != null) {
					MinestomCanvas.open(new Canvas(HubBootstrap.MENU), player);
				}
			} else if (material == Material.COMPARATOR) {
				SettingsStore store = settings;
				if (store != null && HubBootstrap.MENU != null) {
					MinestomCanvas.open(
						new Canvas(new SettingsMenu(HubBootstrap.MENU, store)), player);
				}
			}
		});
	}

	/** Full welcome sequence for a player arriving in the hub. */
	public static void greet(final Player player) {
		String name = player.getUsername();
		var lang = langOf(player);
		Rank rank = rankOf(player);
		HubNametags.join(player);
		applyRankVisuals(player);
		refreshTabHeader(player);
		player.setEnableRespawnScreen(false);
		BossBar bar = BossBar.bossBar(
			Messages.get(lang, "welcome.discord"),
			1.0f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
		player.showBossBar(bar);
		MinecraftServer.getSchedulerManager().buildTask(() -> player.hideBossBar(bar))
			.delay(TaskSchedule.seconds(15)).schedule();
		player.playSound(Sound.sound(
			Key.key("ui.toast.challenge_complete"), Sound.Source.MASTER, 0.4f, 1.0f));
		Sidebar board = new Sidebar(Theme.title("HUB"));
		BOARDS.put(player.getUuid(), board);
		BLANGS.put(player.getUuid(), lang);
		LAST_LINES.remove(player.getUuid());
		board.addViewer(player);
		paintLines(player, board, hubLines(rank, lang, name, onlineCount()));
		HubHotbar.give(player, lang);
		player.sendMessage(Messages.get(lang, "welcome.body"));
		broadcastLang(viewerLang -> Messages.get(viewerLang, "hub.join",
			ChatFormat.displayName(rank, TierLadder.Tier.UNRANKED, HubTexts.INSTANCE,
				HubTexts.lang(viewerLang), name)));
	}

	/** Hub-shape lobby card: grade, pseudo and online between separators. Pure, tested. */
	static List<String> hubLines(final Rank rank, final HubSettings.Language lang,
		final String username, final String online) {
		return BoardModel.lobbyLines(
			gradeLine(rank, lang),
			BoardModel.stat(Messages.raw(lang, "board.name"), username),
			BoardModel.stat(Messages.raw(lang, "board.online"), online));
	}

	/** Hub-shape grade line via the canonical lib path (member reads stat). */
	static String gradeLine(final Rank rank, final HubSettings.Language lang) {
		return GradeLine.line(rank, HubTexts.INSTANCE, HubTexts.lang(lang),
			Messages.raw(lang, "board.rank"), Messages.raw(lang, "board.rank.none"));
	}

	private static String onlineCount() {
		return String.valueOf(MinecraftServer.getConnectionManager().getOnlinePlayers().size());
	}

	/** Refreshes counts and grades on every board (join, quit, lang switch). */
	public static void refreshBoards() {
		for (Map.Entry<UUID, Sidebar> e : BOARDS.entrySet()) {
			var lang = BLANGS.getOrDefault(e.getKey(),
				HubSettings.Language.FR);
			var board = e.getValue();
			Player p = MinecraftServer.getConnectionManager().getOnlinePlayerByUuid(e.getKey());
			if (p == null || !p.isOnline()) continue;
			paintLines(p, board, hubLines(rankOf(p), lang, p.getUsername(), onlineCount()));
			refreshTabHeader(p);
		}
	}

	/** Differential repaint: only changed lines touch the client. */
	static void paintLines(final Player player, final Sidebar board, final List<String> lines) {
		List<String> prev = LAST_LINES.put(player.getUuid(), List.copyOf(lines));
		int score = lines.size();
		String[] blanks = {"§f", "§e", "§d", "§c", "§b", "§a", "§9", "§8"};
		int blank = 0;
		for (int i = 0; i < lines.size(); i++) {
			if (prev != null && i < prev.size() && lines.get(i).equals(prev.get(i))) {
				score--;
				blank = blank + (lines.get(i).isEmpty() ? 1 : 0);
				continue;
			}
			String raw = lines.get(i);
			Component text = raw.isEmpty()
				? net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection()
					.deserialize(blanks[blank++ % blanks.length])
				: Messages.mini(raw);
			ensureLine(board, "l" + i, text, score--);
		}
		if (prev == null || prev.size() != lines.size()) {
			for (int i = lines.size(); i < 16; i++) {
				if (board.getLine("l" + i) != null) {
					board.updateLineContent("l" + i,
						net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection()
							.deserialize(blanks[blank++ % blanks.length]));
				}
			}
		}
	}

	static void ensureLine(final Sidebar board, final String id, final Component content, final int score) {
		if (board.getLine(id) != null) board.updateLineContent(id, content);
		else board.createLine(new Sidebar.ScoreboardLine(id, content, score,
			Sidebar.NumberFormat.blank()));
	}

	/** Broadcasts in each viewer's language (same house rule as hg/rush). */
	static void broadcastLang(final java.util.function.Function<
		HubSettings.Language, Component> perLang) {
		for (Player online : MinecraftServer.getConnectionManager().getOnlinePlayers()) {
			online.sendMessage(perLang.apply(langOf(online)));
		}
	}
}
