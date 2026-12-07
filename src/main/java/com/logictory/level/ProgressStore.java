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
 *
 * <p>The file holds a single property, {@code completed}, whose value is a
 * comma-separated list of {@link Level#key()} values.</p>
 */
public final class ProgressStore {
    private static final String COMPLETED = "completed";
    private static final String SEPARATOR = ",";
    private static final String FILE_COMMENT = "Logictory campaign progress";

    private final Path file;
    private final Set<String> completed = new HashSet<>();

    /** Uses the default progress file in the user's home directory. */
    public ProgressStore() {
        this(Path.of(System.getProperty("user.home"), ".logictory", "progress.properties"));
    }

    /** Uses the given file, loading any progress it already contains. */
    public ProgressStore(Path file) {
        this.file = file;
        load();
    }

    public boolean isCompleted(Level level) {
        return completed.contains(level.key());
    }

    /** The first level of each category is always open; later ones need their predecessor cleared. */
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

    /** How many levels of the category have been cleared. */
    public int completedCount(LevelCategory category) {
        return (int) LevelCatalog.levels(category).stream().filter(this::isCompleted).count();
    }

    /** Reads saved progress; a missing or unreadable file simply means no progress yet. */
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
            properties.store(out, FILE_COMMENT);
        }
    }
}
