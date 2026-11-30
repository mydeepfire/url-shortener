package ru.shortener.service;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import ru.shortener.config.AppConfig;
import ru.shortener.model.ShortLink;
import ru.shortener.repository.LinkRepository;

public class LinkService {
    private static final String BASE62 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";

    private final LinkRepository repository;
    private final AppConfig config;
    private final BrowserOpener browserOpener;
    private final NotificationService notificationService;
    private final Clock clock;
    private ScheduledExecutorService scheduler;

    public LinkService(
            LinkRepository repository,
            AppConfig config,
            BrowserOpener browserOpener,
            NotificationService notificationService,
            Clock clock) {
        this.repository = repository;
        this.config = config;
        this.browserOpener = browserOpener;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    public void startCleanupTask() {
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "link-cleanup-thread");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleAtFixedRate(
                this::cleanupExpiredLinks,
                config.getCleanupIntervalSeconds(),
                config.getCleanupIntervalSeconds(),
                TimeUnit.SECONDS);
    }

    public void stopCleanupTask() {
        if (scheduler != null && !scheduler.isShutdown()) {
            scheduler.shutdownNow();
        }
    }

    public ShortLink createShortLink(String originalUrl, UUID userId, Integer customMaxClicks) {
        validateUrl(originalUrl);
        if (userId == null) {
            throw new IllegalArgumentException("UUID пользователя не может быть null");
        }

        int maxClicks = (customMaxClicks != null) ? customMaxClicks : config.getDefaultMaxClicks();
        if (maxClicks <= 0) {
            throw new IllegalArgumentException("Лимит переходов должен быть больше 0");
        }

        String shortCode = generateUniqueCode(originalUrl, userId);
        Instant now = Instant.now(clock);
        Instant expiresAt = now.plusSeconds(config.getDefaultTtlSeconds());

        ShortLink link = new ShortLink(shortCode, originalUrl, userId, now, expiresAt, maxClicks);
        repository.save(link);
        return link;
    }

    public String openLink(String rawInput) {
        String code = extractCode(rawInput);
        ShortLink link = repository
                .findByCode(code)
                .orElseThrow(() -> new IllegalArgumentException("Ссылка не найдена или была удалена: " + rawInput));

        Instant now = Instant.now(clock);
        synchronized (link) {
            if (link.isExpired(now)) {
                repository.deleteByCode(code);
                notificationService.notifyUser(
                        link.getOwnerId(),
                        "Срок действия ссылки " + formatFullShortUrl(code) + " истёк. Создайте новую ссылку.");
                throw new IllegalStateException("Срок действия ссылки истёк.");
            }

            if (link.isLimitReached()) {
                notificationService.notifyUser(
                        link.getOwnerId(),
                        "Лимит переходов по ссылке " + formatFullShortUrl(code) + " исчерпан. Создайте новую ссылку.");
                throw new IllegalStateException("Лимит переходов по ссылке исчерпан.");
            }

            link.incrementClicks();
            if (link.isLimitReached()) {
                notificationService.notifyUser(
                        link.getOwnerId(),
                        "Достигнут последний разрешённый переход по ссылке " + formatFullShortUrl(code)
                                + ". Дальнейшие переходы заблокированы.");
            }
        }

        try {
            browserOpener.open(link.getOriginalUrl());
        } catch (Exception e) {
            throw new RuntimeException("Не удалось открыть браузер для URL: " + link.getOriginalUrl(), e);
        }
        return link.getOriginalUrl();
    }

    public void updateMaxClicks(String rawInput, UUID requesterId, int newMaxClicks) {
        if (newMaxClicks <= 0) {
            throw new IllegalArgumentException("Новый лимит переходов должен быть больше 0");
        }
        String code = extractCode(rawInput);
        ShortLink link = getOwnedLink(code, requesterId);
        link.setMaxClicks(newMaxClicks);
    }

    public void deleteLink(String rawInput, UUID requesterId) {
        String code = extractCode(rawInput);
        getOwnedLink(code, requesterId);
        repository.deleteByCode(code);
    }

    public List<ShortLink> getUserLinks(UUID userId) {
        cleanupExpiredLinks();
        return repository.findByOwner(userId);
    }

    public int cleanupExpiredLinks() {
        Instant now = Instant.now(clock);
        int removed = 0;
        for (ShortLink link : repository.findAll()) {
            if (link.isExpired(now)) {
                repository.deleteByCode(link.getShortCode());
                notificationService.notifyUser(
                        link.getOwnerId(),
                        "Ссылка " + formatFullShortUrl(link.getShortCode())
                                + " автоматически удалена по истечении срока жизни.");
                removed++;
            }
        }
        return removed;
    }

    public String formatFullShortUrl(String shortCode) {
        return config.getBaseUrl() + shortCode;
    }

    private ShortLink getOwnedLink(String code, UUID requesterId) {
        ShortLink link = repository
                .findByCode(code)
                .orElseThrow(() -> new IllegalArgumentException("Ссылка не найдена: " + code));
        if (!link.getOwnerId().equals(requesterId)) {
            throw new SecurityException("Доступ запрещён: вы не являетесь владельцем этой ссылки.");
        }
        return link;
    }

    private String extractCode(String rawInput) {
        if (rawInput == null || rawInput.isBlank()) {
            throw new IllegalArgumentException("Короткая ссылка не может быть пустой");
        }
        String trimmed = rawInput.trim();
        String baseUrl = config.getBaseUrl();
        if (trimmed.startsWith(baseUrl)) {
            return trimmed.substring(baseUrl.length());
        }
        if (trimmed.startsWith("http://" + baseUrl)) {
            return trimmed.substring(("http://" + baseUrl).length());
        }
        if (trimmed.startsWith("https://" + baseUrl)) {
            return trimmed.substring(("https://" + baseUrl).length());
        }
        return trimmed;
    }

    private void validateUrl(String url) {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("URL не может быть пустым");
        }
        try {
            URI uri = new URI(url);
            if (uri.getScheme() == null
                    || (!uri.getScheme().equalsIgnoreCase("http")
                            && !uri.getScheme().equalsIgnoreCase("https"))) {
                throw new IllegalArgumentException("URL должен начинаться с http:// или https://");
            }
            if (uri.getHost() == null || uri.getHost().isBlank()) {
                throw new IllegalArgumentException("URL должен содержать корректный домен");
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("Некорректный формат URL: " + url, e);
        }
    }

    private String generateUniqueCode(String originalUrl, UUID userId) {
        int attempt = 0;
        while (true) {
            String seed = userId + ":" + originalUrl + ":" + attempt;
            String candidate = hashToBase62(seed, config.getShortCodeLength());
            if (!repository.existsByCode(candidate)) {
                return candidate;
            }
            attempt++;
        }
    }

    private String hashToBase62(String input, int length) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(length);
            for (int i = 0; i < length; i++) {
                int index = Byte.toUnsignedInt(hash[i]) % BASE62.length();
                sb.append(BASE62.charAt(index));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Алгоритм SHA-256 недоступен", e);
        }
    }
}
