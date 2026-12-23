package com.frostysys.rnaplugin;

import android.content.Context;
import android.util.Base64;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.concurrent.atomic.AtomicInteger;

import javax.crypto.Cipher;

/**
 * Lightweight pure-Java TCP ADB client (CNXN/AUTH/OPEN/WRTE/OKAY/CLSE) for emergency TV recovery.
 * Stores an RSA-2048 keypair in filesDir so the TV remembers the pairing prompt after first approval.
 */
public final class AdbClient {

    private static final int CMD_CNXN = 0x4e584e43;
    private static final int CMD_AUTH = 0x48545541;
    private static final int CMD_OPEN = 0x4e45504f;
    private static final int CMD_OKAY = 0x59414b4f;
    private static final int CMD_CLSE = 0x45534c43;
    private static final int CMD_WRTE = 0x45545257;

    private static final int AUTH_TOKEN = 1;
    private static final int AUTH_SIGNATURE = 2;
    private static final int AUTH_RSAPUBLICKEY = 3;

    private static final int PROTOCOL_VERSION = 0x01000000;
    private static final int MAX_PAYLOAD = 4096;

    // DER DigestInfo prefix for SHA-1 (RFC 3447)
    private static final byte[] SHA1_DIGEST_INFO_PREFIX = new byte[]{
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
            0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
    };

    private static final String PRIV_FILE = "adb_rsa_priv.der";
    private static final String PUB_FILE = "adb_rsa_pub.der";

    private final Context appContext;
    private final AtomicInteger localIdGen = new AtomicInteger(1);
    private Socket socket;
    private DataInputStream in;
    private OutputStream out;
    private KeyPair keyPair;
    private volatile boolean connected = false;

    public interface StatusCallback {
        void onStatus(String message);
    }

    public AdbClient(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed() && socket.isConnected();
    }

    public synchronized void connect(String host, int port, StatusCallback cb) throws Exception {
        disconnect();
        ensureKeyPair();
        if (cb != null) cb.onStatus("Connecting to " + host + ":" + port + "...");

        Socket s = new Socket();
        s.connect(new InetSocketAddress(host, port), 8000);
        s.setSoTimeout(30000);
        this.socket = s;
        this.in = new DataInputStream(s.getInputStream());
        this.out = s.getOutputStream();

        byte[] banner = "host::rnaplugin-recovery\0".getBytes(StandardCharsets.UTF_8);
        sendPacket(CMD_CNXN, PROTOCOL_VERSION, MAX_PAYLOAD, banner);

        boolean sentPubKey = false;
        while (true) {
            AdbPacket pkt = readPacket();
            if (pkt.command == CMD_CNXN) {
                connected = true;
                String msg = new String(pkt.payload, StandardCharsets.UTF_8).replace("\0", "");
                if (cb != null) cb.onStatus("Connected: " + msg);
                return;
            } else if (pkt.command == CMD_AUTH && pkt.arg0 == AUTH_TOKEN) {
                if (!sentPubKey) {
                    byte[] sig = signAdbToken(pkt.payload, keyPair.getPrivate());
                    sendPacket(CMD_AUTH, AUTH_SIGNATURE, 0, sig);
                    sentPubKey = true;
                    if (cb != null) cb.onStatus("Authenticating with RSA signature...");
                } else {
                    byte[] adbPub = encodeAdbPublicKey((RSAPublicKey) keyPair.getPublic());
                    sendPacket(CMD_AUTH, AUTH_RSAPUBLICKEY, 0, adbPub);
                    if (cb != null) cb.onStatus("Accept the USB/Network Debugging prompt on your TV...");
                }
            } else if (pkt.command == CMD_CLSE) {
                disconnect();
                throw new IOException("ADB connection closed by remote host.");
            }
        }
    }

    public synchronized String execShell(String command) throws Exception {
        if (!isConnected()) {
            throw new IllegalStateException("Not connected to ADB.");
        }
        int localId = localIdGen.getAndIncrement();
        byte[] dest = ("shell:" + command + "\0").getBytes(StandardCharsets.UTF_8);
        sendPacket(CMD_OPEN, localId, 0, dest);

        int remoteId = -1;
        StringBuilder sb = new StringBuilder();
        while (true) {
            AdbPacket pkt = readPacket();
            if (pkt.arg1 != localId && pkt.command != CMD_CLSE) {
                continue;
            }
            if (pkt.command == CMD_OKAY) {
                if (remoteId == -1) {
                    remoteId = pkt.arg0;
                }
            } else if (pkt.command == CMD_WRTE) {
                if (remoteId == -1) {
                    remoteId = pkt.arg0;
                }
                if (pkt.payload.length > 0) {
                    sb.append(new String(pkt.payload, StandardCharsets.UTF_8));
                }
                sendPacket(CMD_OKAY, localId, remoteId, new byte[0]);
            } else if (pkt.command == CMD_CLSE) {
                if (remoteId != -1) {
                    try {
                        sendPacket(CMD_CLSE, localId, remoteId, new byte[0]);
                    } catch (Throwable ignored) {
                    }
                }
                break;
            }
        }
        return sb.toString();
    }

    public synchronized void disconnect() {
        connected = false;
        if (in != null) {
            try { in.close(); } catch (Throwable ignored) {}
            in = null;
        }
        if (out != null) {
            try { out.close(); } catch (Throwable ignored) {}
            out = null;
        }
        if (socket != null) {
            try { socket.close(); } catch (Throwable ignored) {}
            socket = null;
        }
    }

