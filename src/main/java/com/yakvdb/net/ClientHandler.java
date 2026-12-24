package com.yakvdb.net;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketException;
import java.util.function.Function;

public final class ClientHandler {
    private static final int MAX_FRAME_BYTES = 1_048_576;

    private final Function<byte[], byte[]> dispatch;

    public ClientHandler(Function<byte[], byte[]> dispatch) {
        this.dispatch = dispatch;
    }

    public void handle(Socket socket) {
        try (socket;
             var in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
             var out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()))) {

            socket.setTcpNoDelay(true);

            while (true) {
                int length;
                try {
                    length = in.readInt();
                } catch (EOFException eof) {
                    break; // clean client disconnect
                }

                if (length <= 0 || length > MAX_FRAME_BYTES) {
                    throw new IOException("Invalid frame length: " + length);
                }

                byte[] payload = in.readNBytes(length);
                if (payload.length < length) {
                    break; // truncated before EOF
                }

                byte[] response = dispatch.apply(payload);
                out.writeInt(response.length);
                out.write(response);
                out.flush();
            }
        } catch (SocketException ignored) {
            // reset/aborted connection
        } catch (IOException e) {
            // log per-connection failure; do not crash the server loop
        }
    }
}
