package ru.shortener.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class NotificationService {
    private final List<String> history = Collections.synchronizedList(new ArrayList<>());

    public void notifyUser(UUID userId, String message) {
        String formatted = String.format("[УВЕДОМЛЕНИЕ для %s]: %s", userId, message);
        history.add(formatted);
        System.out.println("\n" + formatted);
    }

    public List<String> getHistory() {
        return List.copyOf(history);
    }
}
