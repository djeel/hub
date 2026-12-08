package eu.gangui.hub;

import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.event.GlobalEventHandler;
import net.minestom.server.event.player.PlayerChatEvent;
import net.minestom.server.network.packet.server.common.PluginMessagePacket;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hub chat is emitted once to Gate, which owns network-wide delivery. */
@EnvTest
final class HubChatTest {

	@Test
	void ordinaryChatCancelsLocalBroadcastAndForwardsRawUtf8Once(Env env) {
		var instance = env.createEmptyInstance();
		var connection = env.createConnection();
		var player = connection.connect(instance, new Pos(0.5, 65, 0.5));
		try {
			var packets = connection.trackIncoming(PluginMessagePacket.class);
			var events = new GlobalEventHandler();
			HubWelcome.install(events);
			String raw = "salut é ☃";
			var chat = new PlayerChatEvent(player, List.of(player), raw);
			var originalFormat = chat.getFormattedMessage();
			events.call(chat);

			assertTrue(chat.isCancelled());
			assertEquals(originalFormat, chat.getFormattedMessage());
			var sent = packets.collect();
			assertEquals(1, sent.size());
			assertEquals("gangui:chat", sent.getFirst().channel());
			assertArrayEquals(raw.getBytes(StandardCharsets.UTF_8), sent.getFirst().data());
		} finally {
			player.remove();
			env.destroyInstance(instance);
		}
	}
}
