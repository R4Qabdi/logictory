package com.logictory.schematic;

import com.logictory.auth.DatabaseConfig;
import com.logictory.auth.UserSession;
import com.logictory.game.CircuitState;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

/**
 * Persists saved schematics and reads community schematics.
 *
 * <p>Signed-in users store both saved ({@code is_public = FALSE}) and published
 * online ({@code is_public = TRUE}) schematics in the {@code schematics} table;
 * guests use files under {@code ~/.logictory/schematics} so saving still works
 * without MySQL.</p>
 *
 * <p>Listing methods only fetch metadata. Circuit data is decoded by
 * {@link #loadSaved} / {@link #loadOnline} when the user actually copies or
 * publishes an item, which keeps the browser responsive on large databases.</p>
 */
public final class SchematicStore {
    /** How long the online listing may be served from memory before re-querying. */
    private static final long ONLINE_CACHE_TTL_MS = 15_000;

    /** Longest schematic name accepted; matches the {@code VARCHAR(100)} column. */
    private static final int MAX_NAME_LENGTH = 100;

    private static final Comparator<SchematicSummary> BY_NAME =
            Comparator.comparing(SchematicSummary::name, String.CASE_INSENSITIVE_ORDER);

    // Local schematic files: one properties file per schematic.
    private static final String LOCAL_FILE_EXTENSION = ".properties";
    private static final String LOCAL_FILE_COMMENT = "Logictory schematic";
    private static final String NAME_KEY = "name";
    private static final String AUTHOR_KEY = "author";
    private static final String CIRCUIT_KEY = "circuit";
    private static final String DEFAULT_AUTHOR = "Guest";
    /** Longest sanitised name prefix kept in a local file name. */
    private static final int MAX_FILE_STEM_LENGTH = 48;
    private static final String FALLBACK_FILE_STEM = "schematic";

    // SQL. Saving and publishing both "replace by name" with a delete + insert pair.
    private static final String LIST_ONLINE_SQL = """
            SELECT s.id, s.name, u.username
            FROM schematics s
            JOIN users u ON u.id = s.user_id
            WHERE s.is_public = TRUE
            ORDER BY s.name
            """;
    private static final String LIST_SAVED_SQL =
            "SELECT id, name FROM schematics WHERE user_id = ? AND is_public = FALSE ORDER BY name";
    private static final String LOAD_ONLINE_SQL =
            "SELECT data_json FROM schematics WHERE id = ? AND is_public = TRUE";
    private static final String LOAD_SAVED_SQL =
            "SELECT data_json FROM schematics WHERE id = ? AND user_id = ? AND is_public = FALSE";
    private static final String DELETE_SAVED_BY_NAME_SQL =
            "DELETE FROM schematics WHERE user_id = ? AND name = ? AND is_public = FALSE";
    private static final String INSERT_SAVED_SQL =
            "INSERT INTO schematics (user_id, name, data_json, is_public) VALUES (?, ?, ?, FALSE)";
    private static final String DELETE_PUBLISHED_BY_NAME_SQL =
            "DELETE FROM schematics WHERE user_id = ? AND name = ? AND is_public = TRUE";
    private static final String INSERT_PUBLISHED_SQL =
            "INSERT INTO schematics (user_id, name, data_json, is_public) VALUES (?, ?, ?, TRUE)";
    private static final String DELETE_SAVED_BY_ID_SQL =
            "DELETE FROM schematics WHERE id = ? AND user_id = ? AND is_public = FALSE";

    private final Path localDirectory;

    // Accessed from background loader threads, hence volatile. The two fields are not
    // updated atomically; a mismatched pair can only make the cache expire slightly
    // early or late, never return another query's data.
    private volatile List<SchematicSummary> onlineCache;
    private volatile long onlineCacheAt;

    /** Uses the default local directory in the user's home directory. */
    public SchematicStore() {
        this(Path.of(System.getProperty("user.home"), ".logictory", "schematics"));
    }

    /** Uses the given directory for guests' local schematics. */
    public SchematicStore(Path localDirectory) {
        this.localDirectory = localDirectory;
    }

    // ---------------------------------------------------------------- listing

