package ru.shortener.cli;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Scanner;
import java.util.UUID;
import ru.shortener.model.ShortLink;
import ru.shortener.service.LinkService;

public class ConsoleApp {
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private final LinkService linkService;
    private UUID currentUserId;

    public ConsoleApp(LinkService linkService) {
        this.linkService = linkService;
    }

    public void run() {
        Scanner scanner = new Scanner(System.in);
        System.out.println("=== Сервис сокращения ссылок запущен ===");
        printHelp();

        while (true) {
            System.out.print("\n[" + (currentUserId == null ? "Гость" : "User: " + currentUserId) + "] > ");
            if (!scanner.hasNextLine()) {
                break;
            }
            String line = scanner.nextLine().trim();
            if (line.isEmpty()) {
                continue;
            }

            String[] parts = line.split("\\s+");
            String command = parts[0].toLowerCase();

            try {
                switch (command) {
                    case "help" -> printHelp();
                    case "create" -> handleCreate(parts);
                    case "open" -> handleOpen(parts);
                    case "list" -> handleList();
                    case "edit" -> handleEdit(parts);
                    case "delete" -> handleDelete(parts);
                    case "whoami" -> handleWhoAmI();
                    case "new-user" -> handleNewUser();
                    case "login" -> handleLogin(parts);
                    case "exit" -> {
                        System.out.println("Завершение работы...");
                        return;
                    }
                    default -> {
                        if (line.startsWith("clck.ru/") || line.matches("^[a-zA-Z0-9]{6}$")) {
                            String target = linkService.openLink(line);
                            System.out.println("Выполнен переход на: " + target);
                        } else {
                            System.out.println("Неизвестная команда. Введите 'help' для списка команд.");
                        }
                    }
                }
            } catch (Exception e) {
                System.out.println("Ошибка: " + e.getMessage());
            }
        }
    }

    private void handleCreate(String[] parts) {
        if (parts.length < 2) {
            System.out.println("Использование: create <url> [лимит_переходов]");
            return;
        }
        String url = parts[1];
        Integer limit = (parts.length >= 3) ? Integer.parseInt(parts[2]) : null;

        if (currentUserId == null) {
            currentUserId = UUID.randomUUID();
            System.out.println("Вам автоматически присвоен UUID: " + currentUserId);
        }

        ShortLink created = linkService.createShortLink(url, currentUserId, limit);
        System.out.println("Короткая ссылка создана: " + linkService.formatFullShortUrl(created.getShortCode()));
        System.out.println("Лимит переходов: " + created.getMaxClicks() + " | Истекает: "
                + TIME_FMT.format(created.getExpiresAt()));
    }

    private void handleOpen(String[] parts) {
        if (parts.length < 2) {
            System.out.println("Использование: open <короткая_ссылка_или_код>");
            return;
        }
        String target = linkService.openLink(parts[1]);
        System.out.println("Выполнен переход на: " + target);
    }

    private void handleList() {
        ensureUserExists();
        List<ShortLink> links = linkService.getUserLinks(currentUserId);
        if (links.isEmpty()) {
            System.out.println("У вас пока нет активных ссылок.");
            return;
        }
        System.out.println("Ваши ссылки:");
        for (ShortLink l : links) {
            System.out.printf(
                    " - %s -> %s | Переходы: %d/%d | До: %s%n",
                    linkService.formatFullShortUrl(l.getShortCode()),
                    l.getOriginalUrl(),
                    l.getCurrentClicks(),
                    l.getMaxClicks(),
                    TIME_FMT.format(l.getExpiresAt()));
        }
    }

    private void handleEdit(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Использование: edit <короткая_ссылка> <новый_лимит>");
            return;
        }
        ensureUserExists();
        int newLimit = Integer.parseInt(parts[2]);
        linkService.updateMaxClicks(parts[1], currentUserId, newLimit);
        System.out.println("Лимит переходов успешно обновлён до " + newLimit);
    }

    private void handleDelete(String[] parts) {
        if (parts.length < 2) {
            System.out.println("Использование: delete <короткая_ссылка>");
            return;
        }
        ensureUserExists();
        linkService.deleteLink(parts[1], currentUserId);
        System.out.println("Ссылка успешно удалена.");
    }

    private void handleWhoAmI() {
        if (currentUserId == null) {
            System.out.println(
                    "UUID ещё не создан. Создайте первую ссылку командой 'create' или выполните 'new-user'.");
        } else {
            System.out.println("Ваш текущий UUID: " + currentUserId);
        }
    }

    private void handleNewUser() {
        currentUserId = UUID.randomUUID();
        System.out.println("Создан и активирован новый профиль пользователя. UUID: " + currentUserId);
    }

    private void handleLogin(String[] parts) {
        if (parts.length < 2) {
            System.out.println("Использование: login <uuid>");
            return;
        }
        currentUserId = UUID.fromString(parts[1]);
        System.out.println("Вы вошли под UUID: " + currentUserId);
    }

    private void ensureUserExists() {
        if (currentUserId == null) {
            throw new IllegalStateException(
                    "У вас ещё нет UUID. Сначала создайте ссылку (create) или профиль (new-user).");
        }
    }

    private void printHelp() {
        System.out.println(
                """
                Доступные команды:
                  create <url> [лимит]       - создать короткую ссылку (пример: create https://baeldung.com 3)
                  open <короткая_ссылка>     - перейти по ссылке в браузере (можно просто ввести clck.ru/XXXXXX)
                  list                       - показать все мои активные ссылки
                  edit <ссылка> <лимит>      - изменить лимит переходов (только для владельца)
                  delete <ссылка>            - удалить ссылку (только для владельца)
                  whoami                     - показать текущий UUID
                  new-user                   - переключиться на нового пользователя (сгенерировать новый UUID)
                  login <uuid>               - переключиться на существующий UUID
                  help                       - показать эту справку
                  exit                       - выйти из программы
                """);
    }
}
