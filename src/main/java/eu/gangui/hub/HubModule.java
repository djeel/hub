package eu.gangui.hub;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import eu.gangui.hub.bugrep.AnvilInput;
import eu.gangui.hub.bugrep.BugrepModule;
import eu.gangui.hub.bugrep.GuiFrame;
import eu.gangui.hub.binding.MinestomCanvas;
import eu.gangui.hub.config.HubConfig;
import eu.gangui.hub.menu.GameMenu;
import eu.gangui.common.rank.ChatFormat;
import eu.gangui.hub.text.HubTexts;
import eu.gangui.hub.settings.SettingsMenu;
import eu.gangui.hub.settings.SettingsStore;
import eu.gangui.hub.text.Messages;
import me.chubbyduck.canvas.Canvas;
import net.kyori.adventure.text.Component;
import net.minestom.server.MinecraftServer;
import net.minestom.server.command.CommandManager;
import net.minestom.server.command.builder.Command;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.inventory.InventoryCloseEvent;
import net.minestom.server.event.inventory.InventoryPreClickEvent;
import net.minestom.server.event.player.PlayerAnvilInputEvent;
import org.jspecify.annotations.NullMarked;

/**
 * Entry point. Installs the Canvas runtime, the /menu and /settings commands,
 * and keeps game join logic injected so the network project can reuse this
 * module with its own transfer implementation.
 */
@NullMarked
public final class HubModule {

    private HubModule() {
    }

    public static GameMenu install(
        final CommandManager commands,
        final EventNode<Event> events,
        final HubConfig config,
        final Map<String, GameMenu.GameConnector> connectors,
        final Path dataDir
    ) {
        MinestomCanvas.install(events);
        final var store = new SettingsStore(dataDir.resolve("settings"));
        final var menu = new GameMenu(config, connectors, store);

        final var menuCommand = new Command("menu");
        menuCommand.setDefaultExecutor((sender, context) -> {
            if (sender instanceof Player player) {
                MinestomCanvas.open(new Canvas(menu), player);
            }
        });
        final var settingsCommand = new Command("settings");
        settingsCommand.setDefaultExecutor((sender, context) -> {
            if (sender instanceof Player player) {
                MinestomCanvas.open(new Canvas(new SettingsMenu(menu, store)), player);
            }
        });
        final var helpCommand = new Command("help");
        helpCommand.setDefaultExecutor((sender, context) -> {
            if (sender instanceof Player player) {
                final var lang = new SettingsStore(dataDir.resolve("settings"))
                    .load(player.getUuid()).language();
                player.sendMessage(Component.text(
                    eu.gangui.hub.text.Messages.raw(lang, "help.commands"),
                    net.kyori.adventure.text.format.TextColor.color(0xA6AEC2)));
            }
        });
        final var profileCommand = new Command("profile");
        var targetArg = net.minestom.server.command.builder.arguments.ArgumentType.Word("player");
        profileCommand.setDefaultExecutor((sender, context) -> {
            if (sender instanceof Player player) {
                var lang = HubWelcome.langOf(player);
                player.sendMessage(ChatFormat.profileCard(HubWelcome.rankOf(player), HubTexts.INSTANCE, HubTexts.lang(lang),
                    player.getUsername()));
            }
        });
        profileCommand.addSyntax((sender, context) -> {
            if (sender instanceof Player player) {
                String wanted = context.get(targetArg);
                Player online = MinecraftServer.getConnectionManager().getOnlinePlayerByUsername(wanted);
                var lang = HubWelcome.langOf(player);
                if (online == null) {
                    player.sendMessage(Messages.get(lang, "profile.unknown", wanted));
                    return;
                }
                player.sendMessage(ChatFormat.profileCard(HubWelcome.rankOf(online), HubTexts.INSTANCE, HubTexts.lang(lang),
                    online.getUsername()));
            }
        }, targetArg);
        commands.register(menuCommand, settingsCommand, helpCommand, profileCommand);
        installBugrep(commands, events, dataDir);
        return menu;
    }

    /**
     * /bug reports: scope/type GUIs, anvil title, chat details, recap,
     * GitHub send plus local queue fallback. Own GUI table, so Canvas
     * menus are untouched: only our ids cancel clicks.
     */
    static void installBugrep(
        final CommandManager commands,
        final EventNode<Event> events,
        final Path dataDir
    ) {
        final var bugGui = new ConcurrentHashMap<UUID, String>();
        AnvilInput.bind(new AnvilInput.Env(HubWelcome::langOf, bugGui));
        commands.register(BugrepModule.command(new BugrepModule.Env(HubWelcome::langOf, bugGui,
            uuid -> "\u2014", uuid -> "hub", uuid -> "hub",
            () -> dataDir, HubModule::bugrepAdminOf)));
        events.addListener(InventoryPreClickEvent.class, event -> {
            if (!(event.getPlayer() instanceof Player player)) return;
            String id = bugGui.get(player.getUuid());
            if (id == null) return;
            event.setCancelled(true);
            if (GuiFrame.isDeco(event.getClickedItem())) return;
            if (AnvilInput.onGuiClick(player, id, event.getSlot())) return;
            if (BugrepModule.onGuiClick(player, id, event.getSlot())) return;
            player.closeInventory();
            bugGui.remove(player.getUuid());
        });
        events.addListener(InventoryCloseEvent.class, event -> {
            if (event.getPlayer() instanceof Player player && event.getNewInventory() == null) {
                if (!AnvilInput.onClose(player)) bugGui.remove(player.getUuid());
            }
        });
        events.addListener(PlayerAnvilInputEvent.class, event -> {
            if (event.getPlayer() instanceof Player player) {
                AnvilInput.onAnvilInput(player, event.getInput());
            }
        });
    }

    /** /bug admin check: online rank with administrate rights skips the send cooldown. */
    static boolean bugrepAdminOf(final UUID uuid) {
        Player online = MinecraftServer.getConnectionManager().getOnlinePlayerByUuid(uuid);
        return online != null && HubWelcome.rankOf(online).canAdministrate();
    }

    /** Ready-made hub config: Rush, Hunger Games and Combats, labels + description keys. */
    public static HubConfig ganguiConfig() {
        return new HubConfig(
            Component.text("Gangui"),
            List.of(
                new HubConfig.GameEntry("rush", Component.text("Rush"),
                    "menu.game.rush.desc"),
                new HubConfig.GameEntry("hg", Component.text("Hunger Games"),
                    "menu.game.hg.desc"),
                new HubConfig.GameEntry("combats", Component.text("Combats"),
                    "menu.game.combats.desc")));
    }
}
