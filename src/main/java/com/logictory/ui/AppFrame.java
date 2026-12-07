package com.logictory.ui;

import com.logictory.auth.UserSession;
import com.logictory.level.Level;
import com.logictory.level.ProgressStore;
import com.logictory.prefs.AppPreferences;
import com.logictory.prefs.PreferencesStore;
import com.logictory.ui.freeplay.FreeplayPanel;
import com.logictory.ui.freeplay.SchematicsDialog;

import javax.swing.JFrame;
import javax.swing.JMenuBar;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Toolkit;
import java.io.IOException;

/**
 * The single application window. The main menu, level browser, level board and
 * freeplay board are cards inside it; the {@code show*} methods switch between
 * them and update the title and menu bar to match.
 *
 * <p>The frame owns the current {@link UserSession} and {@link AppPreferences};
 * child panels read them through suppliers/callbacks so they always see the
 * latest values.
 */
public final class AppFrame extends JFrame {
    // Card names.
    private static final String MENU = "menu";
    private static final String LEVEL_SELECT = "level-select";
    private static final String LEVEL_PLAY = "level-play";
    private static final String FREEPLAY = "freeplay";

    private static final String TITLE_PREFIX = "Logictory - ";

    // Initial window size: fill most of the screen, within these bounds.
    private static final int MAX_INITIAL_WIDTH = 1180;
    private static final int MAX_INITIAL_HEIGHT = 800;
    private static final int MIN_INITIAL_WIDTH = 760;
    private static final int MIN_INITIAL_HEIGHT = 560;
    /** Space left around the window so it doesn't cover the whole screen (taskbars, docks). */
    private static final int SCREEN_MARGIN_X = 100;
    private static final int SCREEN_MARGIN_Y = 120;

    /** Passed to {@link #showFreeplay(int)} to skip opening the schematics browser. */
    private static final int NO_SCHEMATICS_TAB = -1;

    private final CardLayout cards = new CardLayout();
    private final JPanel root = new JPanel(cards);
    private final FreeplayPanel freeplay;
    private final LocalLevelSelectPanel levelSelect;
    private final LevelPlayPanel levelPlay;
    private final PreferencesStore preferencesStore = new PreferencesStore();
    private AppPreferences preferences;
    private UserSession session;
    /** Whether the freeplay card has been shown before; the view is only auto-fitted the first time. */
    private boolean freeplayShown;

    /** Builds the window and all its cards for {@code session}, starting on the main menu. */
    public AppFrame(UserSession session) {
        super(TITLE_PREFIX + "Main Menu");
        this.session = session;
        this.preferences = preferencesStore.load();
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        sizeToScreen();

        ProgressStore progress = new ProgressStore();
        MainMenuPanel menu = new MainMenuPanel(session, this::showFreeplay, this::setSession,
                this::showLevelSelect,
                () -> showFreeplay(SchematicsDialog.SAVED_TAB),
                () -> showFreeplay(SchematicsDialog.ONLINE_TAB));
        levelSelect = new LocalLevelSelectPanel(this::showMenu, this::showLevel, progress);
        // Session lookups go through a lambda (not the constructor argument) so a
        // later sign-in via the main menu is seen by the boards.
        levelPlay = new LevelPlayPanel(this::showLevelSelect, progress, levelSelect::refreshProgress,
                () -> this.session, preferences, this::updatePreferences);
        freeplay = new FreeplayPanel(this::showMenu, () -> this.session,
                preferences, this::updatePreferences);

        root.add(menu, MENU);
        root.add(levelSelect, LEVEL_SELECT);
        root.add(levelPlay, LEVEL_PLAY);
        root.add(freeplay, FREEPLAY);
        setContentPane(root);
        showMenu();

        // Scale last, once the size and full component tree are in place.
        UiScale.apply(this, preferences.uiScalePercent());
    }

    /** Sizes the window to the screen minus a margin, clamped to sensible bounds, and centers it. */
    private void sizeToScreen() {
        Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
        setSize(clamp(screen.width - SCREEN_MARGIN_X, MIN_INITIAL_WIDTH, MAX_INITIAL_WIDTH),
                clamp(screen.height - SCREEN_MARGIN_Y, MIN_INITIAL_HEIGHT, MAX_INITIAL_HEIGHT));
        setMinimumSize(new Dimension(UiScale.BASE_MIN_WINDOW_WIDTH, UiScale.BASE_MIN_WINDOW_HEIGHT));
        setLocationRelativeTo(null);
    }

    private static int clamp(int value, int min, int max) {
        return Math.min(max, Math.max(min, value));
    }

    private void setSession(UserSession session) {
        this.session = session;
    }

    /**
     * Applies new preferences to both boards, persists them, and rescales the
     * window. A save failure is reported but the preferences stay in effect for
     * this run.
     */
    private void updatePreferences(AppPreferences next) {
        preferences = next;
        freeplay.applyPreferences(next);
        levelPlay.applyPreferences(next);
        try {
            preferencesStore.save(next);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this,
                    "Could not save preferences: " + e.getMessage(),
                    "Preferences", JOptionPane.ERROR_MESSAGE);
        }
        UiScale.apply(this, next.uiScalePercent());
    }

    /** Switches to the main menu card. */
    public void showMenu() {
        showCard(MENU, "Main Menu", null);
    }

    /** Switches to the campaign level browser, refreshing lock/clear state first. */
    public void showLevelSelect() {
        levelSelect.refreshProgress();
        showCard(LEVEL_SELECT, "Local Campaign", null);
    }

    /** Opens a campaign level on the play board. */
    public void showLevel(Level level) {
        levelPlay.open(level);
        showCard(LEVEL_PLAY, level.category().displayName() + " " + level.displayNumber(), null);
    }

    /** Switches to the freeplay board without opening the schematics browser. */
    public void showFreeplay() {
        showFreeplay(NO_SCHEMATICS_TAB);
    }

    /**
     * Switches to the board and optionally opens the schematics browser on a tab.
     *
     * @param schematicsTab a {@link SchematicsDialog} tab index, or a negative value for none
     */
    private void showFreeplay(int schematicsTab) {
        showCard(FREEPLAY, "Freeplay", freeplay.menuBar());
        boolean firstShow = !freeplayShown;
        freeplayShown = true;
        // Deferred so the card has been laid out (and the canvas has a real size)
        // before fitting the view, focusing, or opening a modal dialog on top.
        SwingUtilities.invokeLater(() -> {
            if (firstShow) {
                freeplay.fitView();
            }
            freeplay.focusCanvas();
            if (schematicsTab >= 0) {
                freeplay.showSchematics(schematicsTab);
            }
        });
    }

    /** Sets the window title suffix and menu bar (null for none), then shows the named card. */
    private void showCard(String card, String titleSuffix, JMenuBar menuBar) {
        setTitle(TITLE_PREFIX + titleSuffix);
        setJMenuBar(menuBar);
        cards.show(root, card);
    }
}
