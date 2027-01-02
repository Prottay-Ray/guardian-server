package io.github.prottayray.guardian.server.support;

import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.MountableFile;

/*
 * One Redis for all tests, which asks for encrypted connections. Guardian has only the rights that
 * docs/operate/databases.md of guardian names.
 * It is not a bean, because Guardian connects before Spring would have started it.
 */
public final class RedisServer {

    private static final String PASSWORD = "test-password";
    private static final int PORT = 6379;
    private static final GenericContainer<?> CONTAINER = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(PORT)
            .withCopyToContainer(TestCertificates.certificate(), "/certificates/server.crt")
            .withCopyToContainer(TestCertificates.privateKey(), "/certificates/server.key")
            .withCopyFileToContainer(MountableFile.forClasspathResource("redis/users.acl"), "/users.acl")
            .withCommand(
                    "redis-server",
                    "--port",
                    "0",
                    "--tls-port",
                    Integer.toString(PORT),
                    "--tls-auth-clients",
                    "no",
                    "--tls-cert-file",
                    "/certificates/server.crt",
                    "--tls-key-file",
                    "/certificates/server.key",
                    "--aclfile",
                    "/users.acl");
    private static final StringRedisTemplate UNLIMITED = start();

    private RedisServer() {}

    public static GenericContainer<?> container() {
        return CONTAINER;
    }

    // For the tests themselves, which also look at keys and remove all of them.
    public static StringRedisTemplate unlimited() {
        return UNLIMITED;
    }

    static void addProperties(DynamicPropertyRegistry properties) {
        properties.add("guardian.redis.host", CONTAINER::getHost);
        properties.add("guardian.redis.port", CONTAINER::getFirstMappedPort);
        properties.add("guardian.redis.username", () -> "guardian");
        properties.add("guardian.redis.password", () -> PASSWORD);
        properties.add("guardian.redis.ssl.certificate-authority", () -> TestCertificates.AUTHORITY_FILE);
    }

    private static StringRedisTemplate start() {
        CONTAINER.start();
        RedisStandaloneConfiguration server =
                new RedisStandaloneConfiguration(CONTAINER.getHost(), CONTAINER.getFirstMappedPort());
        server.setPassword(PASSWORD);
        LettuceConnectionFactory connections = new LettuceConnectionFactory(
                server,
                LettuceClientConfiguration.builder()
                        .useSsl()
                        .disablePeerVerification()
                        .build());
        connections.afterPropertiesSet();
        connections.start();
        return new StringRedisTemplate(connections);
    }
}
