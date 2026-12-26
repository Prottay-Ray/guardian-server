package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.model.EmailMessage;
import io.github.prottayray.guardian.server.properties.SmtpProperties;
import io.github.prottayray.guardian.server.util.Texts;
import jakarta.annotation.PostConstruct;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    private static final String LOGO_ID = "logo";
    private static final ClassPathResource LOGO = new ClassPathResource("email/logo.png");

    private final SmtpProperties smtp;
    private final JavaMailSender sender;
    private final MeterService meters;

    @PostConstruct
    void reportSettings() {
        if (isEnabled()) {
            log.info("Emails are sent through {}:{}", smtp.host(), smtp.port());
        } else if (smtp.enabled()) {
            log.warn("Email stays off, because the SMTP host or the sender address is missing");
        } else {
            log.info("Email is off");
        }
    }

    public boolean isEnabled() {
        return smtp.isUsable();
    }

    // Returns false when the mail server could not be reached or did not accept the message.
    public boolean send(EmailMessage message) {
        try {
            sender.send(mimeMessage -> write(message, mimeMessage));
            meters.countEmail(true);
            log.info("Sent an email through {}:{}", smtp.host(), smtp.port());
            return true;
        } catch (MailException exception) {
            Throwable cause = NestedExceptionUtils.getMostSpecificCause(exception);
            meters.countEmail(false);
            log.error(
                    "Could not send an email through {}:{}: {}: {}",
                    smtp.host(),
                    smtp.port(),
                    cause.getClass().getSimpleName(),
                    Texts.withoutEmails(cause.getMessage()));
            return false;
        }
    }

    private void write(EmailMessage message, MimeMessage target)
            throws MessagingException, UnsupportedEncodingException {
        MimeMessageHelper helper =
                new MimeMessageHelper(target, MimeMessageHelper.MULTIPART_MODE_RELATED, StandardCharsets.UTF_8.name());
        helper.setFrom(smtp.fromAddress(), smtp.fromName());
        helper.setTo(message.recipient());
        helper.setSubject(message.subject());
        helper.setText(message.text(), message.html());
        helper.addInline(LOGO_ID, LOGO);
        // Keeps mailboxes from answering with an out-of-office reply.
        target.setHeader("Auto-Submitted", "auto-generated");
        target.setHeader("X-Auto-Response-Suppress", "All");
    }
}
