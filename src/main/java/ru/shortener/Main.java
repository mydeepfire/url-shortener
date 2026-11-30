package ru.shortener;

import java.time.Clock;
import ru.shortener.cli.ConsoleApp;
import ru.shortener.config.AppConfig;
import ru.shortener.repository.LinkRepository;
import ru.shortener.service.BrowserOpener;
import ru.shortener.service.LinkService;
import ru.shortener.service.NotificationService;

public class Main {
    public static void main(String[] args) {
        AppConfig config = new AppConfig("application.properties");
        LinkRepository repository = new LinkRepository();
        NotificationService notificationService = new NotificationService();
        LinkService linkService = new LinkService(
                repository, config, BrowserOpener.systemDefault(), notificationService, Clock.systemDefaultZone());

        linkService.startCleanupTask();
        try {
            new ConsoleApp(linkService).run();
        } finally {
            linkService.stopCleanupTask();
        }
    }
}