    /** Lists the user's saved schematics with their circuits fully loaded. */
    public List<Schematic> listSaved(UserSession session) throws SchematicException {
        List<Schematic> result = new ArrayList<>();
        for (SchematicSummary summary : listSavedSummaries(session)) {
            result.add(withCircuit(summary, loadSaved(session, summary)));
        }
        return result;
    }

    /**
     * Lists the user's saved schematics (database and local), sorted by name.
     *
     * @throws SchematicException if the user is signed in and the database is offline
     */
    public List<SchematicSummary> listSavedSummaries(UserSession session) throws SchematicException {
        List<SchematicSummary> result = new ArrayList<>();
        if (!session.isGuest()) {
            try {
                result.addAll(listSavedSummariesFromDatabase(session));
            } catch (SQLException e) {
                throw new SchematicException("Saved schematics are unavailable (database offline).", e);
            }
        }
        // Local schematics saved while playing as a guest stay visible after signing in.
        result.addAll(listLocalSummaries());
        result.sort(BY_NAME);
        return result;
    }

    /** Local only, useful as a graceful fallback when the database is offline. */
    public List<SchematicSummary> listLocalSummaries() throws SchematicException {
        List<SchematicSummary> result = new ArrayList<>();
        if (!Files.isDirectory(localDirectory)) {
            return result;
        }
        try (Stream<Path> files = Files.list(localDirectory)) {
            for (Path file : files.filter(SchematicStore::isLocalSchematicFile).toList()) {
                SchematicSummary summary = readLocalSummary(file);
                if (summary != null) {
                    result.add(summary);
                }
            }
        } catch (IOException e) {
            throw new SchematicException("Could not read saved schematics.", e);
        }
        result.sort(BY_NAME);
        return result;
    }

    /** Lists every published schematic with its circuit loaded, bypassing the cache. */
    public List<Schematic> listOnline() throws SchematicException {
        List<Schematic> result = new ArrayList<>();
        for (SchematicSummary summary : listOnlineSummaries(true)) {
            result.add(withCircuit(summary, loadOnline(summary)));
        }
        return result;
    }

    /** Lists published schematics, possibly from the short-lived cache. */
    public List<SchematicSummary> listOnlineSummaries() throws SchematicException {
        return listOnlineSummaries(false);
    }

    /**
     * Lists published schematics sorted by name.
     *
     * @param force bypass the short-lived cache (used by the Refresh buttons)
     */
    public List<SchematicSummary> listOnlineSummaries(boolean force) throws SchematicException {
        long now = System.currentTimeMillis();
        List<SchematicSummary> cached = onlineCache;
        if (!force && cached != null && now - onlineCacheAt < ONLINE_CACHE_TTL_MS) {
            return cached;
        }
        try {
            List<SchematicSummary> fresh = queryOnlineSummaries();
            onlineCache = fresh;
            onlineCacheAt = now;
            return fresh;
        } catch (SQLException e) {
            throw new SchematicException("Online schematics are unavailable (database offline).", e);
        }
    }

    // ---------------------------------------------------------------- loading

    /** Loads the circuit of one of the user's saved schematics (local or database). */
    public CircuitState loadSaved(UserSession session, SchematicSummary summary) throws SchematicException {
        if (summary.local()) {
            return loadLocal(summary);
        }
        try {
            return loadSavedFromDatabase(session, summary);
        } catch (SQLException e) {
            throw new SchematicException("Could not load the saved schematic.", e);
        }
    }

