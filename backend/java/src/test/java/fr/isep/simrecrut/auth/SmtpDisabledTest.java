package fr.isep.simrecrut.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fr.isep.simrecrut.config.properties.RegistrationProperties;
import fr.isep.simrecrut.integration.mail.RegistrationMailSender;
import fr.isep.simrecrut.service.identity.IdentityManagementException;
import fr.isep.simrecrut.service.identity.RegistrationException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;

class SmtpDisabledTest {
    @Test void disabledSmtpNeverSendsRegistrationOrRecoveryMailEvenWithCredentials() {
        var sender = mock(JavaMailSender.class);
        var properties = new RegistrationProperties(Duration.ofMinutes(10), Duration.ofSeconds(60),
                5, 5, 30, 500, 60, "test-only");
        var registration = new RegistrationMailSender(sender, properties, "mail@example.test", "", false);
        var recovery = new PasswordResetMail(sender, "mail@example.test", "test-only", "", false);

        assertThrows(RegistrationException.class,
                () -> registration.sendRegistrationCode("recipient@example.test", "123456"));
        assertFalse(recovery.available());
        assertThrows(IdentityManagementException.class,
                () -> recovery.send("recipient@example.test", "123456"));
        verifyNoInteractions(sender);
    }
}
