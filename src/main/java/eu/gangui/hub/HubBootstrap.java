package eu.gangui.hub;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.kyori.adventure.key.Key;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent;
import net.minestom.server.event.player.PlayerSpawnEvent;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.instance.LightingChunk;
import net.minestom.server.instance.anvil.CompatAnvilLoader;
import net.minestom.server.instance.block.Block;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.timer.TaskSchedule;
import eu.gangui.hub.binding.MinestomCanvas;
import eu.gangui.hub.menu.GameMenu;
import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.LangSync;
import eu.gangui.hub.text.Messages;
import me.chubbyduck.canvas.Canvas;
import net.minestom.server.command.builder.Command;
import net.minestom.server.command.builder.suggestion.SuggestionCallback;
import net.minestom.server.command.builder.suggestion.SuggestionEntry;
import org.jspecify.annotations.NullMarked;

/**
 * Standalone hub backend for the Gangui network.
 * Serves the hub map (Overworld sky), opens the game menu on arrival, and moves
 * players to game backends through the proxy ({@code bungeecord:main}
 * {@code Connect} channel). Always runs behind the proxy: boots with modern
 * forwarding and fails fast without {@code VELOCITY_SECRET}.
 * Env: {@code VELOCITY_SECRET} (required), {@code BIND_HOST} (default
 * 127.0.0.1), {@code PORT} (default 25565), {@code HUB_WORLD} (required,
 * world dir with {@code region/}), {@code HUB_SPAWN} (default
 * 26.5,70.0,19.5), {@code DATA_DIR} (default data).
 * LangSync (hotswap sans restart): pulls {@code hub/fr.properties} and
 * {@code hub/en.properties} from {@code HUB_LANG_REPO_URL} (default
 * {@code https://github.com/djeel/gangui-lang}, branch
 * {@code HUB_LANG_BRANCH}, poll {@code HUB_LANG_INTERVAL_SECONDS}, default
 * 30 s, never under 15 s), conditional ETag requests (304 = quota intact),
 * {@code LANG_GITHUB_TOKEN} lifts the quota to 5000 req/h. Empty
 * {@code HUB_LANG_REPO_URL} disables the sync: embedded bundles only.
 */
@NullMarked
public final class HubBootstrap {

	static InstanceContainer HUB;
	static Pos SPAWN = new Pos(-29.5, 26.0, 14.5);
	static GameMenu MENU;
	/** Live language sync (GitHub raw + hotswap); disabled until a lang repo is set. */
	static volatile LangSync LANG_SYNC = LangSync.disabled();

	private HubBootstrap() {
	}

	public static void main(final String[] args) {
		String secret = System.getenv("VELOCITY_SECRET");
		if (secret == null || secret.isBlank()) {
			throw new IllegalStateException(
				"VELOCITY_SECRET is not set: the hub only runs behind the proxy");
		}
		String spawnRaw = System.getenv("HUB_SPAWN");
		if (spawnRaw != null && !spawnRaw.isBlank()) {
			String[] parts = spawnRaw.split(",");
			SPAWN = new Pos(Double.parseDouble(parts[0].trim()),
				Double.parseDouble(parts[1].trim()), Double.parseDouble(parts[2].trim()));
		}
		MinecraftServer server = MinecraftServer.init(new net.minestom.server.Auth.Velocity(secret));
		openHub();
		var events = MinecraftServer.getGlobalEventHandler();
		MENU = HubModule.install(MinecraftServer.getCommandManager(), events,
			HubModule.ganguiConfig(),
			Map.of("rush", player -> transfer(player, "rush"),
				"hg", player -> transfer(player, "hg"),
				"combats", player -> transfer(player, "combats")),
			dataDir());
		HubWelcome.init(dataDir());
		LANG_SYNC = new LangSync(langConfig());
		LANG_SYNC.start();
		MinecraftServer.getCommandManager().register(new LangCommand());
		events.addListener(AsyncPlayerConfigurationEvent.class, event -> {
			event.setSpawningInstance(HUB);
			event.getPlayer().setRespawnPoint(SPAWN);
		});
		HubWelcome.install(events);
		events.addListener(PlayerSpawnEvent.class, event -> {
			if (!event.isFirstSpawn()) {
				return;
			}
			Player player = event.getPlayer();
			player.setGameMode(GameMode.ADVENTURE);
			player.teleport(SPAWN);
			HubWelcome.detectLanguage(player);
			HubWelcome.greet(player);
			MinecraftServer.getSchedulerManager().buildTask(() -> {
				Player online = MinecraftServer.getConnectionManager()
					.getOnlinePlayerByUuid(player.getUuid());
				if (online != null && online.getInstance() == HUB) {
					MinestomCanvas.open(new Canvas(MENU), online);
				}
			}).delay(TaskSchedule.tick(20)).schedule();
		});
		String host = System.getenv("BIND_HOST");
		String portRaw = System.getenv("PORT");
		server.start(host == null || host.isBlank() ? "127.0.0.1" : host,
			portRaw == null || portRaw.isBlank() ? 25565 : Integer.parseInt(portRaw.trim()));
	}

	/** Sends the player to another network backend through the proxy. */
	static void transfer(final Player player, final String server) {
		player.sendPluginMessage("bungeecord:main", NetworkBuffer.makeArray(buffer -> {
			buffer.write(NetworkBuffer.STRING_IO_UTF8, "Connect");
			buffer.write(NetworkBuffer.STRING_IO_UTF8, server);
		}));
		System.out.println("HUB_TRANSFER " + player.getUsername() + " -> " + server);
	}

