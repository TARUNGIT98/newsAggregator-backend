package com.example.news_aggregator.service;

import com.example.news_aggregator.model.UserPreference;
import com.example.news_aggregator.repository.UserPreferenceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class UserPreferenceService {

    private final UserPreferenceRepository repository;

    public UserPreferenceService(UserPreferenceRepository repository) {
        this.repository = repository;
    }

    /**
     * Updates the existing row for this user, or creates one. Saving a fresh object every time
     * broke the unique userId constraint on the second update.
     */
    @Transactional
    public UserPreference savePreference(String userId, String preferredCategories) {
        UserPreference preference = repository.findFirstByUserId(userId)
                .orElseGet(() -> new UserPreference(userId, null));
        preference.setPreferredCategories(preferredCategories);
        return repository.save(preference);
    }

    @Transactional(readOnly = true)
    public Optional<UserPreference> getPreferenceByUserId(String userId) {
        return repository.findFirstByUserId(userId);
    }
}
