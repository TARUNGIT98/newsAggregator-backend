package com.example.news_aggregator.service;

import com.example.news_aggregator.config.SecurityConfig;
import com.example.news_aggregator.model.AppUser;
import com.example.news_aggregator.repository.AppUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class AuthService {

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final int MIN_PASSWORD = 8;
    private static final int MAX_PASSWORD_BYTES = 72; // BCrypt ignores anything past 72 bytes
    private static final int MAX_NAME = 60;

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final LoginAttemptLimiter limiter;
    private final Duration tokenTtl;
    // Compared against when the email is unknown, so a miss takes as long as a wrong password
    private final String dummyHash;

    public AuthService(AppUserRepository users, PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder,
                       LoginAttemptLimiter limiter, @Value("${app.jwt.ttl:7d}") Duration tokenTtl) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.limiter = limiter;
        this.tokenTtl = tokenTtl;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public record Session(String token, AppUser user) { }

    @Transactional
    public Session register(String email, String password, String name) {
        String normalised = normaliseEmail(email);
        if (!EMAIL.matcher(normalised).matches() || normalised.length() > 254) {
            throw new IllegalArgumentException("Please enter a valid email address.");
        }
        if (password == null || password.length() < MIN_PASSWORD) {
            throw new IllegalArgumentException("Use at least " + MIN_PASSWORD + " characters for your password.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException("That password is too long. Use at most 72 characters.");
        }
        String displayName = name == null || name.isBlank() ? normalised.substring(0, normalised.indexOf('@')) : name.strip();
        if (displayName.length() > MAX_NAME) {
            throw new IllegalArgumentException("Names can be at most " + MAX_NAME + " characters.");
        }
        if (users.existsByEmail(normalised)) {
            throw new EmailTakenException();
        }
        try {
            AppUser user = users.saveAndFlush(new AppUser(normalised, passwordEncoder.encode(password), displayName));
            return new Session(issueToken(user), user);
        } catch (DataIntegrityViolationException raceWithAnotherSignUp) {
            throw new EmailTakenException();
        }
    }

    @Transactional(readOnly = true)
    public Session login(String email, String password, String address) {
        String normalised = normaliseEmail(email);
        Optional<AppUser> user = users.findByEmail(normalised);
        // Counted before the (slow) password check, so parallel guesses all count
        LoginAttemptLimiter.Attempt attempt =
                limiter.begin(user.map(u -> u.getId().toString()).orElse(null), address);
        String hash = user.map(AppUser::getPasswordHash).orElse(dummyHash);
        boolean ok = password != null && passwordEncoder.matches(password, hash) && user.isPresent();
        if (!ok) {
            throw new BadCredentialsException("Wrong email or password.");
        }
        attempt.succeeded();
        return new Session(issueToken(user.get()), user.get());
    }

    @Transactional(readOnly = true)
    public Optional<AppUser> findById(String id) {
        try {
            return users.findById(UUID.fromString(id));
        } catch (IllegalArgumentException notAUuid) {
            return Optional.empty();
        }
    }

    private String issueToken(AppUser user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(SecurityConfig.ISSUER)
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(tokenTtl))
                .claim("name", user.getDisplayName())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private static String normaliseEmail(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }

    public static class EmailTakenException extends RuntimeException {
        public EmailTakenException() {
            super("An account with that email already exists. Try signing in.");
        }
    }
}
