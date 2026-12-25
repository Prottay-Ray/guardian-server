package io.github.prottayray.guardian.server.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

// It asks for encrypted connections. RedisServer is the other one that the tests need.
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:17-alpine")
                .withCopyToContainer(TestCertificates.certificate(), "/certificates/server.crt")
                .withCopyToContainer(TestCertificates.privateKey(), "/certificates/server.key")
                // PostgreSQL only takes a private key that nobody else can read.
                .withCreateContainerCmdModifier(command -> command.withEntrypoint(
                        "sh",
                        "-c",
                        "install -o postgres -m 600 /certificates/server.key /tmp/server.key"
                                + " && exec docker-entrypoint.sh \"$@\"",
                        "sh"))
                .withCommand(
                        "postgres",
                        "-c",
                        "fsync=off",
                        "-c",
                        "ssl=on",
                        "-c",
                        "ssl_cert_file=/certificates/server.crt",
                        "-c",
                        "ssl_key_file=/tmp/server.key")
                .withUrlParam("sslmode", "verify-full")
                .withUrlParam("sslrootcert", TestCertificates.AUTHORITY_FILE);
    }
}
