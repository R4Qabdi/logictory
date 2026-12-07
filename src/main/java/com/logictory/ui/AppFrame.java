package com.logictory.ui;

import com.logictory.auth.UserSession;
import com.logictory.level.Level;
import com.logictory.level.ProgressStore;
import com.logictory.prefs.AppPreferences;
import com.logictory.prefs.PreferencesStore;
import com.logictory.ui.freeplay.FreeplayPanel;
import com.logictory.ui.freeplay.SchematicsDialog;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Toolkit;
import java.io.IOException;

/** The single application window; the menu and freeplay board are cards inside it. */
public final class AppFrame extends JFrame {
    private static final String MENU = "menu";
    private static final String LEVEL_SELECT = "level-select";
    private static final String LEVEL_PLAY = "level-play";
    private static final String FREEPLAY = "freeplay";

    private final CardLayout cards = new CardLayout();
    private final JPanel root = new JPanel(cards);
    private final FreeplayPanel freeplay;
    private final LocalLevelSelectPanel levelSelect;
    private final LevelPlayPanel levelPlay;
    private final PreferencesStore preferencesStore = new PreferencesStore();
    private AppPreferences preferences;
    private UserSession session;
    private boolean freeplayShown;

    public AppFrame(UserSession session) {
        super("Logictory - Main Menu");
        this.session = session;
        this.preferences = preferencesStore.load();
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
        setSize(Math.min(1180, Math.max(760, screen.width - 100)),
                Math.min(800, Math.max(560, screen.height - 120)));
        setMinimumSize(new Dimension(760, 520));
        setLocationRelativeTo(null);

        ProgressStore progress = new ProgressStore();
        MainMenuPanel menu = new MainMenuPanel(session, this::showFreeplay, this::setSession,
            this::showLevelSelect,
                () -> showFreeplay(SchematicsDialog.SAVED_TAB),
                () -> showFreeplay(SchematicsDialog.ONLINE_TAB));
        levelSelect = new LocalLevelSelectPanel(this::showMenu, this::showLevel, progress);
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

        UiScale.apply(this, preferences.uiScalePercent());
    }

    private void setSession(UserSession session) {
        this.session = session;
    }

    private void updatePreferences(AppPreferences next) {
        preferences = next;
        freeplay.applyPreferences(next);
        levelPlay.applyPreferences(next);
        try {
            preferencesStore.save(next);
        } catch (IOException e) {
            javax.swing.JOptionPane.showMessageDialog(this,
                    "Could not save preferences: " + e.getMessage(),
                    "Preferences", javax.swing.JOptionPane.ERROR_MESSAGE);
        }
        UiScale.apply(this, next.uiScalePercent());
    }

    public void showMenu() {
        setTitle("Logictory - Main Menu");
        setJMenuBar(null);
        cards.show(root, MENU);
    }

    public void showLevelSelect() {
        levelSelect.refreshProgress();
        setTitle("Logictory - Local Campaign");
        setJMenuBar(null);
        cards.show(root, LEVEL_SELECT);
    }

    /** Opens a campaign level on the play board. */
    public void showLevel(Level level) {
        levelPlay.open(level);
        setTitle("Logictory - " + level.category().displayName() + " " + level.displayNumber());
        setJMenuBar(null);
        cards.show(root, LEVEL_PLAY);
    }

    public void showFreeplay() {
        showFreeplay(-1);
    }

    /** Switches to the board and optionally opens the schematics browser on a tab. */
    private void showFreeplay(int schematicsTab) {
        setTitle("Logictory - Freeplay");
        setJMenuBar(freeplay.menuBar());
        cards.show(root, FREEPLAY);
        boolean firstShow = !freeplayShown;
        freeplayShown = true;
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
}
