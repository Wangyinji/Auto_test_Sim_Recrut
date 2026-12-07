package fr.isep.simrecrut.auth;

import fr.isep.simrecrut.i18n.ApiMessages;
import fr.isep.simrecrut.service.identity.IdentityManagementException;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Send verification messages through server-only SMTP credentials. */
@Component
public class PasswordResetMail {
    private final JavaMailSender sender;
    private final String username, password, from;
    private final boolean enabled;
    public PasswordResetMail(JavaMailSender sender,
            @Value("${spring.mail.username:}") String username,
            @Value("${spring.mail.password:}") String password,
            @Value("${simrecrut.mail.from:}") String from,
            @Value("${simrecrut.mail.enabled:false}") boolean enabled) {
        this.sender = sender; this.username = username; this.password = password; this.from = from.isBlank()?username:from;
        this.enabled = enabled;
    }
    public boolean available() { return enabled && !username.isBlank() && !password.isBlank() && !from.isBlank(); }
    public void send(String email, String code) {
        if (!enabled) throw IdentityManagementException.unavailable();
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from); message.setTo(email);
        var locale = ApiMessages.currentLocale();
        message.setSubject(ApiMessages.text("mail.passwordReset.subject", locale));
        message.setText(ApiMessages.format("mail.passwordReset.body", locale, Map.of("code", code)));
        sender.send(message);
    }
}
