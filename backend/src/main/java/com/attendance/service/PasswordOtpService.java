package com.attendance.service;

import jakarta.annotation.PreDestroy;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;

@Service
public class PasswordOtpService {
    public static final String INVALID_CODE = "Invalid or expired verification code. Request a new code if needed.";
    private static final String UNAVAILABLE = "Email verification is unavailable. Contact your administrator.";
    private static final Logger LOG = LoggerFactory.getLogger(PasswordOtpService.class);
    private static final Duration VALIDITY = Duration.ofMinutes(10);
    private static final Duration RATE_WINDOW = Duration.ofMinutes(1);
    private static final int MAX_ATTEMPTS = 5;
    private static final int MAX_TRACKED = 10_000;
    private final AuthService auth;
    private final ObjectProvider<JavaMailSender> mail;
    private final String from;
    private final SecureRandom random = new SecureRandom();
    private final Map<UUID, Challenge> challenges = new ConcurrentHashMap<>();
    private final Map<String, Window> sendWindows = new HashMap<>();
    private final ThreadPoolExecutor sender = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(32));

    private record Window(Instant until, int count) {}

    private static final class Challenge {
        final AuthService.PasswordDestination account;
        final boolean change;
        final byte[] verifier;
        final Instant expiresAt;
        int attempts;

        Challenge(AuthService.PasswordDestination account, boolean change, byte[] verifier, Instant expiresAt) {
            this.account = account;
            this.change = change;
            this.verifier = verifier;
            this.expiresAt = expiresAt;
        }
    }

    public PasswordOtpService(AuthService auth, ObjectProvider<JavaMailSender> mail,
                              @Value("${app.auth.password-email-from}") String from) {
        this.auth = auth;
        this.mail = mail;
        this.from = from;
    }

    public UUID request(String identifier, boolean change, String language, String address) {
        JavaMailSender transport = mail.getIfAvailable();
        if (transport == null || from.isBlank()) throw new ResponseStatusException(SERVICE_UNAVAILABLE, UNAVAILABLE);
        if (!allow("address:" + address, 10)) {
            throw new ResponseStatusException(TOO_MANY_REQUESTS, "Too many verification requests. Try again in a minute.");
        }
        UUID id = UUID.randomUUID();
        try {
            sender.execute(() -> send(transport, id, identifier.trim(), change, "ar".equals(language)));
        } catch (RejectedExecutionException ex) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, UNAVAILABLE);
        }
        return id;
    }

    private void send(JavaMailSender transport, UUID id, String identifier, boolean change, boolean arabic) {
        try {
            var account = auth.passwordDestination(identifier).orElse(null);
            if (account == null) return;
            InternetAddress address = new InternetAddress(account.email(), true);
            address.validate();
            if (address.isGroup() || !allow("account:" + account.userId(), 1)) return;
            Instant now = Instant.now();
            challenges.entrySet().removeIf(entry -> !entry.getValue().expiresAt.isAfter(now));
            if (challenges.size() >= MAX_TRACKED) return;
            String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
            Challenge challenge = new Challenge(account, change, verifier(id, code), now.plus(VALIDITY));
            challenges.put(id, challenge);

            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(address.getAddress());
            message.setSubject(arabic ? "رمز التحقق لتطبيق الحضور" : "TimeAttendace verification code");
            message.setText(arabic
                    ? "رمز التحقق هو: " + code + "\nتنتهي صلاحيته بعد 10 دقائق ويمكن استخدامه مرة واحدة."
                    : "Your verification code is " + code + ". It expires in 10 minutes and can be used once.");
            transport.send(message);
        } catch (AddressException | MailException ex) {
            challenges.remove(id);
            LOG.warn("Password verification email could not be sent ({})", ex.getClass().getSimpleName());
        } catch (RuntimeException ex) {
            challenges.remove(id);
            LOG.error("Password verification request could not be processed ({})", ex.getClass().getSimpleName());
        }
    }

    public void complete(UUID id, String code, String currentPassword, String newPassword, String address) {
        if (!allow("verify:" + address, 30)) {
            throw new ResponseStatusException(TOO_MANY_REQUESTS, "Too many verification requests. Try again in a minute.");
        }
        Challenge challenge = challenges.get(id);
        if (challenge == null) throw new IllegalArgumentException(INVALID_CODE);
        synchronized (challenge) {
            if (challenges.get(id) != challenge || !challenge.expiresAt.isAfter(Instant.now())) {
                challenges.remove(id);
                throw new IllegalArgumentException(INVALID_CODE);
            }
            if (++challenge.attempts == MAX_ATTEMPTS) challenges.remove(id);
            if (!MessageDigest.isEqual(challenge.verifier, verifier(id, code))) {
                throw new IllegalArgumentException(INVALID_CODE);
            }
            auth.changePasswordWithEmail(challenge.account, challenge.change, currentPassword, newPassword);
            challenges.remove(id);
        }
    }

    private synchronized boolean allow(String key, int limit) {
        Instant now = Instant.now();
        sendWindows.entrySet().removeIf(entry -> !entry.getValue().until().isAfter(now));
        Window window = sendWindows.get(key);
        if (window == null && sendWindows.size() >= MAX_TRACKED) return false;
        if (window != null && window.count() >= limit) return false;
        sendWindows.put(key, window == null
                ? new Window(now.plus(RATE_WINDOW), 1)
                : new Window(window.until(), window.count() + 1));
        return true;
    }

    private static byte[] verifier(UUID id, String code) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest((id + ":" + code).getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @PreDestroy
    void stop() {
        sender.shutdownNow();
    }
}
