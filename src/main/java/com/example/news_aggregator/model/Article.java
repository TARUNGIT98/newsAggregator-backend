package com.example.news_aggregator.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Article {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Source(String name) { }

    private String title;
    private String description;
    private String url;
    private String urlToImage;
    private String publishedAt;
    private Source source;
    private String summary;
    // Set only when a feed is ranked against a user's interests
    private Double relevance;

    public Article() { }

    public Article(Article other) {
        this.title = other.title;
        this.description = other.description;
        this.url = other.url;
        this.urlToImage = other.urlToImage;
        this.publishedAt = other.publishedAt;
        this.source = other.source;
        this.summary = other.summary;
        this.relevance = other.relevance;
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }

    public String getUrlToImage() { return urlToImage; }
    public void setUrlToImage(String urlToImage) { this.urlToImage = urlToImage; }

    public String getPublishedAt() { return publishedAt; }
    public void setPublishedAt(String publishedAt) { this.publishedAt = publishedAt; }

    public Source getSource() { return source; }
    public void setSource(Source source) { this.source = source; }

    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }

    public Double getRelevance() { return relevance; }
    public void setRelevance(Double relevance) { this.relevance = relevance; }
}
