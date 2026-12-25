package io.github.raiven4ever.minnow.session;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Locale;
import javax.net.ssl.*;

final class PeerChannel implements AutoCloseable {
    private static final int MAX_DATA = 32 * 1024 * 1024;
    private static final int MAX_CERT = 8192;
    private static final int WAIT = 90000;
    private final SSLSocket socket;
    final String pin;
    final DataInputStream in;
    final DataOutputStream out;

    private PeerChannel(Socket raw, SSLContext tls, boolean client, X509Certificate cert)
            throws IOException, GeneralSecurityException {
        pin = fingerprint(cert);
        socket = (SSLSocket) tls.getSocketFactory().createSocket(raw, raw.getInetAddress().getHostAddress(), Lan.PORT, true);
        socket.setUseClientMode(client);
        socket.setSoTimeout(6000);
        socket.startHandshake();
        if (client && !cert.equals(socket.getSession().getPeerCertificates()[0]))
            throw new SSLPeerUnverifiedException("Wrong identity");
        in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
    }

    static String fingerprint(X509Certificate cert) throws GeneralSecurityException {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(cert.getEncoded());
        return String.format(Locale.ROOT, "%064x", new java.math.BigInteger(1,digest));
    }

    static PeerChannel host(Socket raw, PeerSync.Identity identity) throws IOException, GeneralSecurityException {
        byte[] cert = identity.certificate().getEncoded();
        introduce(new DataOutputStream(raw.getOutputStream()), cert);
        return new PeerChannel(raw, identity.tls(), false, identity.certificate());
    }

    private static void introduce(DataOutputStream intro, byte[] cert) throws IOException {
        intro.writeInt(cert.length);
        intro.write(cert);
        intro.flush();
    }

    static PeerChannel connect(Socket raw, String expected) throws IOException, GeneralSecurityException {
        byte[] encoded = read(new DataInputStream(raw.getInputStream()), MAX_CERT);
        X509Certificate cert = (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(encoded));
        cert.checkValidity();
        if (!expected.isEmpty() && !fingerprint(cert).equals(expected)) throw new IOException("Device changed");
        KeyStore pins = KeyStore.getInstance(KeyStore.getDefaultType());
        pins.load(null, null);
        pins.setCertificateEntry("peer", cert);
        TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(pins);
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(null, trust.getTrustManagers(), null);
        return new PeerChannel(raw, tls, true, cert);
    }

    void waitForOwner() throws IOException { socket.setSoTimeout(WAIT); }

    void send(String text) throws IOException { out.writeUTF(text); out.flush(); }

    void transfer(SyncData data, boolean client) throws IOException {
        socket.setSoTimeout(WAIT);
        String local = data.exchange(null);
        send(SyncRecord.hash(local));
        if (!SyncRecord.hash(local).equals(in.readUTF())) {
            if (client) {
                write(local);
                data.exchange(new String(read(in, MAX_DATA), StandardCharsets.UTF_8));
            } else {
                write(data.exchange(new String(read(in, MAX_DATA), StandardCharsets.UTF_8)));
            }
        }
        send("done");
        if (!"done".equals(in.readUTF())) throw new IOException("Transfer interrupted");
    }

    private void write(String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_DATA) throw new IOException("Library too large");
        out.writeInt(bytes.length);
        out.write(bytes);
        out.flush();
    }

    private static byte[] read(DataInputStream in, int limit) throws IOException {
        int length = in.readInt();
        if (length <= 0 || length > limit) throw new IOException("Invalid frame");
        byte[] data = new byte[length];
        in.readFully(data);
        return data;
    }

    @Override public void close() throws IOException { socket.close(); }
}
