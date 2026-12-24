package com.yakvdb;

import com.yakvdb.net.ClientHandler;
import com.yakvdb.net.TcpServer;

public class App {
    public static void main(String[] args) throws Exception {
        String host = System.getenv().getOrDefault("HOST", TcpServer.DEFAULT_HOST);
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "5000"));

        ClientHandler handler = new ClientHandler(payload -> payload);
        TcpServer server = new TcpServer(host, port, handler);

        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
        server.start();
    }
}
