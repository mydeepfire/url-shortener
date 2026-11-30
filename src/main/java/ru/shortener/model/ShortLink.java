package ru.shortener.model;

import java.time.Instant;
import java.util.UUID;

public class ShortLink {
    private final String shortCode;
    private final String originalUrl;
    private final UUID ownerId;
    private final Instant createdAt;
    private final Instant expiresAt;
    private int maxClicks;
    private int currentClicks;

    public ShortLink(
            String shortCode, String originalUrl, UUID ownerId, Instant createdAt, Instant expiresAt, int maxClicks) {
        this.shortCode = shortCode;
        this.originalUrl = originalUrl;
        this.ownerId = ownerId;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.maxClicks = maxClicks;
        this.currentClicks = 0;
    }

    public synchronized boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public synchronized boolean isLimitReached() {
        return currentClicks >= maxClicks;
    }

    public synchronized void incrementClicks() {
        this.currentClicks++;
    }

    public synchronized void setMaxClicks(int maxClicks) {
        this.maxClicks = maxClicks;
    }

    public String getShortCode() {
        return shortCode;
    }

    public String getOriginalUrl() {
        return originalUrl;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public synchronized int getMaxClicks() {
        return maxClicks;
    }

    public synchronized int getCurrentClicks() {
        return currentClicks;
    }
}
