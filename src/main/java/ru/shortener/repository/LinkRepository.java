package ru.shortener.repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import ru.shortener.model.ShortLink;

public class LinkRepository {
    private final Map<String, ShortLink> storage = new ConcurrentHashMap<>();

    public void save(ShortLink link) {
        storage.put(link.getShortCode(), link);
    }

    public Optional<ShortLink> findByCode(String shortCode) {
        return Optional.ofNullable(storage.get(shortCode));
    }

    public List<ShortLink> findByOwner(UUID ownerId) {
        return storage.values().stream()
                .filter(link -> link.getOwnerId().equals(ownerId))
                .toList();
    }

    public List<ShortLink> findAll() {
        return List.copyOf(storage.values());
    }

    public void deleteByCode(String shortCode) {
        storage.remove(shortCode);
    }

    public boolean existsByCode(String shortCode) {
        return storage.containsKey(shortCode);
    }
}
