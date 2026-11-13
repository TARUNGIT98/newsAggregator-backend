package com.example.news_aggregator.controller;

import com.example.news_aggregator.model.Article;
import com.example.news_aggregator.model.UserPreference;
import com.example.news_aggregator.service.AIFilteringService;
import com.example.news_aggregator.service.NewsFetcherService;
import com.example.news_aggregator.service.UserPreferenceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@RestController
@RequestMapping("/api/news")
public class NewsController {

    private static final Logger log = LoggerFactory.getLogger(NewsController.class);

    private final NewsFetcherService newsFetcherService;
    private final UserPreferenceService userPreferenceService;
    private final AIFilteringService aiFilteringService;

    public NewsController(NewsFetcherService newsFetcherService,
                          UserPreferenceService userPreferenceService,
                          AIFilteringService aiFilteringService) {
        this.newsFetcherService = newsFetcherService;
        this.userPreferenceService = userPreferenceService;
        this.aiFilteringService = aiFilteringService;
    }

    @GetMapping
    public List<Article> getNews(@RequestParam(required = false) String category,
                                 @RequestParam(required = false) String userId,
                                 @RequestParam(required = false) String country) {
        // Blank values fall back to defaults; older clients sent category="" on first load.
        String cat = normalise(category, "general");
        String cc = normalise(country, "us");
        if (!NewsFetcherService.CATEGORIES.contains(cat)) {
            throw new IllegalArgumentException("Unknown category: " + category);
        }
        if (!NewsFetcherService.COUNTRIES.containsKey(cc)) {
            throw new IllegalArgumentException("Unsupported region: " + country);
        }

        List<Article> articles = newsFetcherService.fetch(cat, cc);

        if (userId != null && !userId.isBlank()) {
            Optional<UserPreference> preference = Optional.empty();
            try {
                preference = userPreferenceService.getPreferenceByUserId(userId.trim());
            } catch (DataAccessException e) {
                // A database outage shouldn't take the news feed down with it
                log.warn("Preferences unavailable, serving unranked feed: {}", e.getMostSpecificCause().toString());
            }
            if (preference.isPresent()) {
                articles = aiFilteringService.rankByPreferences(articles, preference.get().getPreferredCategories());
            }
        }
        return articles;
    }

    private static String normalise(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim().toLowerCase(Locale.ROOT);
    }
}
