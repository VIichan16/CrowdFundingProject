
package org.example.socket;

import java.io.*;
import java.net.*;

final class DesktopConnection {
    private static final String SERVER_IP = "192.168.0.15";
    private static final int CONNECT_TIMEOUT_MS = 4000, READ_TIMEOUT_MS = 120000;
    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;
    private final int port;
    DesktopConnection(int port) { this.port = port; }
    Socket session() { return socket; }
    Packet exchange(int t, String body) throws IOException {
        try {
            if (socket == null) {
                socket = new Socket();
                socket.connect(new InetSocketAddress(SERVER_IP, port), CONNECT_TIMEOUT_MS);
                socket.setSoTimeout(READ_TIMEOUT_MS);
                in = new DataInputStream(socket.getInputStream());
                out = new DataOutputStream(socket.getOutputStream());
            }

            long started = System.nanoTime();
            System.out.printf("[CLIENT -> SERVER] TYPE=0x%02X CODE=0x00 LENGTH=%d%n", t, body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
            new Packet(t, Packet.REQUEST, body).write(out);
            Packet p = Packet.read(in);
            if(p != null) System.out.printf("[SERVER -> CLIENT] TYPE=0x%02X CODE=0x%02X LENGTH=%d RESULT=%s TIME=%.2f ms%n", p.type(), p.code(), p.body().getBytes(java.nio.charset.StandardCharsets.UTF_8).length, p.code()==Packet.SUCCESS?"SUCCESS":"ERROR", (System.nanoTime()-started)/1e6);

            if (p == null || p.type() != t) {
                throw new IOException("서버 연결이 종료되었거나 응답 형식이 다릅니다.");
            }

            return p;

        } catch (IOException e) {
            System.err.println("[CLIENT ERROR] " + e.getClass().getSimpleName());
            disconnect();
            throw e;
        }
    }
    void disconnect() {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {}
        }

        socket = null;
    }
}
