package com.yakvdb.net;

import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class ClientHandlerTest {

    private record SocketPair(ServerSocket server, Socket serverSide, Socket clientSide) implements AutoCloseable {
        static SocketPair open() throws IOException {
            var server = new ServerSocket(0);
            var client = new Socket("127.0.0.1", server.getLocalPort());
            var serverSide = server.accept();
            return new SocketPair(server, serverSide, client);
        }

        @Override
        public void close() throws IOException {
            clientSide.close();
            serverSide.close();
            server.close();
        }
    }

    @Test
    void dispatchesValidFrameAndWritesLengthPrefixedResponse() throws Exception {
        var calls = new AtomicInteger();
        var handler = new ClientHandler(payload -> {
            calls.incrementAndGet();
            return ("ACK:" + new String(payload, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
        });

        assertTimeoutPreemptively(Duration.ofSeconds(3), () -> {
            try (var pair = SocketPair.open();
                 var exec = Executors.newVirtualThreadPerTaskExecutor()) {

                var handlerTask = exec.submit(() -> handler.handle(pair.serverSide()));

                try (var client = pair.clientSide()) {
                    var out = new DataOutputStream(client.getOutputStream());
                    byte[] payload = "SET k v".getBytes(StandardCharsets.UTF_8);
                    out.writeInt(payload.length);
                    out.write(payload);
                    out.flush();

                    var in = new DataInputStream(client.getInputStream());
                    int respLen = in.readInt();
                    byte[] resp = in.readNBytes(respLen);

                    assertArrayEquals("ACK:SET k v".getBytes(StandardCharsets.UTF_8), resp);
                }

                handlerTask.get();
            }
        });

        assertEquals(1, calls.get());
    }

    @Test
    void closesConnectionWithoutDispatchingOnInvalidLength() throws Exception {
        var calls = new AtomicInteger();
        var handler = new ClientHandler(payload -> {
            calls.incrementAndGet();
            return payload;
        });

        assertTimeoutPreemptively(Duration.ofSeconds(3), () -> {
            try (var pair = SocketPair.open();
                 var exec = Executors.newVirtualThreadPerTaskExecutor()) {

                var handlerTask = exec.submit(() -> handler.handle(pair.serverSide()));

                try (var client = pair.clientSide()) {
                    var out = new DataOutputStream(client.getOutputStream());
                    out.writeInt(0);
                    out.flush();

                    var in = new DataInputStream(client.getInputStream());
                    assertEquals(-1, in.read());
                }

                handlerTask.get();
            }
        });

        assertEquals(0, calls.get());
    }

    @Test
    void exitsCleanlyOnTruncatedFrame() throws Exception {
        var calls = new AtomicInteger();
        var handler = new ClientHandler(payload -> {
            calls.incrementAndGet();
            return payload;
        });

        assertTimeoutPreemptively(Duration.ofSeconds(3), () -> {
            try (var pair = SocketPair.open();
                 var exec = Executors.newVirtualThreadPerTaskExecutor()) {

                var handlerTask = exec.submit(() -> handler.handle(pair.serverSide()));

                try (var client = pair.clientSide()) {
                    var out = new DataOutputStream(client.getOutputStream());
                    out.writeInt(10);
                    out.write(new byte[]{1, 2, 3}); // shorter than declared length
                    out.flush();
                }

                handlerTask.get();
            }
        });

        assertEquals(0, calls.get());
    }
}
