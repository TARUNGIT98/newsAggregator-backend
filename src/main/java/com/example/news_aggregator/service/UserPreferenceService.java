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
     * Updates the user's row, or creates it. Null arguments leave that field as it is,
     * so interests and state can be saved separately.
     */
    @Transactional
    public UserPreference save(String userId, String preferredCategories, String state) {
        UserPreference preference = repository.findFirstByUserId(userId)
                .orElseGet(() -> new UserPreference(userId, null));
        if (preferredCategories != null) {
            preference.setPreferredCategories(preferredCategories.isBlank() ? null : preferredCategories);
        }
        if (state != null) {
            preference.setState(state);
        }
        return repository.save(preference);
    }

    @Transactional(readOnly = true)
    public Optional<UserPreference> getPreferenceByUserId(String userId) {
        return repository.findFirstByUserId(userId);
    }
}
