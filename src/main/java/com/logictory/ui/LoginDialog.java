package com.logictory.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.logictory.auth.AuthService;
import com.logictory.auth.UserSession;
import com.logictory.ui.kit.GradientBackground;
import com.logictory.ui.kit.RoundedCard;
import com.logictory.ui.kit.Ui;
import com.logictory.ui.theme.ThemePalette;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GridLayout;
import java.sql.SQLException;

/**
 * Modal sign-in dialog offering login, registration, or guest play.
 * Use {@link #showDialog()} to block until the user chooses; it returns the
 * resulting session, or {@code null} if the user cancelled or closed the dialog.
 */
public class LoginDialog extends JDialog {
    private static final int FIELD_COLUMNS = 20;
    /** Non-empty placeholder so the status row keeps its height before any message is shown. */
    private static final String EMPTY_STATUS = " ";

    private final AuthService authService = new AuthService();
    private final JTextField usernameField = new JTextField(FIELD_COLUMNS);
    private final JPasswordField passwordField = new JPasswordField(FIELD_COLUMNS);
    private final JLabel statusLabel = new JLabel(EMPTY_STATUS, SwingConstants.CENTER);
    /** The chosen session; stays {@code null} unless a login, registration or guest choice succeeds. */
    private UserSession session;

    /** Builds the dialog centered over {@code owner} (which may be {@code null}). */
    public LoginDialog(Frame owner) {
        super(owner, "Logictory - Sign In", true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setResizable(false);
        initUI();
        // Pack once so components have real sizes to use as scaling baselines,
        // then pack again to fit the scaled result.
        pack();
        UiScale.apply(this, UiScale.currentScalePercent());
        pack();
        setLocationRelativeTo(owner);
    }

    private void initUI() {
        GradientBackground root = new GradientBackground(new BorderLayout());
        root.setBorder(new EmptyBorder(26, 30, 26, 30));

        RoundedCard card = new RoundedCard(new BorderLayout(0, 16));
        card.padding(22, 26, 20, 26);

        JPanel header = Ui.clear(new GridLayout(0, 1, 0, 4));
        JLabel mark = Ui.eyebrow("◆  Logictory account");
        mark.setHorizontalAlignment(SwingConstants.CENTER);
        JLabel title = Ui.title("Welcome back", 22f);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        JLabel subtitle = Ui.dim("Sign in to upload levels and sync schematics.", 12f);
        subtitle.setHorizontalAlignment(SwingConstants.CENTER);
        header.add(mark);
        header.add(title);
        header.add(subtitle);

        usernameField.setName("login-username");
        passwordField.setName("login-password");
        usernameField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Username");
        passwordField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Password (4+ characters)");
        usernameField.putClientProperty(FlatClientProperties.STYLE, "margin: 6,10,6,10");
        passwordField.putClientProperty(FlatClientProperties.STYLE, "margin: 6,10,6,10; showRevealButton: true");

        JPanel form = Ui.clear(new GridLayout(0, 1, 0, 6));
        form.add(Ui.dim("Username", 12f));
        form.add(usernameField);
        form.add(Ui.dim("Password", 12f));
        form.add(passwordField);
        Ui.foreground(statusLabel, ThemePalette::error);
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.BOLD, 12f));
        form.add(statusLabel);

        JButton loginButton = Ui.primary("Sign In");
        loginButton.setName("login-submit");
        loginButton.addActionListener(e -> handleLogin());
        JButton registerButton = Ui.secondary("Create Account");
        registerButton.addActionListener(e -> handleRegister());
        JButton guestButton = Ui.ghost("Continue as Guest");
        guestButton.addActionListener(e -> finish(UserSession.guest()));
        JButton cancelButton = Ui.ghost("Cancel");
        cancelButton.addActionListener(e -> finish(null));

        JPanel buttons = Ui.clear(new GridLayout(0, 1, 0, 8));
        JPanel main = Ui.clear(new GridLayout(1, 2, 8, 0));
        main.add(loginButton);
        main.add(registerButton);
        JPanel minor = Ui.clear(new GridLayout(1, 2, 8, 0));
        minor.add(guestButton);
        minor.add(cancelButton);
        buttons.add(main);
        buttons.add(minor);

        card.add(header, BorderLayout.NORTH);
        card.add(form, BorderLayout.CENTER);
        card.add(buttons, BorderLayout.SOUTH);
        root.add(card, BorderLayout.CENTER);

        setContentPane(root);
        // Enter in either field triggers Sign In.
        getRootPane().setDefaultButton(loginButton);
    }

    /** Records the outcome and closes the dialog, which unblocks {@link #showDialog()}. */
    private void finish(UserSession result) {
        session = result;
        dispose();
    }

    private String password() {
        return new String(passwordField.getPassword());
    }

    /** Attempts a login; stays open with an error message on bad credentials or a database failure. */
    private void handleLogin() {
        try {
            UserSession result = authService.login(usernameField.getText(), password());
            if (result != null) {
                finish(result);
            } else {
                statusLabel.setText("Invalid username or password.");
            }
        } catch (SQLException ex) {
            statusLabel.setText("Database unavailable. Try Guest mode.");
        }
    }

    /**
     * Attempts registration. Validation errors from {@link AuthService} carry a
     * user-facing message; SQL errors (duplicate user or offline DB) get a generic one.
     */
    private void handleRegister() {
        try {
            finish(authService.register(usernameField.getText(), password()));
        } catch (IllegalArgumentException ex) {
            statusLabel.setText(ex.getMessage());
        } catch (SQLException ex) {
            statusLabel.setText("Registration failed (username may exist or DB offline).");
        }
    }

    /**
     * Shows the dialog and blocks (it is modal) until it closes.
     *
     * @return the signed-in, registered or guest session, or {@code null} if the user cancelled
     */
    public UserSession showDialog() {
        setVisible(true);
        return session;
    }
}
