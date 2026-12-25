package io.github.prottayray.guardian.server.support;

import io.netty.pkitesting.CertificateBuilder;
import io.netty.pkitesting.X509Bundle;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import org.testcontainers.images.builder.Transferable;

// A certificate authority for one run of the tests, and a certificate for localhost, where the containers are.
public final class TestCertificates {

    public static final String AUTHORITY_FILE;
    // One that signed nothing.
    public static final String OTHER_AUTHORITY_FILE;

    private static final X509Bundle SERVER;

    static {
        try {
            X509Bundle authority = createAuthority();
            AUTHORITY_FILE = writeAuthority(authority);
            OTHER_AUTHORITY_FILE = writeAuthority(createAuthority());
            SERVER = createServer(authority);
        } catch (IOException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private TestCertificates() {}

    public static Transferable certificate() {
        return Transferable.of(SERVER.getCertificatePEM());
    }

    public static Transferable privateKey() {
        return Transferable.of(SERVER.getPrivateKeyPEM());
    }

    private static X509Bundle createAuthority() {
        CertificateBuilder authority =
                new CertificateBuilder().subject("CN=Guardian test authority").setIsCertificateAuthority(true);
        return build(authority::buildSelfSigned);
    }

    private static X509Bundle createServer(X509Bundle authority) {
        // Sentinel names the master by its address.
        CertificateBuilder server = new CertificateBuilder()
                .subject("CN=localhost")
                .addSanDnsName("localhost")
                .addSanIpAddress("127.0.0.1");
        return build(() -> server.buildIssuedBy(authority));
    }

    // The library declares that it can throw anything.
    @SuppressWarnings({"checkstyle:IllegalCatch", "PMD.AvoidCatchingGenericException"})
    private static X509Bundle build(Callable<X509Bundle> certificate) {
        try {
            return certificate.call();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String writeAuthority(X509Bundle authority) throws IOException {
        Path file = Files.createTempFile("guardian-authority", ".pem");
        file.toFile().deleteOnExit();
        return Files.writeString(file, authority.getCertificatePEM()).toString();
    }
}
