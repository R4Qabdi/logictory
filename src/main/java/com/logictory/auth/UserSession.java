package com.logictory.auth;

/**
 * Who is currently playing: either an anonymous guest or a signed-in account.
 * Guests have no user id and keep their data in local files instead of the database.
 */
public final class UserSession {
    private static final String GUEST_USERNAME = "Guest";

    private final Integer userId;
    private final String username;
    private final boolean guest;

    private UserSession(Integer userId, String username, boolean guest) {
        this.userId = userId;
        this.username = username;
        this.guest = guest;
    }

    /** A new anonymous session named "Guest". */
    public static UserSession guest() {
        return new UserSession(null, GUEST_USERNAME, true);
    }

    /** A session for a database account that has just signed in or registered. */
    public static UserSession authenticated(int userId, String username) {
        return new UserSession(userId, username, false);
    }

    /** The database id of the account, or {@code null} for guests. */
    public Integer getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public boolean isGuest() {
        return guest;
    }
}
