package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.enums.SmtpEncryption;
import io.github.prottayray.guardian.server.properties.SmtpProperties;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.util.StringUtils;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

@Configuration(proxyBeanMethods = false)
public class EmailConfig {

    private static final String TIMEOUT_MS = "10000";

    @Bean
    JavaMailSender mailSender(SmtpProperties smtp) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(smtp.host());
        sender.setPort(smtp.port());
        sender.setDefaultEncoding(StandardCharsets.UTF_8.name());
        Properties options = sender.getJavaMailProperties();
        if (StringUtils.hasText(smtp.username())) {
            sender.setUsername(smtp.username());
            sender.setPassword(smtp.password());
            options.setProperty("mail.smtp.auth", "true");
        }
        if (StringUtils.hasText(smtp.ehloIdentity())) {
            options.setProperty("mail.smtp.localhost", smtp.ehloIdentity());
        }
        if (StringUtils.hasText(smtp.fromAddress())) {
            // Ends the ID of a message. Otherwise that is the address of this computer in the internal network.
            options.setProperty("mail.from", smtp.fromAddress());
        }
        options.setProperty("mail.smtp.connectiontimeout", TIMEOUT_MS);
        options.setProperty("mail.smtp.timeout", TIMEOUT_MS);
        options.setProperty("mail.smtp.writetimeout", TIMEOUT_MS);
        encrypt(options, smtp);
        return sender;
    }

    @Bean
    TemplateEngine emailTemplates() {
        TemplateEngine engine = new TemplateEngine();
        engine.addTemplateResolver(resolver("*.html", TemplateMode.HTML));
        engine.addTemplateResolver(resolver("*.txt", TemplateMode.TEXT));
        return engine;
    }

    // STARTTLS is required once chosen, because an attacker could otherwise remove the offer and read along.
    private static void encrypt(Properties options, SmtpProperties smtp) {
        String startTls = Boolean.toString(smtp.encryption() == SmtpEncryption.STARTTLS);
        options.setProperty("mail.smtp.starttls.enable", startTls);
        options.setProperty("mail.smtp.starttls.required", startTls);
        options.setProperty("mail.smtp.ssl.enable", Boolean.toString(smtp.encryption() == SmtpEncryption.TLS));
        options.setProperty("mail.smtp.ssl.checkserveridentity", Boolean.toString(!smtp.skipVerify()));
        if (smtp.skipVerify()) {
            options.setProperty("mail.smtp.ssl.trust", "*");
        }
    }

    private static ClassLoaderTemplateResolver resolver(String pattern, TemplateMode mode) {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("email/");
        resolver.setResolvablePatterns(Set.of(pattern));
        resolver.setTemplateMode(mode);
        resolver.setCharacterEncoding(StandardCharsets.UTF_8.name());
        return resolver;
    }
}
