package com.yakvdb.net;

import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class TcpServerIntegrationTest {

    @Test
    void servesConcurrentClientsOverTcpAndStopsCleanly() throws Exception {
        var handler = new ClientHandler(payload -> payload);
        var server = new TcpServer(0, handler);
        var serverThread = Thread.ofVirtual().start(() -> {
            try {
                server.start();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            int port = awaitBoundPort(server);

            Callable<byte[]> clientCall = () -> {
                byte[] payload = "PING".getBytes(StandardCharsets.UTF_8);
                try (var socket = new Socket("127.0.0.1", port)) {
                    socket.setSoTimeout(3_000);
                    var out = new DataOutputStream(socket.getOutputStream());
                    out.writeInt(payload.length);
                    out.write(payload);
                    out.flush();

                    var in = new DataInputStream(socket.getInputStream());
                    int len = in.readInt();
                    return in.readNBytes(len);
                }
            };

            try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
                var f1 = pool.submit(clientCall);
                var f2 = pool.submit(clientCall);
                assertArrayEquals("PING".getBytes(StandardCharsets.UTF_8), f1.get());
                assertArrayEquals("PING".getBytes(StandardCharsets.UTF_8), f2.get());
            } finally {
                server.stop();
                serverThread.join(Duration.ofSeconds(3));
            }
        });
    }

    private static int awaitBoundPort(TcpServer server) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(2).toNanos();
        while (System.nanoTime() < deadline) {
            int port = server.getLocalPort();
            if (port > 0) {
                return port;
            }
            Thread.onSpinWait();
            Thread.sleep(10);
        }
        throw new IllegalStateException("TcpServer did not bind to an ephemeral port in time");
    }
}
