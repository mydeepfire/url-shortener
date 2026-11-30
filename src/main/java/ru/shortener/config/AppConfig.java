package ru.shortener.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class AppConfig {
    private final String baseUrl;
    private final long defaultTtlSeconds;
    private final int defaultMaxClicks;
    private final long cleanupIntervalSeconds;
    private final int shortCodeLength;

    public AppConfig(String propertiesPath) {
        Properties props = new Properties();
        try (InputStream is = getClass().getClassLoader().getResourceAsStream(propertiesPath)) {
            if (is == null) {
                throw new IllegalStateException("Файл конфигурации не найден: " + propertiesPath);
            }
            props.load(is);
        } catch (IOException e) {
            throw new IllegalStateException("Ошибка чтения конфигурации", e);
        }

        this.baseUrl = props.getProperty("app.base-url", "clck.ru/");
        this.defaultTtlSeconds = Long.parseLong(props.getProperty("app.default-ttl-seconds", "86400"));
        this.defaultMaxClicks = Integer.parseInt(props.getProperty("app.default-max-clicks", "5"));
        this.cleanupIntervalSeconds = Long.parseLong(props.getProperty("app.cleanup-interval-seconds", "5"));
        this.shortCodeLength = Integer.parseInt(props.getProperty("app.short-code-length", "6"));
    }

    public AppConfig(
            String baseUrl,
            long defaultTtlSeconds,
            int defaultMaxClicks,
            long cleanupIntervalSeconds,
            int shortCodeLength) {
        this.baseUrl = baseUrl;
        this.defaultTtlSeconds = defaultTtlSeconds;
        this.defaultMaxClicks = defaultMaxClicks;
        this.cleanupIntervalSeconds = cleanupIntervalSeconds;
        this.shortCodeLength = shortCodeLength;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public long getDefaultTtlSeconds() {
        return defaultTtlSeconds;
    }

    public int getDefaultMaxClicks() {
        return defaultMaxClicks;
    }

    public long getCleanupIntervalSeconds() {
        return cleanupIntervalSeconds;
    }

    public int getShortCodeLength() {
        return shortCodeLength;
    }
}
