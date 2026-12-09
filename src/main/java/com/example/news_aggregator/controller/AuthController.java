package com.example.news_aggregator.controller;

import com.example.news_aggregator.model.AppUser;
import com.example.news_aggregator.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    public record RegisterRequest(String email, String password, String name) { }
    public record LoginRequest(String email, String password) { }
    public record UserView(String id, String email, String name) {
        static UserView of(AppUser u) {
            return new UserView(u.getId().toString(), u.getEmail(), u.getDisplayName());
        }
    }
    public record AuthResponse(String token, UserView user) {
        static AuthResponse of(AuthService.Session s) {
            return new AuthResponse(s.token(), UserView.of(s.user()));
        }
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@RequestBody RegisterRequest body) {
        AuthService.Session session = auth.register(body.email(), body.password(), body.name());
        return ResponseEntity.status(HttpStatus.CREATED).body(AuthResponse.of(session));
    }

    @PostMapping("/login")
    public AuthResponse login(@RequestBody LoginRequest body, HttpServletRequest request) {
        return AuthResponse.of(auth.login(body.email(), body.password(), clientAddress(request)));
    }

    @GetMapping("/me")
    public ResponseEntity<UserView> me(@AuthenticationPrincipal Jwt jwt) {
        // A valid token for a deleted account is treated as signed out
        return auth.findById(jwt.getSubject())
                .map(u -> ResponseEntity.ok(UserView.of(u)))
                .orElse(ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
    }

    /**
     * Render's proxy appends the address it saw to X-Forwarded-For, so the last entry is the
     * real caller. Earlier entries come from the client and can be made up.
     */
    static String clientAddress(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String[] hops = forwarded.split(",");
            String last = hops[hops.length - 1].strip();
            if (!last.isEmpty()) {
                return last;
            }
        }
        return request.getRemoteAddr();
    }
}
