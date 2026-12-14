package com.logictory.ui;

import com.logictory.auth.UserSession;
import com.logictory.game.CircuitState;
import com.logictory.level.Level;
import com.logictory.level.ProgressStore;
import com.logictory.prefs.AppPreferences;
import com.logictory.prefs.PreferencesStore;
import com.logictory.ui.freeplay.FreeplayPanel;
import com.logictory.ui.theme.ThemeManager;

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
 * The single application window. The main menu, campaign browser, level board,
 * online level browser, level editor and freeplay board are cards inside it; the
 * {@code show*} methods switch between them and update the title and menu bar.
 *
 * <p>The frame owns the current {@link UserSession} and {@link AppPreferences};
 * child panels read them through suppliers/callbacks so they always see the
 * latest values.</p>
 */
public final class AppFrame extends JFrame {
    // Card names.
    private static final String MENU = "menu";
    private static final String LEVEL_SELECT = "level-select";
    private static final String LEVEL_PLAY = "level-play";
    private static final String ONLINE_LEVELS = "online-levels";
    private static final String LEVEL_EDITOR = "level-editor";
    private static final String FREEPLAY = "freeplay";

    private static final String TITLE_PREFIX = "Logictory - ";

    // Initial window size: fill most of the screen, within these bounds.
    private static final int MAX_INITIAL_WIDTH = 1240;
    private static final int MAX_INITIAL_HEIGHT = 820;
    private static final int MIN_INITIAL_WIDTH = 760;
    private static final int MIN_INITIAL_HEIGHT = 560;
    /** Space left around the window so it doesn't cover the whole screen (taskbars, docks). */
    private static final int SCREEN_MARGIN_X = 100;
    private static final int SCREEN_MARGIN_Y = 120;

    private final CardLayout cards = new CardLayout();
    private final JPanel root = new JPanel(cards);
    private final MainMenuPanel menu;
    private final FreeplayPanel freeplay;
    private final LocalLevelSelectPanel levelSelect;
    private final LevelPlayPanel levelPlay;
    private final OnlineLevelsPanel onlineLevels;
    private final LevelEditorPanel levelEditor;
    private final PreferencesStore preferencesStore;
    private AppPreferences preferences;
    private UserSession session;
    /** Whether the freeplay card has been shown before; the view is only auto-fitted the first time. */
    private boolean freeplayShown;

    /** Builds the window with preferences from the default store. */
    public AppFrame(UserSession session) {
        this(session, new PreferencesStore());
    }

    /** Builds the window and all its cards for {@code session}, starting on the main menu. */
    public AppFrame(UserSession session, PreferencesStore preferencesStore) {
        super(TITLE_PREFIX + "Main Menu");
        this.session = session;
        this.preferencesStore = preferencesStore;
        this.preferences = preferencesStore.load();
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        sizeToScreen();

        ProgressStore progress = new ProgressStore();
        menu = new MainMenuPanel(session, new MainMenuPanel.Actions(
                this::showLevelSelect,
                this::showOnlineLevels,
                this::showLevelEditor,
                this::showFreeplay,
                this::showSettings,
                () -> updatePreferences(preferences.withTheme(ThemeManager.mode().toggled())),
                this::setSession));
        levelSelect = new LocalLevelSelectPanel(this::showMenu, this::showLevel, progress);
        // Session lookups go through a lambda (not the constructor argument) so a
        // later sign-in via the main menu is seen by the boards.
        levelPlay = new LevelPlayPanel(this::showLevelSelect, progress, levelSelect::refreshProgress,
                () -> this.session, preferences, this::updatePreferences);
        freeplay = new FreeplayPanel(this::showMenu, () -> this.session,
                preferences, this::updatePreferences);
        onlineLevels = new OnlineLevelsPanel(this::showMenu, () -> this.session, this::playOnlineLevel);
        levelEditor = new LevelEditorPanel(this::showMenu, () -> this.session, this::setSession,
                this::testEditorLevel);

        root.add(menu, MENU);
        root.add(levelSelect, LEVEL_SELECT);
        root.add(levelPlay, LEVEL_PLAY);
        root.add(onlineLevels, ONLINE_LEVELS);
        root.add(levelEditor, LEVEL_EDITOR);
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
        menu.setSession(session);
        levelEditor.refreshStatus();
    }

