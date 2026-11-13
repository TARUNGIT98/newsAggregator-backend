package com.example.news_aggregator.controller;

import com.example.news_aggregator.model.UserPreference;
import com.example.news_aggregator.service.UserPreferenceService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/preferences")
public class UserPreferenceController {

    private static final int MAX_INTERESTS_LENGTH = 500;

    private final UserPreferenceService service;

    public UserPreferenceController(UserPreferenceService service) {
        this.service = service;
    }

    /** Creates or replaces a user's interests, e.g. {"preferredCategories": "AI chips, Formula 1"}. */
    @PostMapping("/update/{userId}")
    public UserPreference updatePreference(@PathVariable String userId,
                                           @RequestBody UserPreference preference) {
        String interests = preference.getPreferredCategories();
        if (userId.isBlank() || interests == null || interests.isBlank()) {
            throw new IllegalArgumentException("Both a user ID and some interests are required.");
        }
        if (interests.length() > MAX_INTERESTS_LENGTH) {
            throw new IllegalArgumentException("Interests must be at most " + MAX_INTERESTS_LENGTH + " characters.");
        }
        return service.savePreference(userId.trim(), interests.trim());
    }

    @GetMapping("/{userId}")
    public ResponseEntity<UserPreference> getPreference(@PathVariable String userId) {
        return service.getPreferenceByUserId(userId.trim())
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}
