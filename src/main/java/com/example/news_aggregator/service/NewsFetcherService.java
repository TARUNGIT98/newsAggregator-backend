package com.example.news_aggregator.service;

import com.example.news_aggregator.model.Article;
import com.example.news_aggregator.model.NewsResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class NewsFetcherService {

    private static final Logger log = LoggerFactory.getLogger(NewsFetcherService.class);

    public static final Set<String> CATEGORIES = Set.of(
            "business", "entertainment", "general", "health", "science", "sports", "technology");

    public static final Map<String, String> COUNTRIES = Map.of(
            "us", "United States", "gb", "United Kingdom", "in", "India",
            "ca", "Canada", "au", "Australia", "sg", "Singapore");

    private static final int PAGE_SIZE = 30;

    private record CacheEntry(List<Article> articles, Instant fetchedAt) { }

    private final RestClient http;
    private final TextSummarizationService summarizer;
    private final String apiKey;
    private final String baseUrl;
    private final Duration cacheTtl;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public NewsFetcherService(RestClient.Builder builder,
                              TextSummarizationService summarizer,
                              @Value("${newsapi.apiKey}") String apiKey,
                              @Value("${newsapi.baseUrl}") String baseUrl,
                              @Value("${newsapi.cacheMinutes:15}") long cacheMinutes) {
        SimpleClientHttpRequestFactory timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(Duration.ofSeconds(5));
        timeouts.setReadTimeout(Duration.ofSeconds(10));
        this.http = builder.requestFactory(timeouts).build();
        this.summarizer = summarizer;
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.cacheTtl = Duration.ofMinutes(cacheMinutes);
    }

    /** Returns copies, so callers can rank or annotate them without touching the cache. */
    public List<Article> fetch(String category, String country) {
        String key = category + "|" + country;
        CacheEntry entry = cache.get(key);
        if (entry == null || entry.fetchedAt().plus(cacheTtl).isBefore(Instant.now())) {
            entry = new CacheEntry(load(category, country), Instant.now());
            cache.put(key, entry);
        }
        return entry.articles().stream()
                .map(Article::new)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private List<Article> load(String category, String country) {
        URI uri = "us".equals(country)
                ? UriComponentsBuilder.fromUriString(baseUrl).path("/top-headlines")
                    .queryParam("category", category)
                    .queryParam("country", country)
                    .queryParam("pageSize", PAGE_SIZE)
                    .encode().build().toUri()
                // NewsAPI's free top-headlines feed is effectively US-only, so other regions search instead.
                : UriComponentsBuilder.fromUriString(baseUrl).path("/everything")
                    .queryParam("q", category + " " + COUNTRIES.get(country))
                    .queryParam("language", "en")
                    .queryParam("sortBy", "publishedAt")
                    .queryParam("pageSize", PAGE_SIZE)
                    .encode().build().toUri();

        NewsResponse response;
        try {
            // Key in a header rather than the query string, so it never appears in URLs or logs.
            response = http.get().uri(uri).header("X-Api-Key", apiKey)
                    .retrieve().body(NewsResponse.class);
        } catch (RestClientResponseException e) {
            log.warn("NewsAPI returned {} for {}", e.getStatusCode(), uri.getPath());
            throw new NewsUnavailableException(switch (e.getStatusCode().value()) {
                case 429 -> "The daily news quota has been used up. Please try again later.";
                case 401 -> "The news provider rejected our API key.";
                default -> "The news provider returned an error. Please try again shortly.";
            }, e);
        } catch (RestClientException e) {
            throw new NewsUnavailableException("The news provider could not be reached.", e);
        }

        if (response == null || !"ok".equals(response.getStatus()) || response.getArticles() == null) {
            throw new NewsUnavailableException("The news provider returned an unexpected response.");
        }

        return response.getArticles().stream()
                // NewsAPI keeps placeholders for pulled stories
                .filter(a -> a.getTitle() != null && a.getUrl() != null && !"[Removed]".equals(a.getTitle()))
                .peek(a -> a.setSummary(summarizer.summarizeText(a.getDescription())))
                .toList();
    }
}
