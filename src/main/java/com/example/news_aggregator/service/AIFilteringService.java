package com.example.news_aggregator.service;

import com.example.news_aggregator.model.Article;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Ranks articles by semantic similarity to a user's stated interests.
 */
@Service
public class AIFilteringService {

    private static final Logger log = LoggerFactory.getLogger(AIFilteringService.class);

    // MiniLM cosine scores for clearly related headlines sit around 0.25-0.6; the old 0.7
    // cut-off filtered out nearly everything and left personalised feeds empty.
    private static final double MIN_RELEVANCE = 0.25;
    // A strict cut-off can still empty a feed, so below this many matches show the ranked list instead.
    private static final int MIN_RESULTS = 3;

    private final TextEmbeddingService embeddings;

    public AIFilteringService(TextEmbeddingService embeddings) {
        this.embeddings = embeddings;
    }

    /**
     * Scores each article against the preferences, sorted most relevant first.
     * If the model is unavailable the articles come back unranked rather than failing the request.
     */
    public List<Article> rankByPreferences(List<Article> articles, String preferences) {
        if (articles.isEmpty() || preferences == null || preferences.isBlank()) {
            return articles;
        }
        try {
            List<String> texts = new ArrayList<>(articles.size() + 1);
            texts.add(preferences);
            for (Article article : articles) {
                texts.add(article.getTitle() + ". " + Objects.toString(article.getDescription(), ""));
            }

            List<float[]> vectors = embeddings.embed(texts);
            float[] preferenceVector = vectors.get(0);
            for (int i = 0; i < articles.size(); i++) {
                double similarity = 1 - CosineDistanceUtil.compute(preferenceVector, vectors.get(i + 1));
                articles.get(i).setRelevance(Math.round(similarity * 100) / 100.0);
            }

            List<Article> ranked = articles.stream()
                    .sorted(Comparator.comparing(Article::getRelevance).reversed())
                    .toList();
            List<Article> relevant = ranked.stream()
                    .filter(article -> article.getRelevance() >= MIN_RELEVANCE)
                    .toList();
            return relevant.size() >= MIN_RESULTS ? relevant : ranked;
        } catch (Exception e) {
            log.warn("Ranking skipped, returning articles unranked: {}", e.toString());
            return articles;
        }
    }
}
