package com.logictory.ui;

import com.logictory.auth.AuthService;
import com.logictory.auth.UserSession;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.sql.SQLException;

/**
 * Modal sign-in dialog offering login, registration, guest play, or exit.
 * Use {@link #showDialog()} to block until the user chooses; it returns the
 * resulting session, or {@code null} if the user chose Exit or closed the dialog.
 */
public class LoginDialog extends JDialog {
    private static final int FIELD_COLUMNS = 18;
    private static final Color ERROR_COLOR = new Color(220, 90, 90);
    /** Non-empty placeholder so the status row keeps its height before any message is shown. */
    private static final String EMPTY_STATUS = " ";

    private final AuthService authService = new AuthService();
    private final JTextField usernameField = new JTextField(FIELD_COLUMNS);
    private final JPasswordField passwordField = new JPasswordField(FIELD_COLUMNS);
    private final JLabel statusLabel = new JLabel(EMPTY_STATUS);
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
        UiScale.apply(this, UiScale.DEFAULT_SCALE_PERCENT);
        pack();
        setLocationRelativeTo(owner);
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        JLabel title = new JLabel("Welcome to Logictory", SwingConstants.CENTER);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 20f));
        root.add(title, BorderLayout.NORTH);
        root.add(buildForm(), BorderLayout.CENTER);

        JButton loginButton = button("Login", this::handleLogin);
        JPanel buttons = new JPanel(new GridLayout(2, 2, 8, 8));
        buttons.add(loginButton);
        buttons.add(button("Register", this::handleRegister));
        buttons.add(button("Play as Guest", () -> finish(UserSession.guest())));
        buttons.add(button("Exit", () -> finish(null)));
        root.add(buttons, BorderLayout.SOUTH);

        setContentPane(root);
        // Enter in either field triggers Login.
        getRootPane().setDefaultButton(loginButton);
    }

    /** Builds the username/password grid with the status line spanning both columns below. */
    private JPanel buildForm() {
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        addFormRow(form, gbc, 0, "Username:", usernameField);
        addFormRow(form, gbc, 1, "Password:", passwordField);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        statusLabel.setForeground(ERROR_COLOR);
        statusLabel.setHorizontalAlignment(SwingConstants.CENTER);
        form.add(statusLabel, gbc);
        return form;
    }

    /** Adds a "label: field" row at {@code row}; the shared constraints object is mutated and reused. */
    private static void addFormRow(JPanel form, GridBagConstraints gbc, int row, String label, JComponent field) {
        gbc.gridy = row;
        gbc.gridx = 0;
        form.add(new JLabel(label), gbc);
        gbc.gridx = 1;
        form.add(field, gbc);
    }

    private static JButton button(String text, Runnable action) {
        JButton button = new JButton(text);
        button.addActionListener(e -> action.run());
        return button;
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
     * @return the signed-in, registered or guest session, or {@code null} if the user exited
     */
    public UserSession showDialog() {
        setVisible(true);
        return session;
    }
}
