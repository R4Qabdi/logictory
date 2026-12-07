package com.logictory.auth;

import org.mindrot.jbcrypt.BCrypt;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Registers and signs in accounts stored in the MySQL {@code users} table.
 * Passwords are stored only as BCrypt hashes.
 */
public class AuthService {
    /** Shortest password accepted at registration (must match the error text below). */
    private static final int MIN_PASSWORD_LENGTH = 4;
    /** BCrypt work factor: each step doubles the hashing time. */
    private static final int BCRYPT_LOG_ROUNDS = 12;

    private static final String INSERT_USER_SQL = "INSERT INTO users (username, password_hash) VALUES (?, ?)";
    private static final String SELECT_USER_SQL = "SELECT id, username, password_hash FROM users WHERE username = ?";

    /**
     * Creates an account and returns a session for it. The username is trimmed.
     *
     * @throws IllegalArgumentException if the username is blank or the password too short
     * @throws SQLException             if the database is unavailable or the name is taken
     */
    public UserSession register(String username, String password) throws SQLException {
        if (isBlank(username) || password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Username cannot be empty and password must be at least 4 characters.");
        }

        String name = username.trim();
        String hash = BCrypt.hashpw(password, BCrypt.gensalt(BCRYPT_LOG_ROUNDS));

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(INSERT_USER_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, hash);
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return UserSession.authenticated(keys.getInt(1), name);
                }
            }
        }
        throw new SQLException("Failed to create user.");
    }

    /**
     * Checks the credentials and returns a session, or {@code null} when the username
     * is unknown or the password is wrong (deliberately indistinguishable).
     *
     * @throws SQLException if the database is unavailable
     */
    public UserSession login(String username, String password) throws SQLException {
        if (isBlank(username) || password == null) {
            return null;
        }

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(SELECT_USER_SQL)) {
            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && BCrypt.checkpw(password, rs.getString("password_hash"))) {
                    return UserSession.authenticated(rs.getInt("id"), rs.getString("username"));
                }
            }
        }
        return null;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
