package com.albrhi.tvwidget;

import java.io.ByteArrayOutputStream;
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
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;

/**
 * A minimal ADB client, so the app can ask this TV's own ADB daemon (over the loopback) to do the few things only the shell
 * may do: switching the stock launcher off and on. It speaks the plain ADB wire protocol (CNXN, AUTH, OPEN, WRTE) and
 * nothing else; the first time, the TV shows its normal "Allow USB debugging?" box for the app's own key, which the
 * user accepts. Only fixed commands are ever sent (see {@link HomeSwitch}). Plain Java, so the protocol is unit-tested.
 */
final class Adb {
    private Adb() { }

    static final int CNXN = 0x4e584e43, AUTH = 0x48545541, OPEN = 0x4e45504f, OKAY = 0x59414b4f, WRTE = 0x45545257, CLSE = 0x45534c43;
    static final int VERSION = 0x01000001, MAXDATA = 256 * 1024;

    /** The user has not accepted the key on the TV (yet), or turned USB debugging off. */
    static final class AuthException extends IOException {
        AuthException(String m) { super(m); }
    }

    // ---- wire format (tested) -------------------------------------------------------------------

    static byte[] message(int cmd, int arg0, int arg1, byte[] data) {
        ByteBuffer b = ByteBuffer.allocate(24 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(cmd).putInt(arg0).putInt(arg1).putInt(data.length).putInt(checksum(data)).putInt(cmd ^ 0xffffffff);
        b.put(data);
        return b.array();
    }

    static int checksum(byte[] d) {
        int s = 0;
        for (byte x : d) s += x & 0xff;
        return s;
    }

    private static byte[] le(BigInteger v, int words) {
        byte[] out = new byte[words * 4];
        byte[] be = v.toByteArray();                       // big-endian, maybe with a leading zero byte
        for (int i = 0; i < out.length && i < be.length; i++) out[i] = be[be.length - 1 - i];
        return out;
    }

    /** Android's own layout of an RSA public key: length in words, -1/n mod 2^32, n, R^2 mod n, exponent (all little-endian). */
    static byte[] androidPublicKey(RSAPublicKey k) {
        final int words = 64;                              // 2048 bits
        BigInteger n = k.getModulus(), two32 = BigInteger.ONE.shiftLeft(32);
        long n0inv = two32.subtract(n.mod(two32).modInverse(two32)).longValue();
        BigInteger rr = BigInteger.ONE.shiftLeft(2048 * 2).mod(n);
        ByteBuffer b = ByteBuffer.allocate(4 + 4 + words * 4 * 2 + 4).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(words).putInt((int) n0inv).put(le(n, words)).put(le(rr, words)).putInt(k.getPublicExponent().intValue());
        return b.array();
    }

    /** The AUTH "public key" payload: base64 of the blob, a label, and a NUL. */
    static byte[] publicKeyPayload(RSAPublicKey k) throws IOException {
        byte[] b64 = Base64.getEncoder().encode(androidPublicKey(k));
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(b64);
        o.write(" albrhi@tv\0".getBytes("UTF-8"));
        return o.toByteArray();
    }

    private static final byte[] SHA1_PREFIX = {0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14};

    /** ADB signs its 20-byte token as if it were a SHA-1 digest. */
    static byte[] sign(PrivateKey key, byte[] token) throws Exception {
        Signature s = Signature.getInstance("NONEwithRSA");
        s.initSign(key);
        byte[] in = new byte[SHA1_PREFIX.length + token.length];
        System.arraycopy(SHA1_PREFIX, 0, in, 0, SHA1_PREFIX.length);
        System.arraycopy(token, 0, in, SHA1_PREFIX.length, token.length);
        s.update(in);
        return s.sign();
    }

    // ---- the key (kept in the app's private folder) ---------------------------------------------

    static final class Key {
        final PrivateKey priv;
        final RSAPublicKey pub;
        Key(PrivateKey p, RSAPublicKey u) { priv = p; pub = u; }
    }

    static Key key(File dir) throws Exception {
        File f = new File(dir, "adbkey");
        KeyFactory kf = KeyFactory.getInstance("RSA");
        if (f.isFile()) {
            byte[] raw = new byte[(int) f.length()];
            DataInputStream in = new DataInputStream(new FileInputStream(f));
            in.readFully(raw);
            in.close();
            RSAPrivateCrtKey p = (RSAPrivateCrtKey) kf.generatePrivate(new PKCS8EncodedKeySpec(raw));
            return new Key(p, (RSAPublicKey) kf.generatePublic(new RSAPublicKeySpec(p.getModulus(), p.getPublicExponent())));
        }
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        KeyPair kp = g.generateKeyPair();
        dir.mkdirs();
        FileOutputStream out = new FileOutputStream(f);
        out.write(kp.getPrivate().getEncoded());
        out.close();
        f.setReadable(false, false);
        f.setReadable(true, true);
        return new Key(kp.getPrivate(), (RSAPublicKey) kp.getPublic());
    }

    // ---- a connection ---------------------------------------------------------------------------

    private static final class Msg { int cmd, arg0, arg1; byte[] data; }

    private static Msg read(DataInputStream in) throws IOException {
        byte[] h = new byte[24];
        in.readFully(h);
        ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
        Msg m = new Msg();
        m.cmd = b.getInt();
        m.arg0 = b.getInt();
        m.arg1 = b.getInt();
        int len = b.getInt();
        if (len < 0 || len > MAXDATA) throw new IOException("bad ADB message");
        m.data = new byte[len];
        in.readFully(m.data);
        return m;
    }

    /**
     * Runs one shell command on the device at {@code host:port} and returns its output.
     * @throws AuthException when the TV did not accept the key (the box was not accepted in time) or ADB is off
     */
    static String shell(Key key, String host, int port, String command, int waitForApprovalMs) throws Exception {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), 3000);
            s.setSoTimeout(8000);
            OutputStream out = s.getOutputStream();
            DataInputStream in = new DataInputStream(s.getInputStream());
            out.write(message(CNXN, VERSION, MAXDATA, "host::\0".getBytes("UTF-8")));
            Msg m = read(in);
            if (m.cmd == AUTH && m.arg0 == 1) {
                out.write(message(AUTH, 2, 0, sign(key.priv, m.data)));
                m = read(in);
                if (m.cmd == AUTH) {                       // the TV does not know this key yet: offer it and wait for "Allow"
                    out.write(message(AUTH, 3, 0, publicKeyPayload(key.pub)));
                    s.setSoTimeout(waitForApprovalMs);
                    try { m = read(in); } catch (java.net.SocketTimeoutException e) { throw new AuthException("not approved on the TV"); }
                    s.setSoTimeout(8000);
                }
            }
            if (m.cmd != CNXN) throw new AuthException("the TV refused the connection");
            out.write(message(OPEN, 1, 0, ("shell:" + command + "\0").getBytes("UTF-8")));
            m = read(in);
            if (m.cmd != OKAY) throw new IOException("the TV did not open a shell");
            int remote = m.arg0;
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            while (true) {
                m = read(in);
                if (m.cmd == WRTE) {
                    result.write(m.data);
                    out.write(message(OKAY, 1, remote, new byte[0]));
                } else if (m.cmd == CLSE) {
                    break;
                }
            }
            return result.toString("UTF-8");
        } finally {
            try { s.close(); } catch (Throwable ignored) { }
        }
    }
}