    /**
     * Applies new preferences everywhere, switches the theme if it changed, persists
     * them, and rescales the window. A save failure is reported but the preferences
     * stay in effect for this run.
     */
    private void updatePreferences(AppPreferences next) {
        boolean themeChanged = next.theme() != ThemeManager.mode();
        preferences = next;
        if (themeChanged) {
            ThemeManager.apply(next.theme());
            // The freeplay menu bar is not in the component tree while another card is shown.
            SwingUtilities.updateComponentTreeUI(freeplay.menuBar());
            ThemeManager.restyle(freeplay.menuBar());
        }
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

    /** Opens the settings dialog over the current screen. */
    public void showSettings() {
        new PreferencesDialog(this, preferences, this::updatePreferences).setVisible(true);
    }

    /** Switches to the campaign level browser, refreshing lock/clear state first. */
    public void showLevelSelect() {
        levelSelect.refreshProgress();
        showCard(LEVEL_SELECT, "Campaign", null);
    }

    /** Opens a campaign level on the play board. */
    public void showLevel(Level level) {
        levelPlay.open(level);
        showCard(LEVEL_PLAY, level.category().displayName() + " " + level.displayNumber(), null);
    }

    /** Switches to the community level browser and reloads it. */
    public void showOnlineLevels() {
        showCard(ONLINE_LEVELS, "Online Levels", null);
        onlineLevels.refresh();
    }

    /** Switches to the level editor. */
    public void showLevelEditor() {
        levelEditor.refreshStatus();
        showCard(LEVEL_EDITOR, "Level Editor", null);
    }

    /** Plays a community level; Back returns to the browser. */
    private void playOnlineLevel(Level level) {
        levelPlay.open(level, new PlayMode() {
            @Override
            public String backLabel() {
                return "Online Levels";
            }

            @Override
            public void back() {
                showCard(ONLINE_LEVELS, "Online Levels", null);
            }

            @Override
            public String solved(Level solvedLevel, CircuitState solution) {
                return "Solved! Nice work.";
            }

            @Override
            public String eyebrow(Level shown) {
                return "Online level";
            }
        }, null);
        showCard(LEVEL_PLAY, level.name(), null);
    }

    /** Opens the editor's level on the board in verify mode; solving it verifies the draft. */
    private void testEditorLevel(Level level, CircuitState board) {
        levelPlay.open(level, new PlayMode() {
            @Override
            public String backLabel() {
                return "Editor";
            }

            @Override
            public void back() {
                levelEditor.rememberBoard(level, levelPlay.boardState());
                showLevelEditor();
            }

            @Override
            public String solved(Level solvedLevel, CircuitState solution) {
                levelEditor.markVerified(solvedLevel, solution);
                return "Verified! Go back to the editor to upload your level.";
            }

            @Override
            public String eyebrow(Level shown) {
                return "Test & Verify";
            }
        }, board);
        showCard(LEVEL_PLAY, "Test " + level.name(), null);
    }

    /** Switches to the freeplay board. */
    public void showFreeplay() {
        showCard(FREEPLAY, "Sandbox", freeplay.menuBar());
        boolean firstShow = !freeplayShown;
        freeplayShown = true;
        // Deferred so the card has been laid out (and the canvas has a real size)
        // before fitting the view or focusing.
        SwingUtilities.invokeLater(() -> {
            if (firstShow) {
                freeplay.fitView();
            }
            freeplay.focusCanvas();
        });
    }

    /** Sets the window title suffix and menu bar (null for none), then shows the named card. */
    private void showCard(String card, String titleSuffix, JMenuBar menuBar) {
        setTitle(TITLE_PREFIX + titleSuffix);
        setJMenuBar(menuBar);
        cards.show(root, card);
    }
}
