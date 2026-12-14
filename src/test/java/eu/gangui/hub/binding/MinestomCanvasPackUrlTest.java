package eu.gangui.hub.binding;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MinestomCanvasPackUrlTest {

    private static final String EXPECTED_URL =
        "https://github.com/djeel/hub/releases/download/network-1/canvas-pack.zip";

    @Test
    void canvasPackUsesPublishedNetworkRelease() throws ReflectiveOperationException {
        final var packUrl = MinestomCanvas.class.getDeclaredField("PACK_URL");
        packUrl.setAccessible(true);
        assertEquals(EXPECTED_URL, packUrl.get(null));
    }
}
