package in.home.tvlauncher;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/** This launcher's own key and certificate. Pairing makes the box remember the certificate. */
final class Identity {
    private static final char[] PASSWORD = "launcher".toCharArray();
    private static final String ALIAS = "remote";

    private final SSLContext context;
    final X509Certificate certificate;
    final PrivateKey key;

    private Identity(KeyStore store) throws GeneralSecurityException {
        certificate = (X509Certificate) store.getCertificate(ALIAS);
        key = (PrivateKey) store.getKey(ALIAS, PASSWORD);
        if (certificate == null || key == null) {
            throw new GeneralSecurityException("Key file is incomplete");
        }
        KeyManagerFactory keys =
                KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(store, PASSWORD);
        context = SSLContext.getInstance("TLS");
        context.init(keys.getKeyManagers(), new TrustManager[] {new AcceptBox()}, null);
    }

    /** Loads the saved identity, creating it the first time. */
    static synchronized Identity load(File file) throws IOException, GeneralSecurityException {
        KeyStore store = KeyStore.getInstance("PKCS12");
        if (file.exists()) {
            try (InputStream in = new FileInputStream(file)) {
                store.load(in, PASSWORD);
                return new Identity(store);
            } catch (IOException | GeneralSecurityException damaged) {
                store = KeyStore.getInstance("PKCS12"); // Start again; the box needs re-pairing.
            }
        }
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        store.load(null, null);
        store.setKeyEntry(
                ALIAS, pair.getPrivate(), PASSWORD, new Certificate[] {selfSigned(pair)});
        File temp = new File(file.getPath() + ".tmp");
        try (OutputStream out = new FileOutputStream(temp)) {
            store.store(out, PASSWORD);
        }
        if (!temp.renameTo(file)) throw new IOException("Could not save the key file");
        return new Identity(store);
    }

    SSLSocket connect(String host, int port, int timeoutMs) throws IOException {
        SSLSocket socket = (SSLSocket) context.getSocketFactory().createSocket();
        try {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            socket.setSoTimeout(timeoutMs);
            socket.setTcpNoDelay(true);
            socket.startHandshake();
            return socket;
        } catch (IOException | RuntimeException e) {
            socket.close();
            throw e;
        }
    }

    /**
     * The box always presents a self-signed certificate, so there is no authority to check it with.
     * Pairing ties both certificates to the code on the screen. Afterwards only key presses such as
     * channel numbers are sent, and nothing private.
     */
    private static final class AcceptBox implements X509TrustManager {
        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) {}

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) {}

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }

    // Android has no public API to create a certificate for an ordinary key, so build the DER here.
    private static X509Certificate selfSigned(KeyPair pair) throws GeneralSecurityException {
        byte[] sha256Rsa = der(0x30, hex("06092A864886F70D01010B0500"));
        byte[] name =
                der(0x30, der(0x31, der(0x30, hex("0603550403"),
                        der(0x0C, "tv-launcher".getBytes(StandardCharsets.UTF_8)))));
        // Fixed dates: TVs often start with a wrong clock.
        byte[] validity = der(0x30, time("20200101000000Z"), time("20991231235959Z"));
        byte[] serial = new BigInteger(63, new SecureRandom()).add(BigInteger.ONE).toByteArray();
        byte[] body =
                der(0x30, hex("A003020102"), der(0x02, serial), sha256Rsa, name, validity, name,
                        pair.getPublic().getEncoded());
        PrivateKey key = pair.getPrivate();
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(key);
        signer.update(body);
        byte[] cert = der(0x30, body, sha256Rsa, der(0x03, new byte[] {0}, signer.sign()));
        return (X509Certificate)
                CertificateFactory.getInstance("X.509")
                        .generateCertificate(new ByteArrayInputStream(cert));
    }

    private static byte[] time(String value) {
        // Dates up to 2049 must use the two-digit-year form.
        boolean shortForm = value.compareTo("2050") < 0;
        String text = shortForm ? value.substring(2) : value;
        return der(shortForm ? 0x17 : 0x18, text.getBytes(StandardCharsets.US_ASCII));
    }

    private static byte[] der(int tag, byte[]... parts) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (byte[] part : parts) body.write(part, 0, part.length);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        int length = body.size();
        if (length < 0x80) {
            out.write(length);
        } else if (length < 0x100) {
            out.write(0x81);
            out.write(length);
        } else {
            out.write(0x82);
            out.write(length >> 8);
            out.write(length);
        }
        out.write(body.toByteArray(), 0, length);
        return out.toByteArray();
    }

    static byte[] hex(String text) {
        byte[] result = new byte[text.length() / 2];
        for (int i = 0; i < result.length; i++) {
            result[i] = (byte) Integer.parseInt(text.substring(2 * i, 2 * i + 2), 16);
        }
        return result;
    }
}