    private void ensureKeyPair() throws Exception {
        if (keyPair != null) return;
        File privFile = new File(appContext.getFilesDir(), PRIV_FILE);
        File pubFile = new File(appContext.getFilesDir(), PUB_FILE);
        if (privFile.exists() && pubFile.exists()) {
            try {
                byte[] privBytes = readAllBytes(privFile);
                byte[] pubBytes = readAllBytes(pubFile);
                KeyFactory kf = KeyFactory.getInstance("RSA");
                PrivateKey priv = kf.generatePrivate(new PKCS8EncodedKeySpec(privBytes));
                PublicKey pub = kf.generatePublic(new X509EncodedKeySpec(pubBytes));
                keyPair = new KeyPair(pub, priv);
                return;
            } catch (Throwable ignored) {
                // Regenerate below if corrupted
            }
        }
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        keyPair = kpg.generateKeyPair();
        writeAllBytes(privFile, keyPair.getPrivate().getEncoded());
        writeAllBytes(pubFile, keyPair.getPublic().getEncoded());
    }

    private byte[] signAdbToken(byte[] token, PrivateKey privateKey) throws Exception {
        // ADB sends a raw 20-byte SHA-1 token and expects RSA PKCS#1 v1.5 signature over DigestInfo+token
        byte[] padded = new byte[256];
        padded[0] = 0x00;
        padded[1] = 0x01;
        int dataLen = SHA1_DIGEST_INFO_PREFIX.length + token.length;
        int ffCount = padded.length - 3 - dataLen;
        for (int i = 0; i < ffCount; i++) {
            padded[2 + i] = (byte) 0xff;
        }
        padded[2 + ffCount] = 0x00;
        System.arraycopy(SHA1_DIGEST_INFO_PREFIX, 0, padded, 3 + ffCount, SHA1_DIGEST_INFO_PREFIX.length);
        System.arraycopy(token, 0, padded, 3 + ffCount + SHA1_DIGEST_INFO_PREFIX.length, token.length);

        Cipher cipher = Cipher.getInstance("RSA/ECB/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, privateKey);
        return cipher.doFinal(padded);
    }

    private byte[] encodeAdbPublicKey(RSAPublicKey pub) {
        BigInteger n = pub.getModulus();
        BigInteger r32 = BigInteger.ONE.shiftLeft(32);
        BigInteger r = BigInteger.ONE.shiftLeft(2048);
        BigInteger rr = r.multiply(r).mod(n);
        int n0inv = n.modInverse(r32).negate().intValue();

        ByteBuffer buf = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(64); // 2048 / 32 words
        buf.putInt(n0inv);
        putLittleEndianBigInt(buf, n, 64);
        putLittleEndianBigInt(buf, rr, 64);
        buf.putInt(pub.getPublicExponent().intValue());

        String b64 = Base64.encodeToString(buf.array(), Base64.NO_WRAP);
        return (b64 + " rnaplugin@tv\0").getBytes(StandardCharsets.UTF_8);
    }

    private void putLittleEndianBigInt(ByteBuffer buf, BigInteger val, int words) {
        BigInteger mask = BigInteger.ONE.shiftLeft(32).subtract(BigInteger.ONE);
        BigInteger cur = val;
        for (int i = 0; i < words; i++) {
            buf.putInt(cur.and(mask).intValue());
            cur = cur.shiftRight(32);
        }
    }

    private void sendPacket(int command, int arg0, int arg1, byte[] payload) throws IOException {
        byte[] data = payload == null ? new byte[0] : payload;
        int sum = 0;
        for (byte b : data) {
            sum += (b & 0xff);
        }
        ByteBuffer hdr = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        hdr.putInt(command);
        hdr.putInt(arg0);
        hdr.putInt(arg1);
        hdr.putInt(data.length);
        hdr.putInt(sum);
        hdr.putInt(command ^ 0xffffffff);
        out.write(hdr.array());
        if (data.length > 0) {
            out.write(data);
        }
        out.flush();
    }

    private AdbPacket readPacket() throws IOException {
        byte[] hdrBytes = new byte[24];
        in.readFully(hdrBytes);
        ByteBuffer hdr = ByteBuffer.wrap(hdrBytes).order(ByteOrder.LITTLE_ENDIAN);
        int cmd = hdr.getInt();
        int arg0 = hdr.getInt();
        int arg1 = hdr.getInt();
        int len = hdr.getInt();
        hdr.getInt(); // checksum
        hdr.getInt(); // magic
        if (len < 0 || len > 1024 * 1024) {
            throw new IOException("Invalid ADB packet length: " + len);
        }
        byte[] payload = new byte[len];
        if (len > 0) {
            in.readFully(payload);
        }
        return new AdbPacket(cmd, arg0, arg1, payload);
    }

    private static byte[] readAllBytes(File file) throws IOException {
        byte[] data = new byte[(int) file.length()];
        FileInputStream fis = new FileInputStream(file);
        try {
            int offset = 0;
            while (offset < data.length) {
                int r = fis.read(data, offset, data.length - offset);
                if (r < 0) break;
                offset += r;
            }
        } finally {
            fis.close();
        }
        return data;
    }

    private static void writeAllBytes(File file, byte[] bytes) throws IOException {
        FileOutputStream fos = new FileOutputStream(file);
        try {
            fos.write(bytes);
            fos.flush();
        } finally {
            fos.close();
        }
    }

    private static final class AdbPacket {
        final int command;
        final int arg0;
        final int arg1;
        final byte[] payload;

        AdbPacket(int command, int arg0, int arg1, byte[] payload) {
            this.command = command;
            this.arg0 = arg0;
            this.arg1 = arg1;
            this.payload = payload;
        }
    }
}
