package eu.gangui.hub.text;

import com.sun.net.httpserver.HttpServer;
import eu.gangui.hub.settings.HubSettings;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** LangSync contract: hub/ URLs, clamp, parse, ETag/304, overlay, fallback. */
final class LangSyncTest {

	@AfterEach
	void restoreEmbedded() {
		Messages.resetToEmbedded();
	}

	@Test
	void rawUrlPointsAtHubFolder() {
		assertEquals("https://raw.githubusercontent.com/djeel/gangui-lang/main/hub/fr.properties",
			LangSync.rawUrl("https://github.com/djeel/gangui-lang", "main",
				HubSettings.Language.FR));
		assertEquals("https://raw.githubusercontent.com/djeel/gangui-lang/main/hub/en.properties",
			LangSync.rawUrl("https://github.com/djeel/gangui-lang/", "main",
				HubSettings.Language.EN));
		assertEquals("https://raw.githubusercontent.com/djeel/gangui-lang/main/hub/fr.properties",
			LangSync.rawUrl("https://github.com/djeel/gangui-lang.git", "main",
				HubSettings.Language.FR));
		assertNull(LangSync.rawUrl("https://example.com/djeel/gangui-lang", "main",
			HubSettings.Language.FR));
		assertNull(LangSync.rawUrl("https://github.com/djeel", "main",
			HubSettings.Language.FR));
		assertNull(LangSync.rawUrl("", "main", HubSettings.Language.FR));
		assertNull(LangSync.rawUrl("https://github.com/djeel/gangui-lang", "bad branch!",
			HubSettings.Language.FR));
	}

	@Test
	void configEnabledNeedsSupportedRepo() {
		assertTrue(new LangSync.Config(
			"https://github.com/djeel/gangui-lang", "main", 30).enabled());
		assertFalse(new LangSync.Config("", "main", 30).enabled());
		assertFalse(new LangSync.Config("https://example.com/x", "main", 30).enabled());
	}

	@Test
	void clampIntervalKeepsPollShortButCheap() {
		assertEquals(30, LangSync.clampInterval(30));
		assertEquals(15, LangSync.clampInterval(5));
		assertEquals(15, LangSync.clampInterval(-1));
		assertEquals(3600, LangSync.clampInterval(99999));
	}

	@Test
	void parseBundleLoadsUtf8AndRejectsEmpty() throws Exception {
		Properties props = LangSync.parseBundle("a=é\n".getBytes(StandardCharsets.UTF_8));
		assertEquals("é", props.getProperty("a"));
		assertThrows(IOException.class, () -> LangSync.parseBundle(new byte[0]));
		assertThrows(IOException.class, () -> LangSync.parseBundle(null));
	}

	@Test
	void disabledSyncPollsNothing() {
		LangSync sync = LangSync.disabled();
		LangSync.Result result = sync.poll();
		assertEquals(LangSync.Outcome.DISABLED, result.outcome());
		assertTrue(sync.describe().startsWith("disabled"));
		sync.stop();
	}

	@Test
	void pollAppliesThenHonoursEtag() throws Exception {
		AtomicReference<String> fr = new AtomicReference<>("greet=Bonjour\n");
		AtomicReference<String> en = new AtomicReference<>("greet=Hello\n");
		AtomicInteger hits = new AtomicInteger();
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			hits.incrementAndGet();
			String path = exchange.getRequestURI().getPath();
			String body = path.contains("fr.") ? fr.get() : en.get();
			String etag = Integer.toHexString(body.hashCode());
			String sent = exchange.getRequestHeaders().getFirst("If-None-Match");
			byte[] out = body.getBytes(StandardCharsets.UTF_8);
			if (etag.equals(sent)) {
				exchange.sendResponseHeaders(304, -1);
			} else {
				exchange.getResponseHeaders().add("ETag", etag);
				exchange.sendResponseHeaders(200, out.length);
				exchange.getResponseBody().write(out);
			}
			exchange.close();
		});
		server.start();
		try {
			String base = "http://127.0.0.1:" + server.getAddress().getPort();
			LangSync sync = new LangSync(
				new LangSync.Config("https://github.com/djeel/gangui-lang", "main", 30),
				lang -> base + "/" + lang.code() + ".properties");
			try {
				LangSync.Result first = sync.poll();
				assertEquals(LangSync.Outcome.APPLIED, first.outcome());
				assertEquals("Bonjour", Messages.raw(HubSettings.Language.FR, "greet"));
				LangSync.Result second = sync.poll();
				assertEquals(LangSync.Outcome.NOT_MODIFIED, second.outcome());
				fr.set("greet=Salut\n");
				LangSync.Result third = sync.poll();
				assertEquals(LangSync.Outcome.APPLIED, third.outcome());
				assertEquals("Salut", Messages.raw(HubSettings.Language.FR, "greet"));
			} finally {
				sync.stop();
			}
		} finally {
			server.stop(0);
		}
	}

	@Test
	void pollFailureKeepsLiveBundles() throws Exception {
		AtomicInteger status = new AtomicInteger(500);
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			byte[] out = "greet=Hi\n".getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(status.get(), out.length);
			exchange.getResponseBody().write(out);
			exchange.close();
		});
		server.start();
		try {
			String base = "http://127.0.0.1:" + server.getAddress().getPort();
			LangSync sync = new LangSync(
				new LangSync.Config("https://github.com/djeel/gangui-lang", "main", 30),
				lang -> base + "/" + lang.code() + ".properties");
			try {
				assertEquals(LangSync.Outcome.FAILED, sync.poll().outcome());
				assertNotNull(Messages.raw(HubSettings.Language.FR, "welcome.body"));
				status.set(200);
				assertEquals(LangSync.Outcome.APPLIED, sync.poll().outcome());
				assertEquals("Hi", Messages.raw(HubSettings.Language.FR, "greet"));
			} finally {
				sync.stop();
			}
		} finally {
			server.stop(0);
		}
	}

	@Test
	void rateLimitParksPolling() throws Exception {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			exchange.sendResponseHeaders(429, -1);
			exchange.close();
		});
		server.start();
		try {
			String base = "http://127.0.0.1:" + server.getAddress().getPort();
			LangSync sync = new LangSync(
				new LangSync.Config("https://github.com/djeel/gangui-lang", "main", 30),
				lang -> base + "/" + lang.code() + ".properties");
			try {
				assertEquals(LangSync.Outcome.BACKED_OFF, sync.poll().outcome());
				assertEquals(LangSync.Outcome.BACKED_OFF, sync.poll().outcome());
			} finally {
				sync.stop();
			}
		} finally {
			server.stop(0);
		}
	}

	@Test
	void overlayKeepsEmbeddedKeysMissingRemotely() throws Exception {
		Properties fr = new Properties();
		fr.setProperty("welcome.body", "Distant");
		Messages.applyOverrides(Map.of(HubSettings.Language.FR, fr));
		assertEquals("Distant", Messages.raw(HubSettings.Language.FR, "welcome.body"));
		assertFalse(Messages.raw(HubSettings.Language.FR, "hub.join").startsWith("<red>"));
		Messages.resetToEmbedded();
		assertFalse(Messages.raw(HubSettings.Language.FR, "welcome.body").equals("Distant"));
	}
}