package com.logictory.ui;

import com.logictory.auth.UserSession;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.util.function.Consumer;

/**
 * Main menu content, embedded in the single application window. Shows the
 * title, the current sign-in state, and buttons that delegate navigation to
 * callbacks supplied by the owner (see {@link AppFrame}).
 */
public final class MainMenuPanel extends JPanel {
    private static final Color SUBTITLE_COLOR = new Color(0x9aa0b0);
    private static final Color GUEST_STATUS_COLOR = new Color(230, 165, 60);
    private static final Color SIGNED_IN_STATUS_COLOR = new Color(95, 200, 120);
    private static final float MENU_BUTTON_FONT_SIZE = 15f;
    private static final int MENU_BUTTON_COUNT = 6;

    private final Runnable onFreeplay;
    private final Consumer<UserSession> onSessionChanged;
    // Optional navigation callbacks; a null callback makes its button a no-op.
    private final Runnable onLocalLevels;
    private final Runnable onSavedSchematics;
    private final Runnable onOnlineLevels;
    private UserSession session;
    private final JLabel userStatusLabel = new JLabel();
    // Buttons whose text or tooltip depends on the session; see refreshSessionState().
    private JButton onlineLevelsButton;
    private JButton schematicsButton;
    private JButton accountButton;

    /** Creates a menu without campaign or schematics navigation. */
    public MainMenuPanel(UserSession session, Runnable onFreeplay, Consumer<UserSession> onSessionChanged) {
        this(session, onFreeplay, onSessionChanged, null, null);
    }

    /** Creates a menu without campaign navigation. */
    public MainMenuPanel(UserSession session, Runnable onFreeplay, Consumer<UserSession> onSessionChanged,
                         Runnable onSavedSchematics, Runnable onOnlineLevels) {
        this(session, onFreeplay, onSessionChanged, null, onSavedSchematics, onOnlineLevels);
    }

    /**
     * Creates the full main menu.
     *
     * @param session           the session the app started with
     * @param onFreeplay        opens the freeplay sandbox
     * @param onSessionChanged  notified after the user signs in, registers or switches to guest
     * @param onLocalLevels     opens the local campaign (nullable)
     * @param onSavedSchematics opens the user's saved schematics (nullable)
     * @param onOnlineLevels    opens community schematics (nullable)
     */
    public MainMenuPanel(UserSession session, Runnable onFreeplay, Consumer<UserSession> onSessionChanged,
                         Runnable onLocalLevels, Runnable onSavedSchematics, Runnable onOnlineLevels) {
        this.session = session;
        this.onFreeplay = onFreeplay;
        this.onSessionChanged = onSessionChanged;
        this.onLocalLevels = onLocalLevels;
        this.onSavedSchematics = onSavedSchematics;
        this.onOnlineLevels = onOnlineLevels;

        // GridBagLayout with a single child and default constraints centers the
        // fixed-size card in whatever space the window gives the menu.
        setLayout(new GridBagLayout());
        setBorder(new EmptyBorder(24, 24, 24, 24));

        JPanel card = new JPanel(new BorderLayout(16, 16));
        card.setPreferredSize(new Dimension(520, 500));
        card.setBorder(new EmptyBorder(28, 40, 28, 40));
        card.add(buildHeader(), BorderLayout.NORTH);
        card.add(buildMenu(), BorderLayout.CENTER);

        add(card);
        refreshSessionState();
    }

    /** Title, subtitle and session status, stacked in equal-height rows. */
    private JPanel buildHeader() {
        JPanel header = new JPanel(new GridLayout(3, 1, 4, 4));

        JLabel title = new JLabel("LOGICTORY", SwingConstants.CENTER);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 34f));

        JLabel subtitle = new JLabel("Educational Logic Gate Tower Defense", SwingConstants.CENTER);
        subtitle.setFont(subtitle.getFont().deriveFont(Font.PLAIN, 14f));
        subtitle.setForeground(SUBTITLE_COLOR);

        userStatusLabel.setHorizontalAlignment(SwingConstants.CENTER);
        userStatusLabel.setFont(userStatusLabel.getFont().deriveFont(Font.BOLD, 12f));

        header.add(title);
        header.add(subtitle);
        header.add(userStatusLabel);
        return header;
    }

    /** The column of menu buttons; the two play modes are bold, the rest plain. */
    private JPanel buildMenu() {
        JPanel menuPanel = new JPanel(new GridLayout(MENU_BUTTON_COUNT, 1, 10, 10));

        JButton playLocalButton = menuButton("Play Local Campaign", true, () -> runIfPresent(onLocalLevels));
        JButton freeplayButton = menuButton("Freeplay (Sandbox)", true, onFreeplay);
        onlineLevelsButton = menuButton("Online Schematics", false, () -> runIfPresent(onOnlineLevels));
        schematicsButton = menuButton("My Schematics (Upload / Save)", false,
                () -> runIfPresent(onSavedSchematics));
        // Text is set by refreshSessionState() since it depends on guest vs signed-in.
        accountButton = menuButton("", false, this::switchAccount);
        JButton exitButton = menuButton("Exit", false, () -> System.exit(0));

        menuPanel.add(playLocalButton);
        menuPanel.add(freeplayButton);
        menuPanel.add(onlineLevelsButton);
        menuPanel.add(schematicsButton);
        menuPanel.add(accountButton);
        menuPanel.add(exitButton);
        return menuPanel;
    }

    /** Creates a menu button at the menu font size, optionally bold, running {@code action} on click. */
    private static JButton menuButton(String text, boolean bold, Runnable action) {
        JButton button = new JButton(text);
        Font base = button.getFont();
        button.setFont(bold
                ? base.deriveFont(Font.BOLD, MENU_BUTTON_FONT_SIZE)
                : base.deriveFont(MENU_BUTTON_FONT_SIZE));
        button.addActionListener(e -> action.run());
        return button;
    }

    private static void runIfPresent(Runnable action) {
        if (action != null) {
            action.run();
        }
    }

    /** Updates the status line, account button and tooltips for the current session. */
    private void refreshSessionState() {
        boolean isGuest = session.isGuest();
        if (isGuest) {
            userStatusLabel.setText("Guest Mode (Online features disabled)");
            userStatusLabel.setForeground(GUEST_STATUS_COLOR);
            accountButton.setText("Sign In / Register");
        } else {
            userStatusLabel.setText("Signed in as: " + session.getUsername());
            userStatusLabel.setForeground(SIGNED_IN_STATUS_COLOR);
            accountButton.setText("Logout");
        }

        // Guests can still browse community circuits and manage local schematics;
        // only publishing and database-backed saves require an account.
        onlineLevelsButton.setEnabled(true);
        schematicsButton.setEnabled(true);
        onlineLevelsButton.setToolTipText(isGuest
                ? "Browse community schematics; sign in to publish."
                : "Browse and copy community schematics.");
        schematicsButton.setToolTipText(isGuest
                ? "Manage local schematics; sign in to save to your account."
                : "Manage and publish your schematics.");
    }

    /**
     * Opens the login dialog (used for both "Sign In" and "Logout"). The current
     * session is kept if the user dismisses the dialog with Exit or the close box.
     */
    private void switchAccount() {
        Frame owner = SwingUtilities.getWindowAncestor(this) instanceof Frame frame ? frame : null;
        UserSession newSession = new LoginDialog(owner).showDialog();
        if (newSession != null) {
            this.session = newSession;
            onSessionChanged.accept(newSession);
            refreshSessionState();
        }
    }
}
