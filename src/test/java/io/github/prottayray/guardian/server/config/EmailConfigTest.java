package io.github.prottayray.guardian.server.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import io.github.prottayray.guardian.server.enums.SmtpEncryption;
import io.github.prottayray.guardian.server.properties.SmtpProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;

class EmailConfigTest {

    private GreenMail server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop();
        }
    }

    @Test
    void whenServerRequiresSignIn_thenCredentialsAreSent() {
        start(ServerSetup.PROTOCOL_SMTP);
        server.setUser("guardian", "mail-password");

        send(SmtpEncryption.NONE, false, "mail-password");

        assertThat(server.getReceivedMessages()).hasSize(1);
        assertThatThrownBy(() -> send(SmtpEncryption.NONE, false, "wrong")).isInstanceOf(MailException.class);
    }

    @Test
    void whenServerDoesNotOfferStartTls_thenNothingIsSentUnencrypted() {
        start(ServerSetup.PROTOCOL_SMTP);
        server.setUser("guardian", "mail-password");

        assertThatThrownBy(() -> send(SmtpEncryption.STARTTLS, false, "mail-password"))
                .isInstanceOf(MailException.class);
        assertThat(server.getReceivedMessages()).isEmpty();
    }

    @Test
    void whenCertificateIsUntrusted_thenItIsOnlyAcceptedWithoutVerification() {
        start(ServerSetup.PROTOCOL_SMTPS);
        server.setUser("guardian", "mail-password");

        assertThatThrownBy(() -> send(SmtpEncryption.TLS, false, "mail-password"))
                .isInstanceOf(MailException.class);
        send(SmtpEncryption.TLS, true, "mail-password");

        assertThat(server.getReceivedMessages()).hasSize(1);
    }

    @Test
    void whenSettingsAreMissingOrEmpty_thenEmailIsOffAndNothingFails() {
        ApplicationContextRunner runner =
                new ApplicationContextRunner().withUserConfiguration(Settings.class, EmailConfig.class);

        runner.run(context -> assertUsable(context, false));
        runner.withPropertyValues(
                        "guardian.smtp.enabled=",
                        "guardian.smtp.port=",
                        "guardian.smtp.encryption=",
                        "guardian.smtp.skip-verify=")
                .run(context -> assertUsable(context, false));
        runner.withPropertyValues("guardian.smtp.enabled=true", "guardian.smtp.host=mail.test")
                .run(context -> assertUsable(context, false));
        runner.withPropertyValues(
                        "guardian.smtp.enabled=true",
                        "guardian.smtp.host=mail.test",
                        "guardian.smtp.from-address=guardian@guardian.test")
                .run(context -> assertUsable(context, true));
    }

    private static void assertUsable(AssertableApplicationContext context, boolean usable) {
        assertThat(context).hasNotFailed();
        assertThat(context.getBean(SmtpProperties.class).isUsable()).isEqualTo(usable);
    }

    @EnableConfigurationProperties(SmtpProperties.class)
    static class Settings {}

    private void start(String protocol) {
        server = new GreenMail(new ServerSetup(0, "localhost", protocol));
        server.start();
    }

    private void send(SmtpEncryption encryption, boolean skipVerify, String password) {
        int port = server.getSmtp() == null
                ? server.getSmtps().getPort()
                : server.getSmtp().getPort();
        SmtpProperties properties = new SmtpProperties(
                true,
                "localhost",
                port,
                "guardian",
                password,
                encryption,
                skipVerify,
                "guardian@guardian.test",
                "",
                "");
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.fromAddress());
        message.setTo("asha@guardian.test");
        message.setText("Hello");
        new EmailConfig().mailSender(properties).send(message);
    }
}
