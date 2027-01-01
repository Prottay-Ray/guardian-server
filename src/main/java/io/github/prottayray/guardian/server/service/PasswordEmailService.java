package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.PasswordAction;
import io.github.prottayray.guardian.server.model.EmailMessage;
import io.github.prottayray.guardian.server.model.PasswordLink;
import io.github.prottayray.guardian.server.properties.GuardianProperties;
import io.github.prottayray.guardian.server.util.Lookup;
import io.github.prottayray.guardian.server.util.Texts;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordEmailService {

    private static final Map<PasswordAction, String> SUBJECTS = Map.of(
            PasswordAction.SETUP, "Set up your Guardian account",
            PasswordAction.RESET, "Reset your Guardian password");

    private final EmailService emails;
    private final TemplateEngine templates;
    private final GuardianProperties properties;

    public boolean send(AppUser recipient, PasswordLink link) {
        String subject = Lookup.require(SUBJECTS, link.action());
        Context context = new Context(
                Locale.ENGLISH,
                Map.of(
                        "title", subject,
                        "isSetup", link.action() == PasswordAction.SETUP,
                        "url", link.url(),
                        "code", link.code(),
                        "validity", Texts.describe(link.validity()),
                        "consoleUrl", properties.consoleUrl()));
        context.setVariable("name", Texts.toGreeting(recipient.getDisplayName()));
        boolean sent = emails.send(new EmailMessage(
                recipient.getEmail(),
                subject,
                templates.process("password.html", context),
                templates.process("password.txt", context)));
        log.info("Emailed the {} link of user {}: {}", link.action(), recipient.getId(), sent);
        return sent;
    }
}
