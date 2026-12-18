package net.kdt.pojavlaunch.tenkaichi;

import net.kdt.pojavlaunch.Tools;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public final class TenkaichiServerPing {
    public static final class Status {
        public boolean online = false;
        public String host = TenkaichiConfig.SERVER_HOST;
        public int port = TenkaichiConfig.SERVER_PORT;
        public int playersOnline = 0;
        public int playersMax = TenkaichiConfig.SERVER_MAX_PLAYERS;
        public String version = TenkaichiConfig.MC_VERSION;
        public long latencyMs = -1;
    }

    public interface Callback {
        void onResult(Status status);
    }

    private TenkaichiServerPing() {}

    public static void pingAsync(Callback callback) {
        new Thread(() -> {
            Status s = ping(TenkaichiConfig.SERVER_HOST, TenkaichiConfig.SERVER_PORT, 3500);
            if (callback != null) {
                Tools.runOnUiThread(() -> callback.onResult(s));
            }
        }, "TenkaichiPing").start();
    }

    public static Status ping(String host, int port, int timeoutMs) {
        Status status = new Status();
        status.host = host;
        status.port = port;
        long start = System.currentTimeMillis();

        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            socket.setSoTimeout(timeoutMs);

            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            DataInputStream in = new DataInputStream(socket.getInputStream());

            // Handshake packet (protocol 763 = 1.20.1, next state 1 = status)
            ByteArrayOutputStream handshakeBody = new ByteArrayOutputStream();
            writeVarInt(handshakeBody, 0x00);
            writeVarInt(handshakeBody, 763);
            byte[] hostBytes = host.getBytes(StandardCharsets.UTF_8);
            writeVarInt(handshakeBody, hostBytes.length);
            handshakeBody.write(hostBytes);
            handshakeBody.write((port >> 8) & 0xFF);
            handshakeBody.write(port & 0xFF);
            writeVarInt(handshakeBody, 1);

            byte[] hs = handshakeBody.toByteArray();
            writeVarInt(out, hs.length);
            out.write(hs);

            // Status request packet
            out.writeByte(0x01);
            out.writeByte(0x00);
            out.flush();

            // Read response
            readVarInt(in); // packet length
            int packetId = readVarInt(in);
            if (packetId != 0x00) return status;

            int jsonLen = readVarInt(in);
            if (jsonLen <= 0 || jsonLen > 1024 * 512) return status;
            byte[] jsonBytes = new byte[jsonLen];
            in.readFully(jsonBytes);

            JSONObject json = new JSONObject(new String(jsonBytes, StandardCharsets.UTF_8));
            JSONObject players = json.optJSONObject("players");
            JSONObject version = json.optJSONObject("version");

            status.online = true;
            status.latencyMs = Math.max(1L, System.currentTimeMillis() - start);
            status.playersOnline = players != null ? players.optInt("online", 0) : 0;
            status.playersMax = players != null ? players.optInt("max", TenkaichiConfig.SERVER_MAX_PLAYERS) : TenkaichiConfig.SERVER_MAX_PLAYERS;
            status.version = version != null ? version.optString("name", TenkaichiConfig.MC_VERSION) : TenkaichiConfig.MC_VERSION;
        } catch (Throwable ignored) {
            status.online = false;
            status.latencyMs = -1;
        }
        return status;
    }

    private static void writeVarInt(ByteArrayOutputStream out, int value) {
        int v = value;
        do {
            int temp = v & 0x7F;
            v >>>= 7;
            if (v != 0) temp |= 0x80;
            out.write(temp);
        } while (v != 0);
    }

    private static void writeVarInt(DataOutputStream out, int value) throws IOException {
        int v = value;
        do {
            int temp = v & 0x7F;
            v >>>= 7;
            if (v != 0) temp |= 0x80;
            out.writeByte(temp);
        } while (v != 0);
    }

    private static int readVarInt(DataInputStream in) throws IOException {
        int numRead = 0;
        int result = 0;
        byte read;
        do {
            read = in.readByte();
            int value = (read & 0x7F);
            result |= (value << (7 * numRead));
            numRead++;
            if (numRead > 5) throw new IOException("VarInt too big");
        } while ((read & 0x80) != 0);
        return result;
    }
}
