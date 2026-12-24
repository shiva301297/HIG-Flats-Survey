package in.home.tvlauncher;

import java.io.Closeable;
import java.io.IOException;
import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.Locale;
import java.util.function.BooleanSupplier;

import javax.net.ssl.SSLSocket;

/**
 * Presses buttons on the Airtel box over the home network. It speaks "Android TV Remote v2", the
 * protocol of the Google TV phone remote. Everything here blocks, so call it off the main thread.
 */
final class BoxRemote {
    static final int KEY_HOME = 3;
    static final int KEY_0 = 7;
    static final int KEY_OK = 23;
    static final int KEY_POWER = 26;
    static final int KEY_TV = 170;
    private static final int KEY_SHIFT = 59;
    private static final int KEY_WAKEUP = 224;

    private static final int REMOTE_PORT = 6466;
    private static final int PAIRING_PORT = 6467;
    private static final int TIMEOUT_MS = 8000;
    // Ping, keys, power, volume and app links, as in the reference client.
    private static final long FEATURES = 1 | 2 | 32 | 64 | 512;

    private BoxRemote() {}

    /** One pairing attempt. While it is open, the box shows a six-character code. */
    static final class Pairing implements Closeable {
        private final SSLSocket socket;
        private final X509Certificate own;

        Pairing(Identity identity, String host) throws IOException {
            this(identity, host, PAIRING_PORT);
        }

        Pairing(Identity identity, String host, int port) throws IOException {
            own = identity.certificate;
            socket = identity.connect(host, port, TIMEOUT_MS);
            try {
                send(message().msg(10, new Proto().text(1, "atvremote").text(2, "TV Launcher")));
                expect(11);
                Proto hexCode = new Proto().num(1, 3).num(2, 6);
                send(message().msg(20, new Proto().msg(1, hexCode).num(3, 1)));
                expect(20);
                send(message().msg(30, new Proto().msg(1, hexCode).num(2, 1)));
                expect(31);
            } catch (IOException | RuntimeException e) {
                socket.close();
                throw e;
            }
        }

        /** Returns false if the code was mistyped, in which case it can be entered again. */
        boolean finish(String code) throws IOException, GeneralSecurityException {
            code = code.trim().toUpperCase(Locale.ROOT);
            if (!code.matches("[0-9A-F]{6}")) return false;
            byte[] typed = Identity.hex(code);
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            addKey(sha, own);
            addKey(sha, (X509Certificate) socket.getSession().getPeerCertificates()[0]);
            sha.update(typed, 1, 2);
            byte[] secret = sha.digest();
            if (secret[0] != typed[0]) return false;
            send(message().msg(40, new Proto().bytes(1, secret)));
            expect(41);
            return true;
        }

        private static void addKey(MessageDigest sha, X509Certificate certificate) {
            RSAPublicKey key = (RSAPublicKey) certificate.getPublicKey();
            sha.update(unsigned(key.getModulus()));
            sha.update(unsigned(key.getPublicExponent()));
        }

        private static byte[] unsigned(BigInteger value) {
            byte[] bytes = value.toByteArray();
            if (bytes[0] != 0 || bytes.length == 1) return bytes;
            byte[] trimmed = new byte[bytes.length - 1];
            System.arraycopy(bytes, 1, trimmed, 0, trimmed.length);
            return trimmed;
        }

        private static Proto message() {
            return new Proto().num(1, 2).num(2, 200);
        }

        private void send(Proto message) throws IOException {
            socket.getOutputStream().write(message.framed());
        }

        private void expect(int wanted) throws IOException {
            byte[] reply = Proto.readFrame(socket.getInputStream());
            long status = Proto.number(reply, 2);
            if (status != 200) throw new IOException("The box refused pairing (" + status + ")");
            Proto.Reader r = new Proto.Reader(reply);
            while (r.next()) if (r.field == wanted) return;
            throw new IOException("Unexpected pairing reply from the box");
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }

    /** How to enter a channel number. */
    static final class Entry {
        String number;
        /** Pressed before the number to leave whatever app is open, or 0 for none. */
        int firstKey;
        boolean pressOk;
        /** Types the number again, in case the box's idle screen swallowed the first digit. */
        boolean twice;
        /** Asked before typing again. */
        BooleanSupplier stillWanted = () -> true;
    }

    /** Wakes the box if it is asleep, clears its idle screen, then types a channel number. */
    static void tune(Identity identity, String host, Entry entry)
            throws IOException, InterruptedException {
        tune(identity, host, REMOTE_PORT, entry);
    }

    static void tune(Identity identity, String host, int port, Entry entry)
            throws IOException, InterruptedException {
        try (Session session = new Session(identity, host, port)) {
            if (!session.awake) {
                session.press(KEY_POWER);
                session.idle(6000);
            }
            // The first key only closes an idle screen, so send two that do nothing in live TV.
            session.press(KEY_WAKEUP);
            session.idle(200);
            session.press(KEY_SHIFT);
            session.idle(1200);
            if (entry.firstKey != 0) {
                session.press(entry.firstKey);
                session.idle(3000);
            }
            type(session, entry);
            if (entry.twice) {
                session.idle(4000); // Longer than the box waits for another digit.
                if (entry.stillWanted.getAsBoolean()) type(session, entry);
            }
            session.idle(500); // Let the last key arrive before hanging up.
        }
    }

    private static void type(Session session, Entry entry)
            throws IOException, InterruptedException {
        for (char digit : entry.number.toCharArray()) {
            session.press(KEY_0 + (digit - '0'));
            session.idle(250);
        }
        if (entry.pressOk) {
            session.idle(300);
            session.press(KEY_OK);
        }
    }

    private static final class Session implements Closeable {
        private final SSLSocket socket;
        private long features = FEATURES;
        private boolean started;
        private volatile IOException failure;
        volatile boolean awake;

        Session(Identity identity, String host, int port) throws IOException {
            socket = identity.connect(host, port, TIMEOUT_MS);
            try {
                while (!started) handle(Proto.readFrame(socket.getInputStream()));
                socket.setSoTimeout(0); // A box that is waking up can stay quiet for a while.
            } catch (IOException | RuntimeException e) {
                socket.close();
                throw e;
            }
            Thread reader = new Thread(this::readLoop, "box-reader");
            reader.setDaemon(true);
            reader.start();
        }

        /** Answers the box's pings; it drops clients that stay silent. */
        private void readLoop() {
            try {
                while (true) handle(Proto.readFrame(socket.getInputStream()));
            } catch (IOException e) {
                failure = e;
            }
        }

        private void handle(byte[] message) throws IOException {
            Proto.Reader r = new Proto.Reader(message);
            while (r.next()) {
                switch (r.field) {
                    case 1: // configure
                        features &= Proto.number(r.bytes, 1);
                        Proto device = new Proto().num(3, 1).text(4, "1").text(5, "atvremote")
                                .text(6, "1.0.0");
                        send(new Proto().msg(1, new Proto().num(1, features).msg(2, device)));
                        break;
                    case 2: // set active
                        send(new Proto().msg(2, new Proto().num(1, features)));
                        break;
                    case 8: // ping
                        send(new Proto().msg(9, new Proto().num(1, Proto.number(r.bytes, 1))));
                        break;
                    case 40: // start, also sent when the box wakes or sleeps
                        awake = Proto.number(r.bytes, 1) != 0;
                        started = true;
                        break;
                    default:
                        break;
                }
            }
        }

        void press(int key) throws IOException {
            send(new Proto().msg(10, new Proto().num(1, key).num(2, 3)));
        }

        void idle(long ms) throws IOException, InterruptedException {
            Thread.sleep(ms);
            if (failure != null) throw failure;
        }

        private synchronized void send(Proto message) throws IOException {
            socket.getOutputStream().write(message.framed());
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }
}
