package fr.isep.simrecrut.integration.mail;

import fr.isep.simrecrut.config.properties.RegistrationProperties;
import fr.isep.simrecrut.i18n.ApiMessages;
import java.util.Map;
import fr.isep.simrecrut.service.identity.RegistrationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
@Profile("!resume-workspace")
public class RegistrationMailSender {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(RegistrationMailSender.class);

    private final JavaMailSender sender;
    private final RegistrationProperties properties;
    private final String from;
    private final boolean enabled;

    public RegistrationMailSender(
            JavaMailSender sender,
            RegistrationProperties properties,
            @Value("${simrecrut.mail.from:}") String configuredFrom,
            @Value("${spring.mail.username:}") String username,
            @Value("${simrecrut.mail.enabled:false}") boolean enabled) {
        this.sender = sender;
        this.properties = properties;
        this.from = configuredFrom.isBlank() ? username : configuredFrom;
        this.enabled = enabled;
    }

    public void sendRegistrationCode(String email, String code) {
        if (!enabled || from.isBlank()) {
            throw RegistrationException.unavailable();
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        var locale = ApiMessages.currentLocale();
        message.setSubject(ApiMessages.text("mail.registration.subject", locale));
        message.setText(ApiMessages.format("mail.registration.body", locale,
                Map.of("code", code, "seconds", Long.toString(properties.codeTtl().toSeconds()))));

        try {
            sender.send(message);
        } catch (MailException exception) {
            Throwable cause = exception;
            while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
            LOG.warn("Registration mail delivery failed: {}, cause={}",
                    exception.getClass().getSimpleName(), cause.getClass().getSimpleName());
            throw RegistrationException.unavailable();
        }
    }
}
