package in.home.tvlauncher;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;

/**
 * Runs commands through this TV's own debugging service, in place of a computer with ADB. It only
 * works while USB debugging is on, and the TV asks the person in front of it to allow it.
 */
final class LocalAdb implements Closeable {
    static final int PORT = 5555;

    /** The debugging service answered, but nobody accepted the question on the TV. */
    static final class NotAllowed extends IOException {
        NotAllowed() {
            super("Not allowed on the TV");
        }
    }

    private static final int CNXN = 0x4e584e43;
    private static final int AUTH = 0x48545541;
    private static final int OPEN = 0x4e45504f;
    private static final int OKAY = 0x59414b4f;
    private static final int WRTE = 0x45545257;
    private static final int CLSE = 0x45534c43;
    private static final int STLS = 0x534c5453;
    private static final int VERSION = 0x01000000;
    private static final int MAX_DATA = 4096;
    private static final int KEY_BYTES = 256;
    // Marks the 20 signed bytes as a SHA-1 digest, which is how ADB treats its token.
    private static final byte[] SHA1_PREFIX = Identity.hex("3021300906052B0E03021A05000414");

    private final Socket socket = new Socket();
    private DataInputStream in;
    private int command;
    private int arg0;
    private byte[] data;
    private int lastStream;

    LocalAdb(Identity identity, int port, int answerTimeoutMs)
            throws IOException, GeneralSecurityException {
        try {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 3000);
            socket.setSoTimeout(10000);
            in = new DataInputStream(socket.getInputStream());
            send(CNXN, VERSION, MAX_DATA, text("host::"));
            read();
            if (command == AUTH) {
                // A key that was accepted before only has to sign. Otherwise offer it to the TV.
                send(AUTH, 2, 0, sign(identity, data));
                read();
            }
            if (command == AUTH) {
                send(AUTH, 3, 0, text(publicKey(identity)));
                socket.setSoTimeout(answerTimeoutMs);
                try {
                    read();
                } catch (SocketTimeoutException e) {
                    throw new NotAllowed();
                }
                socket.setSoTimeout(10000);
            }
            if (command == STLS) throw new IOException("This TV only allows wireless debugging");
            if (command != CNXN) throw new NotAllowed();
        } catch (IOException | GeneralSecurityException | RuntimeException e) {
            socket.close();
            throw e;
        }
    }

    /** Runs one command and returns what it printed. Throws if the command failed. */
    String run(String shellCommand) throws IOException {
        int stream = ++lastStream;
        send(OPEN, stream, 0, text("shell:" + shellCommand + "; echo \"exit=$?\""));
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        while (true) {
            read();
            if (command == WRTE) {
                printed.write(data, 0, data.length);
                send(OKAY, stream, arg0, new byte[0]);
            } else if (command == CLSE) {
                break;
            }
        }
        String output = new String(printed.toByteArray(), StandardCharsets.UTF_8).trim();
        if (!output.endsWith("exit=0")) throw new IOException(output);
        return output.substring(0, output.length() - "exit=0".length()).trim();
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }

    private void send(int type, int first, int second, byte[] body) throws IOException {
        int sum = 0;
        for (byte b : body) sum += b & 0xFF;
        ByteBuffer packet = ByteBuffer.allocate(24 + body.length).order(ByteOrder.LITTLE_ENDIAN);
        packet.putInt(type).putInt(first).putInt(second);
        packet.putInt(body.length).putInt(sum).putInt(~type).put(body);
        socket.getOutputStream().write(packet.array());
    }

    private void read() throws IOException {
        byte[] head = new byte[24];
        in.readFully(head);
        ByteBuffer fields = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
        command = fields.getInt(0);
        arg0 = fields.getInt(4);
        int length = fields.getInt(12);
        if (fields.getInt(20) != ~command || length < 0 || length > 1 << 20) {
            throw new IOException("Unexpected reply from the debugging service");
        }
        data = new byte[length];
        in.readFully(data);
    }

    private static byte[] text(String value) {
        return (value + "\0").getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] sign(Identity identity, byte[] token) throws GeneralSecurityException {
        Signature signature = Signature.getInstance("NONEwithRSA");
        signature.initSign(identity.key);
        signature.update(SHA1_PREFIX);
        signature.update(token);
        return signature.sign();
    }

    /** ADB's own key format: the modulus and two values derived from it, little-endian. */
    static String publicKey(Identity identity) {
        RSAPublicKey key = (RSAPublicKey) identity.certificate.getPublicKey();
        BigInteger modulus = key.getModulus();
        BigInteger word = BigInteger.ONE.shiftLeft(32);
        ByteBuffer out =
                ByteBuffer.allocate(12 + 2 * KEY_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        out.putInt(KEY_BYTES / 4);
        out.putInt(word.subtract(modulus.modInverse(word)).intValue());
        putReversed(out, modulus);
        putReversed(out, BigInteger.ONE.shiftLeft(2 * 8 * KEY_BYTES).mod(modulus));
        out.putInt(key.getPublicExponent().intValue());
        return encode(out.array()) + " easy-tv";
    }

    private static void putReversed(ByteBuffer out, BigInteger value) {
        byte[] big = value.toByteArray();
        for (int i = 0; i < KEY_BYTES; i++) {
            out.put(i < big.length ? big[big.length - 1 - i] : 0);
        }
    }

    // java.util.Base64 is missing before Android 8.
    private static String encode(byte[] bytes) {
        String digits = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < bytes.length; i += 3) {
            int left = bytes.length - i;
            int group = (bytes[i] & 0xFF) << 16
                    | (left > 1 ? (bytes[i + 1] & 0xFF) << 8 : 0)
                    | (left > 2 ? bytes[i + 2] & 0xFF : 0);
            text.append(digits.charAt(group >> 18)).append(digits.charAt(group >> 12 & 63));
            text.append(left > 1 ? digits.charAt(group >> 6 & 63) : '=');
            text.append(left > 2 ? digits.charAt(group & 63) : '=');
        }
        return text.toString();
    }
}