	/** Loads the hub world (flat single-dimension layout, overworld sky). */
	@SuppressWarnings("removal")
	static void openHub() {
		String raw = System.getenv("HUB_WORLD");
		if (raw == null || raw.isBlank()) {
			throw new IllegalStateException(
				"HUB_WORLD is not set: point it at the hub world (region/ dir)");
		}
		Path hub = Path.of(raw);
		if (!Files.isDirectory(hub.resolve("region"))) {
			throw new IllegalStateException(
				"HUB_WORLD has no region/ dir: " + hub.toAbsolutePath());
		}
		var overworldKey = MinecraftServer.getDimensionTypeRegistry()
			.getKey(Key.key("minecraft:overworld"));
		if (overworldKey == null) {
			throw new IllegalStateException("no minecraft:overworld dimension type registered");
		}
		try {
			HUB = MinecraftServer.getInstanceManager().createInstanceContainer(
				overworldKey, new CompatAnvilLoader(hub, Block.IRON_BARS));
		} catch (IOException error) {
			throw new IllegalStateException("cannot stage hub world without changing original regions", error);
		}
		HUB.setChunkSupplier(LightingChunk::new);
		HUB.loadChunk(SPAWN.chunkX(), SPAWN.chunkZ()).join();
		var lit = LightingChunk.relight(HUB, HUB.getChunks());
		System.out.println("HUB_WORLD chunks=" + lit.size()
			+ " spawn=" + SPAWN.x() + "," + SPAWN.y() + "," + SPAWN.z());
	}

	static Path dataDir() {
		String raw = System.getenv("DATA_DIR");
		return Path.of(raw == null || raw.isBlank() ? "data" : raw);
	}

	/** LangSync config from env (defaults mirror the gangui-lang repo layout). */
	static LangSync.Config langConfig() {
		String repo = System.getenv("HUB_LANG_REPO_URL");
		if (repo == null) repo = "https://github.com/djeel/gangui-lang";
		String branch = System.getenv("HUB_LANG_BRANCH");
		if (branch == null || branch.isBlank()) branch = "main";
		int interval = LangSync.DEFAULT_INTERVAL_SECONDS;
		String intervalRaw = System.getenv("HUB_LANG_INTERVAL_SECONDS");
		if (intervalRaw != null && !intervalRaw.isBlank()) {
			try {
				interval = Integer.parseInt(intervalRaw.trim());
			} catch (NumberFormatException ignored) {
				// Unparseable value: default 30 s stands.
			}
		}
		return new LangSync.Config(repo, branch, interval);
	}

	static SuggestionCallback suggest(String... values) {
		return (sender, context, suggestion) -> {
			for (String value : values) suggestion.addEntry(new SuggestionEntry(value));
		};
	}

	static final class LangCommand extends Command {
		LangCommand() {
			super("lang");
			var code = net.minestom.server.command.builder.arguments.ArgumentType.Word("code");
			code.setSuggestionCallback(suggest("fr", "en", "reload", "status"));
			addSyntax((sender, context) -> {
				if (!(sender instanceof Player player)) {
					reloadLangs(sender);
					return;
				}
				String word = context.get(code).trim().toLowerCase(java.util.Locale.ROOT);
				if (word.equals("reload")) {
					reloadLangs(sender);
					return;
				}
				if (word.equals("status")) {
					player.sendMessage(Messages.raw(HubWelcome.langOf(player),
						"lang.status", LANG_SYNC.describe()));
					return;
				}
				HubSettings.Language lang = HubSettings.Language.byCode(word);
				HubWelcome.setLanguage(player, lang);
				player.sendMessage(Messages.get(lang, "cmd.lang.set", lang.code()));
			}, code);
			setDefaultExecutor((sender, context) -> {
				if (sender instanceof Player player) {
					player.sendMessage(net.kyori.adventure.text.Component.text("/lang <"
						+ HubWelcome.langOf(player).code() + "> (fr|en)"));
				}
			});
		}
	}

	/**
	 * Manual LangSync override: admins (or console) pull the bundles now.
	 * Logs one line; failures keep the live bundles and say why.
	 */
	static void reloadLangs(net.minestom.server.command.CommandSender sender) {
		HubSettings.Language viewer = sender instanceof Player player
			? HubWelcome.langOf(player) : HubSettings.Language.FR;
		if (sender instanceof Player player && !HubWelcome.rankOf(player).canAdministrate()) {
			player.sendMessage(Messages.get(viewer, "lang.reload.denied"));
			return;
		}
		LangSync.Result result = LANG_SYNC.pollManual();
		switch (result.outcome()) {
			case APPLIED -> {
				if (sender instanceof Player player) {
					player.sendMessage(Messages.get(viewer, "lang.reload.done",
						result.frKeys(), result.enKeys()));
				} else System.out.println("[LANG] reload from console: " + result.detail() + ".");
			}
			case NOT_MODIFIED -> {
				if (sender instanceof Player player) {
					player.sendMessage(Messages.get(viewer, "lang.reload.done",
						result.frKeys(), result.enKeys()));
				}
			}
			case DISABLED -> {
				if (sender instanceof Player player) {
					player.sendMessage(Messages.get(viewer, "lang.reload.disabled"));
				}
			}
			default -> {
				if (sender instanceof Player player) {
					player.sendMessage(Messages.get(viewer, "lang.reload.failed", result.detail()));
				}
			}
		}
	}
}
