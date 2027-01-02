package io.github.prottayray.guardian.server.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.properties.RedisProperties;
import io.github.prottayray.guardian.server.support.TestCertificates;
import java.io.IOException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.connection.RedisConnectionCommands;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.utility.MountableFile;

class RedisConfigTest {

    private static final int REDIS_PORT = 6379;
    private static final int SENTINEL_PORT = 26_379;
    private static final String TLS = "port 0\ntls-auth-clients no\ntls-cert-file /certificates/server.crt\n"
            + "tls-key-file /certificates/server.key\n";
    // The rights of the second one are in docs/operate/databases.md of guardian.
    private static final String SENTINEL_USERS = "user default on >sentinel-password ~* &* +@all\n"
            + "user guardian on >few-rights resetchannels -@all +ping +sentinel|get-master-addr-by-name"
            + " +client|setinfo +client|setname\n";

    @SuppressWarnings("resource")
    private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(REDIS_PORT, SENTINEL_PORT)
            .withCopyToContainer(TestCertificates.certificate(), "/certificates/server.crt")
            .withCopyToContainer(TestCertificates.privateKey(), "/certificates/server.key")
            .withCopyToContainer(
                    Transferable.of(TLS + "tls-port " + SENTINEL_PORT + "\n" + SENTINEL_USERS, 0777),
                    "/tmp/sentinel.conf")
            .withCopyToContainer(
                    Transferable.of(TLS + "tls-port " + REDIS_PORT + "\nrequirepass redis-password\n"),
                    "/tmp/redis.conf")
            .withCommand("sh", "-c", "redis-sentinel /tmp/sentinel.conf & exec redis-server /tmp/redis.conf");

    private final ApplicationContextRunner application = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(DataRedisAutoConfiguration.class))
            .withUserConfiguration(TestConfiguration.class)
            .withPropertyValues(
                    "GUARDIAN_MASTER_KEY=unused",
                    "GUARDIAN_REDIS_HOST=no-container.invalid",
                    "GUARDIAN_REDIS_PASSWORD=redis-password",
                    "GUARDIAN_REDIS_SSL_CERTIFICATE_AUTHORITY=" + TestCertificates.AUTHORITY_FILE);

    // Sentinel tells its clients the address of the master, which has to be the one outside of the container.
    @BeforeAll
    static void start() throws IOException, InterruptedException {
        REDIS.start();
        String port = Integer.toString(REDIS.getMappedPort(REDIS_PORT));
        assertThat(REDIS.execInContainer(
                                "redis-cli",
                                "--tls",
                                "--insecure",
                                "--no-auth-warning",
                                "-a",
                                "sentinel-password",
                                "-p",
                                Integer.toString(SENTINEL_PORT),
                                "sentinel",
                                "monitor",
                                "guardian",
                                "127.0.0.1",
                                port,
                                "1")
                        .getStdout())
                .contains("OK");
    }

    @AfterAll
    static void stop() {
        REDIS.stop();
    }

    @Test
    void whenSentinelIsConfigured_thenItSaysWhereRedisIs() {
        application
                .withPropertyValues(
                        "GUARDIAN_REDIS_SENTINEL_MASTER=guardian",
                        "GUARDIAN_REDIS_SENTINEL_NODES=" + REDIS.getHost() + ":" + REDIS.getMappedPort(SENTINEL_PORT),
                        "GUARDIAN_REDIS_SENTINEL_USERNAME=guardian",
                        "GUARDIAN_REDIS_SENTINEL_PASSWORD=few-rights")
                .run(context -> {
                    StringRedisTemplate redis = context.getBean(StringRedisTemplate.class);
                    redis.opsForValue().set("a", "1");
                    assertThat(redis.opsForValue().get("a")).isEqualTo("1");
                });
    }

    @Test
    void whenCertificateIsFromSomebodyElse_thenRedisIsRefused() {
        ApplicationContextRunner atRedis = application.withPropertyValues(
                "GUARDIAN_REDIS_HOST=" + REDIS.getHost(), "GUARDIAN_REDIS_PORT=" + REDIS.getMappedPort(REDIS_PORT));

        atRedis.run(context -> assertThat(ping(context)).isEqualTo("PONG"));
        atRedis.withPropertyValues("GUARDIAN_REDIS_SSL_CERTIFICATE_AUTHORITY=" + TestCertificates.OTHER_AUTHORITY_FILE)
                .run(context -> assertThatThrownBy(() -> ping(context)).hasStackTraceContaining("PKIX path"));
        // Those that Java trusts do not include the one of this test.
        atRedis.withPropertyValues("GUARDIAN_REDIS_SSL_CERTIFICATE_AUTHORITY=", "GUARDIAN_REDIS_SSL_ENABLED=true")
                .run(context -> assertThatThrownBy(() -> ping(context)).hasStackTraceContaining("PKIX path"));
    }

    @Test
    void whenRedisAsksForCertificate_thenGuardianShowsItsOwn() {
        String settings = TLS.replace("tls-auth-clients no", "tls-auth-clients yes")
                + "tls-ca-cert-file /certificates/authority.crt\ntls-port " + REDIS_PORT + "\n";
        try (GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine")) {
            redis.withExposedPorts(REDIS_PORT)
                    .withCopyToContainer(TestCertificates.certificate(), "/certificates/server.crt")
                    .withCopyToContainer(TestCertificates.privateKey(), "/certificates/server.key")
                    .withCopyFileToContainer(
                            MountableFile.forHostPath(TestCertificates.AUTHORITY_FILE, 0644),
                            "/certificates/authority.crt")
                    .withCopyToContainer(Transferable.of(settings), "/tmp/redis.conf")
                    .withCommand("redis-server", "/tmp/redis.conf")
                    .start();
            ApplicationContextRunner atRedis = application.withPropertyValues(
                    "GUARDIAN_REDIS_HOST=" + redis.getHost(),
                    "GUARDIAN_REDIS_PORT=" + redis.getMappedPort(REDIS_PORT),
                    "GUARDIAN_REDIS_PASSWORD=");

            atRedis.withPropertyValues(
                            "GUARDIAN_REDIS_SSL_CERTIFICATE=" + TestCertificates.CERTIFICATE_FILE,
                            "GUARDIAN_REDIS_SSL_PRIVATE_KEY=" + TestCertificates.PRIVATE_KEY_FILE)
                    .run(context -> assertThat(ping(context)).isEqualTo("PONG"));
            atRedis.run(context -> assertThatThrownBy(() -> ping(context)).isNotNull());
        }
    }

    @Test
    void whenSettingsDoNotFitTogether_thenServerDoesNotStart() {
        assertRefused("GUARDIAN_REDIS_SENTINEL_MASTER=guardian", "needs both the name of the master and the nodes");
        assertRefused("GUARDIAN_REDIS_SENTINEL_NODES=a:1,b:2", "needs both the name of the master and the nodes");
        assertRefused("GUARDIAN_REDIS_SSL_CERTIFICATE=/a.pem", "needs both the certificate and its private key");
        assertRefused("GUARDIAN_REDIS_SSL_CERTIFICATE_AUTHORITY=/missing.pem", "missing.pem");
    }

    private void assertRefused(String setting, String message) {
        application
                .withPropertyValues(setting)
                .run(context -> assertThat(context.getStartupFailure()).hasStackTraceContaining(message));
    }

    private static String ping(ApplicationContext context) {
        return context.getBean(StringRedisTemplate.class)
                .execute((RedisCallback<String>) RedisConnectionCommands::ping);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(RedisProperties.class)
    @Import(RedisConfig.class)
    static class TestConfiguration {}
}
