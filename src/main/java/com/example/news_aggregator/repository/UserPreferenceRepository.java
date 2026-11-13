package com.example.news_aggregator.repository;

import com.example.news_aggregator.model.UserPreference;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserPreferenceRepository extends JpaRepository<UserPreference, Long> {
    Optional<UserPreference> findFirstByUserId(String userId);
}
