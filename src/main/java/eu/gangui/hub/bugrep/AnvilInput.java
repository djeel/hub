package eu.gangui.hub.bugrep;

import eu.gangui.hub.settings.HubSettings;
import eu.gangui.hub.text.Messages;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Player;
import net.minestom.server.inventory.Inventory;
import net.minestom.server.inventory.InventoryType;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;

/**
 * Reusable anvil text prompt: PAPER on slot 0 showing the invite, the
 * rename field as the text source, confirm by clicking the slot 2
 * result, cancel by closing. Pure validation lives in {@link Kind}
 * and {@link Pending#confirmError()} so unit tests cover it without a
 * server; the module only binds the env and forwards the three
 * listener hooks.
 */
public final class AnvilInput {

	/** GUI id prefix of an open prompt (the shared GUI table carries {@code anvil:<kind>}). */
	public static final String PREFIX = "anvil:";

	/** Printable run: no control chars, no section sign (MiniMessage marker). */
	public static final Pattern PRINTABLE = Pattern.compile("^[^\\p{Cntrl}\u00a7]+$");

	/** Slug charset (lowercase, digits, dashes). */
	public static final Pattern SLUG = Pattern.compile("^[a-z0-9]([a-z0-9-]{1,30}[a-z0-9])?$");

	/** Player-name charset. */
	public static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9_]+$");

	/**
	 * One prompt shape: blank floor, length cap and charset. The report
	 * title anvil stays loose (3..280 printable): the domain gate
	 * ({@code bug.title.range}, 5..80) applies on confirm and reopens
	 * the anvil with the typed text kept.
	 */
	public enum Kind {
		REPORT(3, 280, AnvilInput.PRINTABLE),
		TEXT(0, 120, AnvilInput.PRINTABLE),
		USERNAME(1, 16, AnvilInput.USERNAME);

		private final int min;
		private final int max;
		private final Pattern charset;

		Kind(int min, int max, Pattern charset) {
			this.min = min;
			this.max = max;
			this.charset = charset;
		}

		/** Blank floor of this prompt (0 means blank is accepted). */
		public int min() {
			return min;
		}

		/** Length cap of this prompt. */
		public int max() {
			return max;
		}

		/** Charset of this prompt. */
		public Pattern charset() {
			return charset;
		}
	}

	/** Engine backend bound once by the module install (one statement at the bind site). */
	public record Env(Function<Player, HubSettings.Language> langOf, Map<UUID, String> gui) {
	}

	/**
	 * One open prompt: its shape, title key, last typed text and the
	 * success/cancel continuations. The text defaults to the initial
	 * value, then tracks {@code PlayerAnvilInputEvent} inputs.
	 */
	public record Pending(UUID player, Kind kind, String titleKey, String text,
		BiConsumer<Player, String> onConfirm, Consumer<Player> onCancel) {

		/** I18n key of the refusal for the current text, null when it passes. */
		public String confirmError() {
			return check(kind, text);
		}

		Pending withText(String next) {
			return new Pending(player, kind, titleKey, next == null ? "" : next, onConfirm, onCancel);
		}
	}

	private static volatile Env backend;
	private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();

	private AnvilInput() {
	}

	/** Binds the engine backend plus the shared GUI table. Returns the env. */
	public static Env bind(Env env) {
		backend = env;
		return env;
	}

	static Env backend() {
		Env seen = backend;
		if (seen == null) throw new IllegalStateException("AnvilInput backend is not bound");
		return seen;
	}

	/**
	 * I18n key of the refusal for {@code text} under {@code kind}, null
	 * when it passes. Pure: blank, too short, too long, charset, in
	 * that order ({@code anvil.input.empty/short/long/charset}).
	 */
	public static String check(Kind kind, String text) {
		if (kind == null) throw new IllegalArgumentException("kind is required");
		String trimmed = text == null ? "" : text.trim();
		if (trimmed.isEmpty()) return kind.min == 0 ? null : "anvil.input.empty";
		if (trimmed.length() < kind.min) return "anvil.input.short";
		if (trimmed.length() > kind.max) return "anvil.input.long";
		if (!kind.charset.matcher(trimmed).matches()) return "anvil.input.charset";
		return null;
	}

	/** Normalized prompt text (trimmed). */
	public static String normalized(Kind kind, String text) {
		if (kind == null) throw new IllegalArgumentException("kind is required");
		String trimmed = text == null ? "" : text.trim();
		return trimmed;
	}

	/**
	 * Opens the anvil prompt: PAPER invite on slot 0 (prefilled with the
	 * initial text when set), confirm result on slot 2. Closing without
	 * confirming runs {@code onCancel}; clicking slot 2 validates and
	 * either reopens with the refusal or closes and runs
	 * {@code onConfirm} with the normalized text.
	 */
	public static void open(Player player, Kind kind, String titleKey, String initial,
		BiConsumer<Player, String> onConfirm, Consumer<Player> onCancel) {
		if (player == null) throw new IllegalArgumentException("player is required");
		if (kind == null) throw new IllegalArgumentException("kind is required");
		if (titleKey == null || titleKey.isBlank()) throw new IllegalArgumentException("titleKey is required");
		if (onConfirm == null) throw new IllegalArgumentException("onConfirm is required");
		Env env = backend();
		HubSettings.Language lang = env.langOf().apply(player);
		String start = initial == null ? "" : initial.trim();
		PENDING.put(player.getUuid(), new Pending(player.getUuid(), kind, titleKey, start, onConfirm, onCancel));
		Inventory gui = new Inventory(InventoryType.ANVIL, Messages.get(lang, titleKey));
		String invite = start.isEmpty() ? Messages.raw(lang, "anvil.invite") : start;
		gui.setItemStack(0, ItemStack.of(Material.PAPER)
			.with(DataComponents.CUSTOM_NAME, Messages.get(lang, "anvil.slot.name", invite))
			.with(DataComponents.LORE, java.util.List.of(Messages.get(lang, "anvil.slot.lore"))));
		gui.setItemStack(2, ItemStack.of(Material.EMERALD)
			.with(DataComponents.CUSTOM_NAME, Messages.get(lang, "anvil.confirm.name"))
			.with(DataComponents.LORE, java.util.List.of(Messages.get(lang, "anvil.confirm.lore"))));
		env.gui().put(player.getUuid(), PREFIX + kind.name().toLowerCase(Locale.ROOT));
		player.openInventory(gui);
	}

	/** Pending prompt of one player, if any. */
	public static java.util.Optional<Pending> pendingOf(UUID player) {
		if (player == null) return java.util.Optional.empty();
		return java.util.Optional.ofNullable(PENDING.get(player));
	}

	/** Drops the pending prompt without running any continuation (quit path). */
	public static void drop(UUID player) {
		if (player != null) PENDING.remove(player);
	}

	/**
	 * Rename-field hook: tracks the typed text on the pending prompt.
	 * Returns true when the input was consumed.
	 */
	public static boolean onAnvilInput(Player player, String input) {
		if (player == null) return false;
		Pending pending = PENDING.get(player.getUuid());
		if (pending == null) return false;
		String id;
		try {
			id = backend().gui().get(player.getUuid());
		} catch (IllegalStateException unbound) {
			return false;
		}
		if (id == null || !id.startsWith(PREFIX)) return false;
		PENDING.put(player.getUuid(), pending.withText(input == null ? "" : input));
		return true;
	}

	/**
	 * Click hook: consumes every click on the open prompt. Slot 2
	 * confirms (refusal reopens, success closes and continues), other
	 * slots are ignored. Returns true when the click was handled.
	 */
	public static boolean onGuiClick(Player player, String id, int slot) {
		if (id == null || !id.startsWith(PREFIX)) return false;
		Env env;
		try {
			env = backend();
		} catch (IllegalStateException unbound) {
			return true;
		}
		Pending pending = PENDING.get(player.getUuid());
		if (pending == null) {
			player.closeInventory();
			env.gui().remove(player.getUuid());
			return true;
		}
		if (slot != 2) return true;
		String refusal = pending.confirmError();
		HubSettings.Language lang = env.langOf().apply(player);
		if (refusal != null) {
			player.sendMessage(
				Messages.get(lang, refusal, pending.kind.min(), pending.kind.max()));
			open(player, pending.kind, pending.titleKey, pending.text, pending.onConfirm, pending.onCancel);
			return true;
		}
		PENDING.remove(player.getUuid());
		player.closeInventory();
		env.gui().remove(player.getUuid());
		pending.onConfirm.accept(player, normalized(pending.kind, pending.text));
		return true;
	}

	/**
	 * Close hook: a prompt closed without confirming is a cancel. Call
	 * only when the close carries no replacement inventory (plain
	 * close, not a screen switch). Removes the pending prompt first so
	 * the cancel continuation cannot loop back into it. Returns true
	 * when a prompt was cancelled (the caller must then keep, not
	 * clear, the GUI table: the cancel continuation reopens the parent
	 * screen and re-registers its own id).
	 */
	public static boolean onClose(Player player) {
		if (player == null) return false;
		Pending pending = PENDING.remove(player.getUuid());
		if (pending == null) return false;
		if (pending.onCancel != null) pending.onCancel.accept(player);
		return true;
	}
}
