package com.yakvdb.net;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class TcpServer  {
    public static final String DEFAULT_HOST = "127.0.0.1";

    private final String host;
    private final int port;
    private final ClientHandler handler;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile ServerSocket serverSocket;

    public TcpServer(int port, ClientHandler handler) {
        this(DEFAULT_HOST, port, handler);
    }

    public TcpServer(String host, int port, ClientHandler handler) {
            this.host = (host == null || host.isBlank()) ? DEFAULT_HOST : host;
            this.port = port;
            this.handler = handler;
        }

    int getLocalPort() {
        ServerSocket socket = serverSocket;
        return socket != null ? socket.getLocalPort() : port;
    }

    public void start() throws IOException {
        running.set(true);
        try (ServerSocket server = new ServerSocket()) {
            serverSocket = server;
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(host, port));
            System.out.println("TCP server listening on " + host + ":" + port);

            try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                while (running.get()) {
                    Socket client = server.accept();
                    executor.submit(() -> handler.handle(client));
                }
            }
        } catch (SocketException e) {
            if (running.get()) throw e; // unexpected bind/accept failure
        }
    }

    public void stop() {
        running.set(false);
        ServerSocket socket = serverSocket;
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {}
        }
    }

}
