package com.attendance.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class PasswordOtpServiceTest {
    private static final String ADDRESS = "127.0.0.1";
    private static final String RECIPIENT = System.getProperty("otp.test.recipient", "recipient@example.test");
    private static final AuthService.PasswordDestination ACCOUNT =
            new AuthService.PasswordDestination("test-user", RECIPIENT, "stored-password-hash");
    private record PasswordUpdate(AuthService.PasswordDestination account, boolean change, String current, String next) {}

    private final LinkedBlockingQueue<SimpleMailMessage> outbox = new LinkedBlockingQueue<>();
    private final LinkedBlockingQueue<PasswordUpdate> updates = new LinkedBlockingQueue<>();
    private final AuthService auth = new AuthService() {
        @Override
        Optional<PasswordDestination> passwordDestination(String identifier) {
            return "test-user".equals(identifier) ? Optional.of(ACCOUNT) : Optional.empty();
        }

        @Override
        public void changePasswordWithEmail(PasswordDestination account, boolean change, String current, String next) {
            updates.add(new PasswordUpdate(account, change, current, next));
        }
    };
    private final JavaMailSender mail = new JavaMailSenderImpl() {
        @Override
        public void send(SimpleMailMessage message) {
            outbox.add(message);
        }
    };
    private final ObjectProvider<JavaMailSender> transport = new ObjectProvider<>() {
        @Override
        public JavaMailSender getIfAvailable() {
            return mail;
        }
    };
    private final PasswordOtpService service = new PasswordOtpService(auth, transport, "sender@example.test");

    @AfterEach
    void stop() {
        service.stop();
    }

    @Test
    void sendsOnlyToTheRegisteredEmailAndAcceptsTheCodeOnce() throws InterruptedException {
        UUID id = request(false);
        String code = deliveredCode();
        assertThrows(IllegalArgumentException.class,
                () -> service.complete(UUID.randomUUID(), code, null, "New12345", ADDRESS));
        service.complete(id, code, null, "New12345", ADDRESS);
        assertThrows(IllegalArgumentException.class, () -> service.complete(id, code, null, "New12345", ADDRESS));
        assertEquals(new PasswordUpdate(ACCOUNT, false, null, "New12345"), updates.poll());
        assertTrue(updates.isEmpty());
    }

    @Test
    void limitsWrongCodesAndForwardsCurrentPasswordOnlyForTheRequestedMode() throws InterruptedException {
        UUID id = request(true);
        String correct = deliveredCode();
        String wrong = correct.equals("000000") ? "111111" : "000000";
        for (int attempt = 0; attempt < 4; attempt++) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.complete(id, wrong, "Old12345", "New12345", ADDRESS));
        }
        assertTrue(updates.isEmpty());
        service.complete(id, correct, "Old12345", "New12345", ADDRESS);
        assertEquals(new PasswordUpdate(ACCOUNT, true, "Old12345", "New12345"), updates.poll());
    }

    @Test
    void rejectsTheCorrectCodeAfterFiveFailedAttempts() throws InterruptedException {
        UUID id = request(false);
        String correct = deliveredCode();
        String wrong = correct.equals("000000") ? "111111" : "000000";
        for (int attempt = 0; attempt < 5; attempt++) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.complete(id, wrong, null, "New12345", ADDRESS));
        }
        assertThrows(IllegalArgumentException.class,
                () -> service.complete(id, correct, null, "New12345", ADDRESS));
        assertTrue(updates.isEmpty());
    }

    @Test
    void reportsEmailUnavailableWhenSmtpIsMissing() {
        var disabled = new PasswordOtpService(auth, transport, "");
        var error = assertThrows(ResponseStatusException.class,
                () -> disabled.request("test-user", false, "en", ADDRESS));
        assertEquals(503, error.getStatusCode().value());
        assertTrue(outbox.isEmpty());
    }

    private UUID request(boolean change) {
        return service.request("test-user", change, "en", ADDRESS);
    }

    private String deliveredCode() throws InterruptedException {
        SimpleMailMessage message = outbox.poll(3, TimeUnit.SECONDS);
        assertNotNull(message);
        assertArrayEquals(new String[]{RECIPIENT}, message.getTo());
        var match = Pattern.compile("\\b[0-9]{6}\\b").matcher(message.getText());
        assertTrue(match.find());
        return match.group();
    }
}
