package com.example.news_aggregator.controller;

import com.example.news_aggregator.model.UserPreference;
import com.example.news_aggregator.service.AuthService;
import com.example.news_aggregator.service.UserPreferenceService;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's own interests and saved app state. There is no way to name another user. */
@RestController
@RequestMapping("/api/preferences")
public class UserPreferenceController {

    // Matches the column's default varchar(255)
    private static final int MAX_INTERESTS_LENGTH = 255;
    private static final int MAX_STATE_LENGTH = 200_000;

    private final UserPreferenceService service;
    private final AuthService auth;

    public UserPreferenceController(UserPreferenceService service, AuthService auth) {
        this.service = service;
        this.auth = auth;
    }

    /** interests: comma-separated, e.g. "AI chips, Formula 1". state: the app's JSON blob. */
    public record PreferencesView(String interests, String state) {
        static PreferencesView of(UserPreference p) {
            return new PreferencesView(p.getPreferredCategories(), p.getState());
        }
    }

    @GetMapping("/me")
    public PreferencesView mine(@AuthenticationPrincipal Jwt jwt) {
        return service.getPreferenceByUserId(jwt.getSubject())
                .map(PreferencesView::of)
                .orElse(new PreferencesView(null, null));
    }

    /** Fields left out (null) are kept; an empty interests string clears them. */
    @PutMapping("/me")
    public PreferencesView update(@AuthenticationPrincipal Jwt jwt, @RequestBody PreferencesView body) {
        String interests = body.interests() == null ? null : body.interests().strip();
        if (interests != null && interests.length() > MAX_INTERESTS_LENGTH) {
            throw new IllegalArgumentException("Interests must be at most " + MAX_INTERESTS_LENGTH + " characters.");
        }
        String state = body.state();
        if (state != null && (state.length() > MAX_STATE_LENGTH || !state.strip().startsWith("{"))) {
            throw new IllegalArgumentException("Saved state must be a JSON object under 200 KB.");
        }
        // A token outlives a deleted account; don't recreate data for it
        if (auth.findById(jwt.getSubject()).isEmpty()) {
            throw new CredentialsExpiredException("Account no longer exists.");
        }
        return PreferencesView.of(service.save(jwt.getSubject(), interests, state));
    }
}
