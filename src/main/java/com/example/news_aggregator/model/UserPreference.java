package com.example.news_aggregator.model;

import jakarta.persistence.*;

/** One row per account: typed interests plus the app's learned state (reactions, streak, taste). */
@Entity
@Table(name = "user_preference", uniqueConstraints = @UniqueConstraint(columnNames = "userId"))
public class UserPreference {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The account's id (AppUser.id), taken from the login token, never from the request. */
    private String userId;
    private String preferredCategories;

    /** JSON written by the frontend; the backend only stores it. */
    @Column(columnDefinition = "text")
    private String state;

    public UserPreference() { }

    public UserPreference(String userId, String preferredCategories){
        this.userId = userId;
        this.preferredCategories = preferredCategories;
    }

    public Long getId() {
        return id;
    }
    public String getUserId() {
        return userId;
    }
    public String getPreferredCategories() {
        return preferredCategories;
    }
    public void setPreferredCategories(String preferredCategories) {
        this.preferredCategories = preferredCategories;
    }
    public String getState() {
        return state;
    }
    public void setState(String state) {
        this.state = state;
    }
}
