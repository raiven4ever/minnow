package io.github.raiven4ever.minnow.desktop;

import io.github.raiven4ever.minnow.session.PeerSync;
import io.github.raiven4ever.minnow.session.Preferences;
import okhttp3.tls.HandshakeCertificates;
import okhttp3.tls.HeldCertificate;
import java.util.concurrent.TimeUnit;

public final class ComputerIdentity {
    private ComputerIdentity() {}

    public static PeerSync.Identity load(Windows platform) {
        Preferences settings = platform.preferences("identity");
        String saved = settings.getString("pem","");
        HeldCertificate cert;
        if (saved.isEmpty()) {
            cert = new HeldCertificate.Builder().commonName("Minnow").duration(3650,TimeUnit.DAYS).build();
            settings.edit().putString("pem", cert.certificatePem() + cert.privateKeyPkcs8Pem()).apply();
        } else cert = HeldCertificate.decode(saved);
        HandshakeCertificates keys = new HandshakeCertificates.Builder().heldCertificate(cert).build();
        return new PeerSync.Identity(keys.sslContext(), cert.certificate());
    }
}
