package sorald.sonar;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SonarLintEngineDownloadTest {
    private static final byte[] CONTENT = "plugin content".getBytes();

    @TempDir File tempDir;
    private final AtomicInteger requests = new AtomicInteger();
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void download_succeeds_whenServerRecoversFromFailure() throws IOException {
        serve(1, false);
        Path destination = tempDir.toPath().resolve("plugin.jar");

        SonarLintEngine.downloadWithRetries(url(), destination);

        assertEquals(2, requests.get());
        assertArrayEquals(CONTENT, Files.readAllBytes(destination));
        assertEquals(1, tempDir.list().length);
    }

    @Test
    void download_leavesNoFileBehind_whenResponseIsAlwaysTruncated() {
        serve(Integer.MAX_VALUE, true);
        Path destination = tempDir.toPath().resolve("plugin.jar");

        assertThrows(
                IOException.class, () -> SonarLintEngine.downloadWithRetries(url(), destination));

        assertEquals(0, tempDir.list().length);
    }

    /** Fail the first requests, with either a truncated body or a 503, and then succeed. */
    private void serve(int failures, boolean truncate) {
        server.createContext(
                "/",
                exchange -> {
                    boolean fail = requests.incrementAndGet() <= failures;
                    if (fail && !truncate) {
                        exchange.sendResponseHeaders(503, -1);
                    } else {
                        exchange.sendResponseHeaders(200, CONTENT.length);
                        exchange.getResponseBody().write(CONTENT, 0, fail ? 3 : CONTENT.length);
                    }
                    exchange.close();
                });
    }

    private URL url() throws IOException {
        return new URL(
                "http", server.getAddress().getHostString(), server.getAddress().getPort(), "/");
    }
}
