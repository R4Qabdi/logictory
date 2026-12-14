package com.logictory.level;

import com.logictory.auth.DatabaseConfig;
import com.logictory.auth.UserSession;
import com.logictory.game.CircuitState;
import com.logictory.schematic.SchematicCodec;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Publishes, lists and deletes community levels in the {@code online_levels} table.
 *
 * <p>Uploading requires a signed-in account and a verified solution: the author's own
 * solving board is re-checked here before the insert, so an unsolvable level can
 * never reach the catalog.</p>
 */
public final class OnlineLevelStore {
    private static final String LIST_SQL = """
            SELECT l.id, l.author_id, u.username, l.level_json, l.created_at
            FROM online_levels l
            JOIN users u ON u.id = l.author_id
            ORDER BY l.created_at DESC, l.id DESC
            """;
    private static final String DELETE_BY_NAME_SQL =
            "DELETE FROM online_levels WHERE author_id = ? AND name = ?";
    private static final String INSERT_SQL =
            "INSERT INTO online_levels (author_id, name, level_json, solution_data) VALUES (?, ?, ?, ?)";
    private static final String DELETE_SQL = "DELETE FROM online_levels WHERE id = ? AND author_id = ?";

    /**
     * Uploads {@code level}, replacing the author's earlier upload of the same name.
     *
     * @param solution the board the author solved the level with
     * @throws LevelStoreException for guests, invalid or unverified levels, or database errors
     */
    public void publish(UserSession session, Level level, CircuitState solution) throws LevelStoreException {
        if (session == null || session.isGuest()) {
            throw new LevelStoreException("Sign in to upload levels.");
        }
        List<String> problems = LevelDraft.of(level).validate();
        if (!problems.isEmpty()) {
            throw new LevelStoreException(problems.getFirst());
        }
        if (!LevelBoard.solves(level, solution)) {
            throw new LevelStoreException("Solve your level with Test & Verify before uploading it.");
        }
        try (Connection conn = DatabaseConfig.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement delete = conn.prepareStatement(DELETE_BY_NAME_SQL);
                 PreparedStatement insert = conn.prepareStatement(INSERT_SQL)) {
                delete.setInt(1, session.getUserId());
                delete.setString(2, level.name());
                delete.executeUpdate();
                insert.setInt(1, session.getUserId());
                insert.setString(2, level.name());
                insert.setString(3, LevelCodec.encode(level));
                insert.setString(4, SchematicCodec.encode(solution));
                insert.executeUpdate();
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new LevelStoreException("Could not upload the level (database unavailable).", e);
        }
    }

    /**
     * Lists published levels, newest first. Rows that fail to decode are skipped.
     *
     * @param query case-insensitive filter on level name or author; blank for all
     */
    public List<OnlineLevelSummary> list(String query) throws LevelStoreException {
        String filter = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<OnlineLevelSummary> result = new ArrayList<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(LIST_SQL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Level level;
                try {
                    level = LevelCodec.decode(rs.getString("level_json"));
                } catch (IllegalArgumentException e) {
                    continue;
                }
                String author = rs.getString("username");
                if (!filter.isEmpty()
                        && !level.name().toLowerCase(Locale.ROOT).contains(filter)
                        && !author.toLowerCase(Locale.ROOT).contains(filter)) {
                    continue;
                }
                Timestamp created = rs.getTimestamp("created_at");
                result.add(new OnlineLevelSummary(rs.getInt("id"), rs.getInt("author_id"), author,
                        created == null ? null : created.toLocalDateTime(), level));
            }
        } catch (SQLException e) {
            throw new LevelStoreException("Online levels are unavailable (database offline).", e);
        }
        return result;
    }

    /** Deletes one of the signed-in user's own uploads. */
    public void delete(UserSession session, OnlineLevelSummary summary) throws LevelStoreException {
        if (session == null || session.isGuest() || session.getUserId() != summary.authorId()) {
            throw new LevelStoreException("You can only delete your own levels.");
        }
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(DELETE_SQL)) {
            ps.setInt(1, summary.id());
            ps.setInt(2, session.getUserId());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new LevelStoreException("Could not delete the level.", e);
        }
    }
}
