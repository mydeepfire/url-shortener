package ru.shortener.service;

import java.awt.Desktop;
import java.net.URI;

@FunctionalInterface
public interface BrowserOpener {
    void open(String url) throws Exception;

    static BrowserOpener systemDefault() {
        return url -> {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(url));
            } else {
                System.out.println("[Редирект] Переход на: " + url);
            }
        };
    }
}