    /** Loads the circuit of a published schematic. */
    public CircuitState loadOnline(SchematicSummary summary) throws SchematicException {
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(LOAD_ONLINE_SQL)) {
            ps.setLong(1, databaseId(summary));
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SchematicException("That online schematic no longer exists.");
                }
                try {
                    return SchematicCodec.decode(rs.getString("data_json"));
                } catch (IllegalArgumentException e) {
                    throw new SchematicException("The online schematic contains invalid data.", e);
                }
            }
        } catch (SQLException | NumberFormatException e) {
            throw new SchematicException("Could not load the online schematic.", e);
        }
    }

    // ---------------------------------------------------------------- saving

    /**
     * Saves a private copy under the given (trimmed) name, replacing any existing
     * schematic of the same name. Guests save locally; signed-in users to the database.
     */
    public void saveSaved(UserSession session, String name, CircuitState state) throws SchematicException {
        String cleanName = validateName(name);
        if (session.isGuest()) {
            try {
                saveLocal(session.getUsername(), cleanName, state);
            } catch (IOException e) {
                throw new SchematicException("Could not save the schematic locally.", e);
            }
        } else {
            try {
                replaceByName(session, cleanName, state, DELETE_SAVED_BY_NAME_SQL, INSERT_SAVED_SQL);
            } catch (SQLException e) {
                throw new SchematicException("Could not save the schematic to the database.", e);
            }
        }
    }

    /** Deletes a saved schematic; convenience overload for a fully loaded item. */
    public void deleteSaved(UserSession session, Schematic schematic) throws SchematicException {
        deleteSaved(session, new SchematicSummary(
                schematic.key(), schematic.name(), schematic.author(), schematic.local()));
    }

    /** Deletes a saved schematic from wherever it is stored. */
    public void deleteSaved(UserSession session, SchematicSummary summary) throws SchematicException {
        if (summary.local()) {
            deleteLocal(summary);
        } else {
            deleteSavedFromDatabase(session, summary);
        }
    }

    /**
     * Publishes a schematic to the Online tab, replacing the user's previously published
     * schematic of the same name. Guests cannot publish.
     */
    public void publish(UserSession session, String name, CircuitState state) throws SchematicException {
        if (session.isGuest()) {
            throw new SchematicException("Sign in to publish schematics online.");
        }
        String cleanName = validateName(name);
        try {
            replaceByName(session, cleanName, state, DELETE_PUBLISHED_BY_NAME_SQL, INSERT_PUBLISHED_SQL);
            onlineCache = null;
        } catch (SQLException e) {
            throw new SchematicException("Could not publish the schematic.", e);
        }
    }

    private static Schematic withCircuit(SchematicSummary summary, CircuitState circuit) {
        return new Schematic(summary.key(), summary.name(), summary.author(), circuit, summary.local());
    }

    private static String validateName(String name) throws SchematicException {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) {
            throw new SchematicException("Schematic name is required.");
        }
        if (clean.length() > MAX_NAME_LENGTH) {
            throw new SchematicException("Schematic name must be 100 characters or fewer.");
        }
        return clean;
    }

    // ---------------------------------------------------------------- local storage

    private static boolean isLocalSchematicFile(Path path) {
        return path.getFileName().toString().endsWith(LOCAL_FILE_EXTENSION);
    }

    /**
     * Reads a local file's metadata. Returns {@code null} for files that are damaged
     * or lack a name, so one bad entry does not block the whole list.
     */
    private static SchematicSummary readLocalSummary(Path file) {
        try {
            Properties properties = readProperties(file);
            String name = properties.getProperty(NAME_KEY);
            if (name == null) {
                return null;
            }
            return new SchematicSummary(
                    file.getFileName().toString(),
                    name,
                    properties.getProperty(AUTHOR_KEY, DEFAULT_AUTHOR),
                    true);
        } catch (IOException e) {
            return null;
        }
    }

    private static Properties readProperties(Path file) throws IOException {
        Properties properties = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            properties.load(in);
        }
        return properties;
    }

    private CircuitState loadLocal(SchematicSummary summary) throws SchematicException {
        Path file = localFile(summary.key());
        try {
            String circuit = readProperties(file).getProperty(CIRCUIT_KEY);
            if (circuit == null) {
                throw new SchematicException("The saved schematic is missing its circuit data.");
            }
            return SchematicCodec.decode(circuit);
        } catch (IOException e) {
            throw new SchematicException("Could not read the saved schematic.", e);
        } catch (IllegalArgumentException e) {
            throw new SchematicException("The saved schematic contains invalid data.", e);
        }
    }

    /** Writes (or overwrites) the file derived from {@code name}. */
    private void saveLocal(String author, String name, CircuitState state) throws IOException {
        Files.createDirectories(localDirectory);
        Path file = localDirectory.resolve(localFileName(name));
        Properties properties = new Properties();
        properties.setProperty(NAME_KEY, name);
        properties.setProperty(AUTHOR_KEY, author == null ? DEFAULT_AUTHOR : author);
        properties.setProperty(CIRCUIT_KEY, SchematicCodec.encode(state));
        try (OutputStream out = Files.newOutputStream(file)) {
            properties.store(out, LOCAL_FILE_COMMENT);
        }
    }

    private void deleteLocal(SchematicSummary summary) throws SchematicException {
        Path file = localFile(summary.key());
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new SchematicException("Could not delete the schematic.", e);
        }
    }

    /**
     * Resolves a local key to a file, refusing keys such as {@code ../x} that would
     * escape the schematics directory.
     */
    private Path localFile(String key) throws SchematicException {
        Path root = localDirectory.toAbsolutePath().normalize();
        Path file = root.resolve(key).normalize();
        if (!file.startsWith(root)) {
            throw new SchematicException("Invalid local schematic.");
        }
        return file;
    }

    /**
     * Derives a stable, filesystem-safe file name from a schematic name: a sanitised,
     * truncated prefix for readability plus the name's hash so that names differing only
     * in replaced characters still map to different files. The same name always maps to
     * the same file, which is how saving under an existing name replaces it.
     */
    private static String localFileName(String name) {
        String stem = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (stem.length() > MAX_FILE_STEM_LENGTH) {
            stem = stem.substring(0, MAX_FILE_STEM_LENGTH);
        }
        if (stem.isBlank()) {
            stem = FALLBACK_FILE_STEM;
        }
        return stem + "-" + Integer.toHexString(name.hashCode()) + LOCAL_FILE_EXTENSION;
    }

    // ---------------------------------------------------------------- database storage

    private static List<SchematicSummary> queryOnlineSummaries() throws SQLException {
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(LIST_ONLINE_SQL);
             ResultSet rs = ps.executeQuery()) {
            List<SchematicSummary> result = new ArrayList<>();
            while (rs.next()) {
                result.add(new SchematicSummary(
                        String.valueOf(rs.getLong("id")),
                        rs.getString("name"),
                        rs.getString("username"),
                        false));
            }
            return List.copyOf(result);
        }
    }

    private List<SchematicSummary> listSavedSummariesFromDatabase(UserSession session) throws SQLException {
        List<SchematicSummary> result = new ArrayList<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(LIST_SAVED_SQL)) {
            ps.setInt(1, session.getUserId());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(new SchematicSummary(
                            String.valueOf(rs.getLong("id")),
                            rs.getString("name"),
                            session.getUsername(),
                            false));
                }
            }
        }
        return result;
    }

    private CircuitState loadSavedFromDatabase(UserSession session, SchematicSummary summary) throws SQLException {
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(LOAD_SAVED_SQL)) {
            ps.setLong(1, databaseId(summary));
            ps.setInt(2, session.getUserId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("Schematic not found.");
                }
                try {
                    return SchematicCodec.decode(rs.getString("data_json"));
                } catch (IllegalArgumentException e) {
                    throw new SQLException("The saved schematic contains invalid data.", e);
                }
            }
        } catch (NumberFormatException e) {
            throw new SQLException("Invalid schematic key.", e);
        }
    }

    /**
     * Atomically deletes the user's existing row with this name and inserts the new one.
     *
     * @param deleteSql statement taking (user_id, name)
     * @param insertSql statement taking (user_id, name, data)
     */
    private static void replaceByName(UserSession session, String name, CircuitState state,
                                      String deleteSql, String insertSql) throws SQLException {
        try (Connection conn = DatabaseConfig.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(deleteSql)) {
                    ps.setInt(1, session.getUserId());
                    ps.setString(2, name);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                    ps.setInt(1, session.getUserId());
                    ps.setString(2, name);
                    ps.setString(3, SchematicCodec.encode(state));
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (SQLException e) {
                rollbackQuietly(conn, e);
                throw e;
            }
        }
    }

    /** Rolls back, attaching any rollback failure to the original error instead of masking it. */
    private static void rollbackQuietly(Connection conn, SQLException cause) {
        try {
            conn.rollback();
        } catch (SQLException rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }

    private void deleteSavedFromDatabase(UserSession session, SchematicSummary summary) throws SchematicException {
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(DELETE_SAVED_BY_ID_SQL)) {
            ps.setLong(1, databaseId(summary));
            ps.setInt(2, session.getUserId());
            ps.executeUpdate();
        } catch (SQLException | NumberFormatException e) {
            throw new SchematicException("Could not delete the schematic.", e);
        }
    }

    /** Database summaries use the row id as their key. */
    private static long databaseId(SchematicSummary summary) {
        return Long.parseLong(summary.key());
    }
}
