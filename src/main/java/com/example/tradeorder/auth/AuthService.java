package com.example.tradeorder.auth;

import com.example.tradeorder.audit.AuditService;
import com.example.tradeorder.user.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class AuthService {
    private final UserRepository users; private final PasswordEncoder passwords; private final JwtEncoder encoder; private final AuditService audit;
    private final long expiry;
    public AuthService(UserRepository users, PasswordEncoder passwords, JwtEncoder encoder, AuditService audit,
                       @Value("${app.jwt.expiry-seconds}") long expiry) {
        this.users=users; this.passwords=passwords; this.encoder=encoder; this.audit=audit; this.expiry=expiry;
    }
    @Transactional public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.findByEmailIgnoreCase(email).isPresent()) throw new org.springframework.dao.DuplicateKeyException("Email is already registered");
        User user = users.save(new User(email, request.fullName().trim(), passwords.encode(request.password()), UserRole.USER, Instant.now()));
        audit.record("USER", user.getId(), "REGISTERED", null, "{\"email\":\"" + email + "\"}");
        return issue(user);
    }
    @Transactional public AuthResponse login(LoginRequest request) {
        User user = users.findByEmailIgnoreCase(request.email().trim()).orElse(null);
        if (user == null || user.getPasswordHash().equals("!disabled") || !passwords.matches(request.password(), user.getPasswordHash()))
            throw new BadCredentialsException("Invalid email or password");
        audit.record("USER", user.getId(), "LOGIN", null, null);
        return issue(user);
    }
    private AuthResponse issue(User user) {
        Instant now=Instant.now();
        JwtClaimsSet claims=JwtClaimsSet.builder().issuer("trade-order-service").subject(user.getId().toString()).issuedAt(now).expiresAt(now.plusSeconds(expiry)).claim("roles", List.of(user.getRole().name())).build();
        String token=encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new AuthResponse(token, "Bearer", expiry, user.getId(), user.getRole().name());
    }
}
