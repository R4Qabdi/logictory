package com.logictory.level;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Saves editor drafts as {@link LevelCodec} text files in {@code ~/.logictory/levels}. */
public final class LevelDraftStore {
    private static final String EXTENSION = ".level";
    private static final int MAX_STEM_LENGTH = 48;

    /** A draft file and the level name stored in it. */
    public record DraftFile(String fileName, String name) {
        @Override
        public String toString() {
            return name;
        }
    }

    private final Path directory;

    public LevelDraftStore() {
        this(Path.of(System.getProperty("user.home"), ".logictory", "levels"));
    }

    public LevelDraftStore(Path directory) {
        this.directory = directory;
    }

    /** Lists readable drafts sorted by name; damaged files are skipped. */
    public List<DraftFile> list() throws LevelStoreException {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        List<DraftFile> drafts = new ArrayList<>();
        try (Stream<Path> files = Files.list(directory)) {
            for (Path file : files.filter(p -> p.getFileName().toString().endsWith(EXTENSION)).toList()) {
                try {
                    drafts.add(new DraftFile(file.getFileName().toString(), read(file).name()));
                } catch (IOException | IllegalArgumentException ignored) {
                    // One damaged draft should not hide the rest.
                }
            }
        } catch (IOException e) {
            throw new LevelStoreException("Could not list level drafts.", e);
        }
        drafts.sort(Comparator.comparing(DraftFile::name, String.CASE_INSENSITIVE_ORDER));
        return drafts;
    }

    /** Saves the level, replacing an earlier draft with the same name. */
    public void save(Level level) throws LevelStoreException {
        try {
            Files.createDirectories(directory);
            Files.writeString(directory.resolve(fileName(level.name())), LevelCodec.encode(level),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new LevelStoreException("Could not save the draft: " + e.getMessage(), e);
        }
    }

    public Level load(DraftFile draft) throws LevelStoreException {
        try {
            return read(resolve(draft));
        } catch (IOException | IllegalArgumentException e) {
            throw new LevelStoreException("Could not open the draft: " + e.getMessage(), e);
        }
    }

    public void delete(DraftFile draft) throws LevelStoreException {
        try {
            Files.deleteIfExists(resolve(draft));
        } catch (IOException e) {
            throw new LevelStoreException("Could not delete the draft.", e);
        }
    }

    private Level read(Path file) throws IOException {
        return LevelCodec.decode(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** Resolves a listed file name, refusing anything that would leave the drafts directory. */
    private Path resolve(DraftFile draft) throws LevelStoreException {
        Path file = directory.resolve(draft.fileName()).normalize();
        if (!file.getParent().equals(directory.normalize())) {
            throw new LevelStoreException("Invalid draft file.");
        }
        return file;
    }

    static String fileName(String name) {
        String stem = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (stem.length() > MAX_STEM_LENGTH) {
            stem = stem.substring(0, MAX_STEM_LENGTH);
        }
        if (stem.isBlank()) {
            stem = "level";
        }
        return stem + "-" + Integer.toHexString(name.hashCode()) + EXTENSION;
    }
}
