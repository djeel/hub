package eu.gangui.hub;

import eu.gangui.hub.binding.MinestomCanvas;
import eu.gangui.hub.menu.GameMenu;
import eu.gangui.hub.rank.ChatFormat;
import eu.gangui.hub.rank.Rank;
import eu.gangui.hub.rank.RankStore;
import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.settings.SettingsMenu;
import eu.gangui.hub.settings.SettingsStore;
import eu.gangui.hub.text.Messages;
import eu.gangui.hub.ui.Theme;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.chubbyduck.canvas.Canvas;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.event.GlobalEventHandler;
import net.minestom.server.event.item.ItemDropEvent;
import net.minestom.server.event.player.PlayerChatEvent;
import net.minestom.server.event.player.PlayerDisconnectEvent;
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

	private static final MiniMessage MM = MiniMessage.miniMessage();

	/** Thin rules framing the board, under the title and at the bottom (hg parity). */
	private static Component sep() {
		return MM.deserialize("<#6D7488><st>------------</st>");
	}

	private static final Map<UUID, Sidebar> BOARDS = new ConcurrentHashMap<>();
	private static final Map<UUID, eu.gangui.hub.settings.HubSettings.Language> BLANGS =
		new ConcurrentHashMap<>();

	private static RankStore ranks;
	private static eu.gangui.hub.settings.SettingsStore settings;

	/** Must be called once at boot, before {@link #install}. */
	public static void init(final Path dataDir) {
		ranks = new RankStore(RankStore.sharedFile(dataDir.resolve("ranks.json")));
		settings = new eu.gangui.hub.settings.SettingsStore(dataDir.resolve("settings"));
	}

	static HubSettings.Language langOf(final Player player) {
		HubSettings.Language fallback = HubSettings.Language.FR;
		SettingsStore store = settings;
		if (store == null) return fallback;
		return store.load(player.getUuid()).language();
	}

	static Rank rankOf(final Player player) {
		RankStore store = ranks;
		if (store == null) return Rank.PLAYER;
		return store.rankOf(player.getUuid(), player.getUsername());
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
	@SuppressWarnings("deprecation")
	static void setLanguage(final Player player, final HubSettings.Language lang) {
		SettingsStore store = settings;
		if (store != null) {
			HubSettings current = store.load(player.getUuid());
			store.save(player.getUuid(), new HubSettings(lang, current.announcements(),
				current.autoQueue(), current.density()));
		}
		BLANGS.put(player.getUuid(), lang);
		Rank rank = rankOf(player);
		Component display = ChatFormat.displayName(rank, lang, player.getUsername());
		player.setDisplayName(display);
		player.setCustomName(display);
		refreshBoards();
		if (HubBootstrap.HUB != null && player.getInstance() == HubBootstrap.HUB) {
			HubHotbar.give(player, lang);
		}
	}

	private HubWelcome() {
	}

	/** Registers hub chat format, quit feed, hotbar guard and hotbar use. */
	public static void install(final GlobalEventHandler events) {
		events.addListener(PlayerChatEvent.class, event -> {
			Player player = event.getPlayer();
			event.setFormattedMessage(ChatFormat.line(rankOf(player), langOf(player),
				player.getUsername(), event.getRawMessage()));
		});
		events.addListener(PlayerDisconnectEvent.class, event -> {
			Player left = event.getPlayer();
			BOARDS.remove(left.getUuid());
			BLANGS.remove(left.getUuid());
			refreshBoards();
			Rank leftRank = rankOf(left);
			String leftName = left.getUsername();
			broadcastLang(viewerLang -> Messages.get(viewerLang, "hub.quit",
				ChatFormat.displayName(leftRank, viewerLang, leftName)));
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
	@SuppressWarnings("deprecation")
	public static void greet(final Player player) {
		String name = player.getUsername();
		var lang = langOf(player);
		Rank rank = rankOf(player);
		Component display = ChatFormat.displayName(rank, lang, name);
		player.sendMessage(Messages.get(lang, "welcome.body"));
		player.sendPlayerListHeaderAndFooter(
			Theme.title("HUB"),
			Theme.tabFooter("mc.gangui.eu"));
		player.setDisplayName(display);
		player.setCustomName(display);
		player.setCustomNameVisible(true);
		player.setEnableRespawnScreen(false);
		if (rank.canModerate()) {
			player.setAllowFlying(true);
		}
		BossBar bar = BossBar.bossBar(
			Messages.get(lang, "welcome.discord"),
			1.0f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
		player.showBossBar(bar);
		MinecraftServer.getSchedulerManager().buildTask(() -> player.hideBossBar(bar))
			.delay(TaskSchedule.seconds(15)).schedule();
		player.playSound(Sound.sound(
			Key.key("ui.toast.challenge_complete"), Sound.Source.MASTER, 0.4f, 1.0f));
		Sidebar board = new Sidebar(Theme.title("HUB"));
		board.createLine(new Sidebar.ScoreboardLine("sep_top", sep(), 5,
			Sidebar.NumberFormat.blank()));
		board.createLine(new Sidebar.ScoreboardLine("rank", rankBadge(rank, lang), 4,
			Sidebar.NumberFormat.blank()));
		board.createLine(new Sidebar.ScoreboardLine("name",
			Theme.stat(Messages.raw(lang, "board.name"), name), 3,
			Sidebar.NumberFormat.blank()));
		board.createLine(new Sidebar.ScoreboardLine("online",
			Theme.stat(Messages.raw(lang, "board.online"), onlineCount()), 2,
			Sidebar.NumberFormat.blank()));
		board.createLine(new Sidebar.ScoreboardLine("sep_bottom", sep(), 1,
			Sidebar.NumberFormat.blank()));
		board.createLine(new Sidebar.ScoreboardLine("footer",
			Component.text("mc.gangui.eu", NamedTextColor.GOLD), 0,
			Sidebar.NumberFormat.blank()));
		BOARDS.put(player.getUuid(), board);
		BLANGS.put(player.getUuid(), lang);
		board.addViewer(player);
		HubHotbar.give(player, lang);
		broadcastLang(viewerLang -> Messages.get(viewerLang, "hub.join",
			ChatFormat.displayName(rank, viewerLang, name)));
	}

	/** Grade line for the board: slate label, off-white grade, same as pseudo. */
	static Component rankBadge(final Rank rank,
		final eu.gangui.hub.settings.HubSettings.Language lang) {
		return Theme.stat(Messages.raw(lang, "board.rank"), rank.gradeName(lang));
	}

	private static String onlineCount() {
		return String.valueOf(MinecraftServer.getConnectionManager().getOnlinePlayers().size());
	}

	/** Refreshes counts and grades on every board (join, quit, lang switch). */
	public static void refreshBoards() {
		for (Map.Entry<UUID, Sidebar> e : BOARDS.entrySet()) {
			var lang = BLANGS.getOrDefault(e.getKey(),
				eu.gangui.hub.settings.HubSettings.Language.FR);
			var board = e.getValue();
			if (board.getLine("rank") != null) {
				Player p = MinecraftServer.getConnectionManager().getOnlinePlayerByUuid(e.getKey());
				if (p != null) board.updateLineContent("rank", rankBadge(rankOf(p), lang));
			}
			if (board.getLine("online") != null) {
				board.updateLineContent("online",
					Theme.stat(Messages.raw(lang, "board.online"), onlineCount()));
			}
		}
	}

	/** Broadcasts in each viewer's language (same house rule as hg/rush). */
	static void broadcastLang(final java.util.function.Function<
		eu.gangui.hub.settings.HubSettings.Language, Component> perLang) {
		for (Player online : MinecraftServer.getConnectionManager().getOnlinePlayers()) {
			online.sendMessage(perLang.apply(langOf(online)));
		}
	}
}
