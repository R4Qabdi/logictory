package com.logictory.level;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

/**
 * Stores cleared campaign levels in {@code ~/.logictory/progress.properties}.
 * A level is unlocked when the previous level in the same category is cleared.
 */
public final class ProgressStore {
    private static final String COMPLETED = "completed";
    private static final String SEPARATOR = ",";

    private final Path file;
    private final Set<String> completed = new HashSet<>();

    public ProgressStore() {
        this(Path.of(System.getProperty("user.home"), ".logictory", "progress.properties"));
    }

    public ProgressStore(Path file) {
        this.file = file;
        load();
    }

    public boolean isCompleted(Level level) {
        return completed.contains(level.key());
    }

    public boolean isUnlocked(Level level) {
        if (level.number() <= 1) {
            return true;
        }
        return isCompleted(LevelCatalog.level(level.category(), level.number() - 1));
    }

    /** Marks a level cleared and persists the new progress. */
    public void complete(Level level) throws IOException {
        if (completed.add(level.key())) {
            save();
        }
    }

    public int completedCount(LevelCategory category) {
        int count = 0;
        for (Level level : LevelCatalog.levels(category)) {
            if (isCompleted(level)) {
                count++;
            }
        }
        return count;
    }

    private void load() {
        if (!Files.isRegularFile(file)) {
            return;
        }
        Properties properties = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            properties.load(in);
        } catch (IOException e) {
            return;
        }
        String saved = properties.getProperty(COMPLETED, "");
        for (String key : saved.split(SEPARATOR)) {
            if (!key.isBlank()) {
                completed.add(key.trim());
            }
        }
    }

    private void save() throws IOException {
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Properties properties = new Properties();
        properties.setProperty(COMPLETED, String.join(SEPARATOR, completed));
        try (OutputStream out = Files.newOutputStream(file)) {
            properties.store(out, "Logictory campaign progress");
        }
    }
}
