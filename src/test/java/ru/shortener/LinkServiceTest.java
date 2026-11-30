package ru.shortener;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.shortener.config.AppConfig;
import ru.shortener.model.ShortLink;
import ru.shortener.repository.LinkRepository;
import ru.shortener.service.BrowserOpener;
import ru.shortener.service.LinkService;
import ru.shortener.service.NotificationService;

class LinkServiceTest {

    private LinkRepository repository;
    private AppConfig config;
    private BrowserOpener browserOpener;
    private NotificationService notificationService;
    private MutableClock clock;
    private LinkService service;

    static class MutableClock extends Clock {
        private Instant current = Instant.parse("2026-01-01T10:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }

        public void plusSeconds(long seconds) {
            current = current.plusSeconds(seconds);
        }
    }

    @BeforeEach
    void setUp() {
        repository = new LinkRepository();
        config = new AppConfig("clck.ru/", 3600, 3, 1, 6);
        browserOpener = mock(BrowserOpener.class);
        notificationService = new NotificationService();
        clock = new MutableClock();
        service = new LinkService(repository, config, browserOpener, notificationService, clock);
    }

    @Test
    void shouldCreateShortLinkWithDefaultLimit() {
        UUID user = UUID.randomUUID();
        ShortLink link = service.createShortLink("https://baeldung.com", user, null);

        assertNotNull(link);
        assertEquals(6, link.getShortCode().length());
        assertEquals(3, link.getMaxClicks());
        assertEquals(0, link.getCurrentClicks());
    }

    @Test
    void shouldGenerateUniqueLinksForDifferentUsersSameUrl() {
        UUID user1 = UUID.randomUUID();
        UUID user2 = UUID.randomUUID();
        String url = "https://example.com";

        ShortLink link1 = service.createShortLink(url, user1, null);
        ShortLink link2 = service.createShortLink(url, user2, null);

        assertNotEquals(link1.getShortCode(), link2.getShortCode());
    }

    @Test
    void shouldOpenLinkAndInvokeBrowser() throws Exception {
        UUID user = UUID.randomUUID();
        ShortLink link = service.createShortLink("https://google.com", user, 2);

        String opened = service.openLink("clck.ru/" + link.getShortCode());

        assertEquals("https://google.com", opened);
        assertEquals(1, link.getCurrentClicks());
        verify(browserOpener, times(1)).open("https://google.com");
    }

    @Test
    void shouldBlockLinkAfterClickLimitReachedAndNotifyUser() throws Exception {
        UUID user = UUID.randomUUID();
        ShortLink link = service.createShortLink("https://google.com", user, 2);
        String shortUrl = "clck.ru/" + link.getShortCode();

        service.openLink(shortUrl);
        service.openLink(shortUrl);

        assertThrows(IllegalStateException.class, () -> service.openLink(shortUrl));
        verify(browserOpener, times(2)).open("https://google.com");
        assertFalse(notificationService.getHistory().isEmpty());
    }

    @Test
    void shouldExpireLinkAfterTtlAndNotifyOwner() throws Exception {
        UUID user = UUID.randomUUID();
        ShortLink link = service.createShortLink("https://google.com", user, 5);
        String shortUrl = "clck.ru/" + link.getShortCode();

        clock.plusSeconds(3601);

        assertThrows(IllegalStateException.class, () -> service.openLink(shortUrl));
        verify(browserOpener, never()).open(anyString());
        assertTrue(repository.findByCode(link.getShortCode()).isEmpty());
        assertFalse(notificationService.getHistory().isEmpty());
    }

    @Test
    void shouldCleanupExpiredLinksInBackgroundTask() {
        UUID user = UUID.randomUUID();
        ShortLink link = service.createShortLink("https://google.com", user, 5);

        clock.plusSeconds(4000);
        int deleted = service.cleanupExpiredLinks();

        assertEquals(1, deleted);
        assertTrue(repository.findByCode(link.getShortCode()).isEmpty());
    }

    @Test
    void shouldAllowOwnerToEditMaxClicks() {
        UUID owner = UUID.randomUUID();
        ShortLink link = service.createShortLink("https://google.com", owner, 1);

        service.updateMaxClicks(link.getShortCode(), owner, 10);

        assertEquals(10, link.getMaxClicks());
    }

    @Test
    void shouldForbidNonOwnerFromEditingLink() {
        UUID owner = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        ShortLink link = service.createShortLink("https://google.com", owner, 1);

        assertThrows(SecurityException.class, () -> service.updateMaxClicks(link.getShortCode(), stranger, 10));
    }

    @Test
    void shouldAllowOwnerToDeleteLink() {
        UUID owner = UUID.randomUUID();
        ShortLink link = service.createShortLink("https://google.com", owner, 1);

        service.deleteLink(link.getShortCode(), owner);

        assertTrue(repository.findByCode(link.getShortCode()).isEmpty());
    }

    @Test
    void shouldForbidNonOwnerFromDeletingLink() {
        UUID owner = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        ShortLink link = service.createShortLink("https://google.com", owner, 1);

        assertThrows(SecurityException.class, () -> service.deleteLink(link.getShortCode(), stranger));
    }

    @Test
    void shouldSupportMultipleLinksForSingleUser() {
        UUID owner = UUID.randomUUID();
        service.createShortLink("https://site1.com", owner, 2);
        service.createShortLink("https://site2.com", owner, 4);

        assertEquals(2, service.getUserLinks(owner).size());
    }

    @Test
    void shouldRejectInvalidUrlFormat() {
        UUID owner = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> service.createShortLink("not-a-url", owner, 2));
        assertThrows(IllegalArgumentException.class, () -> service.createShortLink("ftp://files.com", owner, 2));
        assertThrows(IllegalArgumentException.class, () -> service.createShortLink("", owner, 2));
    }

    @Test
    void shouldRejectNonPositiveClickLimit() {
        UUID owner = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> service.createShortLink("https://google.com", owner, 0));
        assertThrows(IllegalArgumentException.class, () -> service.createShortLink("https://google.com", owner, -5));
    }

    @Test
    void shouldThrowWhenOpeningNonExistentLink() {
        assertThrows(IllegalArgumentException.class, () -> service.openLink("clck.ru/000000"));
    }

    @Test
    void shouldLoadConfigFromPropertiesFile() {
        AppConfig loaded = new AppConfig("application.properties");
        assertEquals("clck.ru/", loaded.getBaseUrl());
        assertEquals(86400, loaded.getDefaultTtlSeconds());
    }
}
