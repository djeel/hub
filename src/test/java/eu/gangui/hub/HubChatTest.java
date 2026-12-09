package eu.gangui.hub;

import com.google.gson.JsonParser;
import eu.gangui.common.rank.ChatFormat;
import eu.gangui.common.rank.Rank;
import eu.gangui.common.rank.RankStore;
import eu.gangui.common.rank.TierLadder;
import eu.gangui.hub.text.HubTexts;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.event.GlobalEventHandler;
import net.minestom.server.event.player.PlayerChatEvent;
import net.minestom.server.network.packet.server.common.PluginMessagePacket;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hub chat is emitted once to Gate, which owns network-wide delivery. */
@EnvTest
final class HubChatTest {

	@Test
	void ordinaryChatCancelsLocalBroadcastAndForwardsFormattedEnvelopeOnce(
		Env env, @TempDir Path dir) throws Exception {
		var instance = env.createEmptyInstance();
		var connection = env.createConnection();
		var player = connection.connect(instance, new Pos(0.5, 65, 0.5));
		Field ranks = HubWelcome.class.getDeclaredField("ranks");
		ranks.setAccessible(true);
		Object originalRanks = ranks.get(null);
		try {
			var store = new RankStore(dir.resolve("ranks.json"), "");
			store.setRank(player.getUuid(), Rank.MOD);
			ranks.set(null, store);
			var packets = connection.trackIncoming(PluginMessagePacket.class);
			var events = new GlobalEventHandler();
			HubWelcome.install(events);
			String raw = "salut é ☃ <bold> & \"literal\"";
			var chat = new PlayerChatEvent(player, List.of(player), raw);
			var originalFormat = chat.getFormattedMessage();
			events.call(chat);

			assertTrue(chat.isCancelled());
			assertEquals(originalFormat, chat.getFormattedMessage());
			var sent = packets.collect();
			assertEquals(1, sent.size());
			assertEquals("gangui:chat", sent.getFirst().channel());
			var envelope = JsonParser.parseString(new String(sent.getFirst().data(),
				StandardCharsets.UTF_8)).getAsJsonObject();
			assertEquals(3, envelope.size());
			assertEquals(1, envelope.get("v").getAsInt());
			assertEquals(raw, envelope.get("text").getAsString());
			var line = envelope.getAsJsonObject("line");
			var formatted = GsonComponentSerializer.gson().deserializeFromTree(line);
			assertEquals(ChatFormat.line(Rank.MOD, TierLadder.Tier.UNRANKED,
				HubTexts.INSTANCE, HubTexts.lang(HubWelcome.langOf(player)),
				player.getUsername(), raw), formatted);
			String plain = PlainTextComponentSerializer.plainText().serialize(formatted);
			assertTrue(plain.startsWith("MOD "));
			assertFalse(plain.contains("[HT"));
			assertTrue(plain.endsWith(raw));
			assertTrue(line.toString().toLowerCase(Locale.ROOT).contains("#ffa26e"));
		} finally {
			ranks.set(null, originalRanks);
			player.remove();
			env.destroyInstance(instance);
		}
	}
}
