package com.logictory;

import com.logictory.auth.DatabaseConfig;
import com.logictory.auth.UserSession;
import com.logictory.prefs.PreferencesStore;
import com.logictory.ui.AppFrame;
import com.logictory.ui.theme.ThemeManager;

import javax.swing.*;
import java.sql.SQLException;

/**
 * Application entry point. Installs the look and feel, prepares the optional MySQL
 * schema and opens the main window on the Swing event dispatch thread.
 */
public final class Main {
    private Main() {
    }

    /** Starts Logictory; command-line arguments are ignored. */
    public static void main(String[] args) {
        // Install the saved light/dark pastel theme before any component is created.
        ThemeManager.apply(new PreferencesStore().load().theme());
        initializeDatabase();

        SwingUtilities.invokeLater(() -> {
            // Start directly on the main menu as a guest; sign-in is available from there.
            UserSession session = UserSession.guest();
            new AppFrame(session).setVisible(true);
        });
    }

    /**
     * Creates or migrates the database schema. The database is optional: when it is
     * unreachable the game still runs in guest mode, so failures are only logged.
     */
    private static void initializeDatabase() {
        try {
            DatabaseConfig.initializeSchema();
        } catch (SQLException e) {
            System.err.println("Warning: Could not initialize MySQL schema (" + e.getMessage() + "). Guest mode remains available.");
        }
    }
}
