package com.logictory.ui;

import com.logictory.auth.UserSession;
import com.logictory.ui.kit.GradientBackground;
import com.logictory.ui.kit.RoundedCard;
import com.logictory.ui.kit.Ui;
import com.logictory.ui.theme.ThemeManager;
import com.logictory.ui.theme.ThemeMode;
import com.logictory.ui.theme.ThemePalette;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Frame;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.util.function.Consumer;

/**
 * Main menu: a centred card on a pastel gradient with the wordmark, the session chip
 * and the navigation tiles (Campaign, Online Levels, Level Editor, Sandbox, Settings,
 * Account, Exit). A quick Light/Dark toggle sits in the top-right corner.
 */
public final class MainMenuPanel extends GradientBackground {
    /**
     * Navigation callbacks supplied by the owner (see {@link AppFrame}).
     *
     * @param campaign       opens the local campaign
     * @param onlineLevels   opens the community level browser
     * @param levelEditor    opens the level editor
     * @param sandbox        opens the freeplay sandbox
     * @param settings       opens the settings dialog
     * @param toggleTheme    switches between light and dark
     * @param sessionChanged notified after the user signs in, registers, or logs out
     */
    public record Actions(Runnable campaign, Runnable onlineLevels, Runnable levelEditor, Runnable sandbox,
                          Runnable settings, Runnable toggleTheme, Consumer<UserSession> sessionChanged) {
    }

    private static final int CARD_WIDTH = 600;

    private final Actions actions;
    private UserSession session;
    private final Ui.Chip sessionChip = Ui.chip("", Ui.Hue.PEACH);
    private MenuTile accountTile;

    public MainMenuPanel(UserSession session, Actions actions) {
        super(new BorderLayout());
        this.session = session;
        this.actions = actions;
        setBorder(new EmptyBorder(16, 20, 20, 20));

        add(buildTopBar(), BorderLayout.NORTH);
        // GridBagLayout with a single child centres the card in the available space.
        JPanel center = Ui.clear(new GridBagLayout());
        center.add(buildCard());
        add(center, BorderLayout.CENTER);
        refreshSessionState();
    }

    private JPanel buildTopBar() {
        JPanel bar = Ui.clear(new BorderLayout());
        JButton theme = Ui.ghost(new JButton());
        theme.setName("menu-theme-toggle");
        theme.setFocusable(false);
        ThemeManager.style(theme, b -> {
            boolean dark = ThemeManager.mode() == ThemeMode.DARK;
            b.setText(dark ? "☀  Light mode" : "☾  Dark mode");
            b.setToolTipText("Switch to " + (dark ? "light" : "dark") + " mode");
        });
        theme.addActionListener(e -> actions.toggleTheme().run());
        bar.add(theme, BorderLayout.EAST);
        return bar;
    }

    private JComponent buildCard() {
        RoundedCard card = new RoundedCard(new BorderLayout(0, 22));
        card.padding(30, 34, 26, 34);
        card.add(buildHeader(), BorderLayout.NORTH);
        card.add(buildMenu(), BorderLayout.CENTER);
        card.add(buildFooter(), BorderLayout.SOUTH);
        // Fixed (scaled) width; the height follows the content.
        JPanel sized = new JPanel(new BorderLayout()) {
            @Override
            public Dimension getPreferredSize() {
                Dimension d = card.getPreferredSize();
                return new Dimension(UiScale.px(CARD_WIDTH, UiScale.currentScalePercent()), d.height);
            }
        };
        sized.setOpaque(false);
        sized.add(card);
        return sized;
    }

    /** Logo mark, wordmark, tagline and session chip. */
    private JPanel buildHeader() {
        JPanel header = Ui.clear(new BorderLayout(18, 0));
        header.add(new LogoMark(), BorderLayout.WEST);

        JPanel text = Ui.clear(new BorderLayout(0, 4));
        JLabel title = Ui.title("LOGICTORY", 34f);
        title.setName("menu-title");
        JLabel subtitle = Ui.dim("Wire logic gates, crack goal tables, share your own puzzles.", 13f);
        JPanel chipRow = Ui.clear(new FlowLayout(FlowLayout.LEFT, 0, 4));
        sessionChip.setName("menu-session");
        chipRow.add(sessionChip);
        text.add(title, BorderLayout.NORTH);
        text.add(subtitle, BorderLayout.CENTER);
        text.add(chipRow, BorderLayout.SOUTH);
        header.add(text, BorderLayout.CENTER);
        return header;
    }

    /** Two feature tiles on top, a 2x2 grid of smaller tiles below. */
    private JPanel buildMenu() {
        JPanel menu = Ui.clear(new BorderLayout(0, 12));

        JPanel featured = Ui.clear(new GridLayout(1, 2, 12, 0));
        featured.add(new MenuTile("menu-campaign", "▶", "Campaign",
                "120 levels across 4 chapters", Ui.Hue.LAVENDER, true, actions.campaign()));
        featured.add(new MenuTile("menu-online-levels", "◎", "Online Levels",
                "Play puzzles from the community", Ui.Hue.SKY, true, actions.onlineLevels()));

        JPanel grid = Ui.clear(new GridLayout(2, 2, 12, 12));
        grid.add(new MenuTile("menu-level-editor", "✎", "Level Editor",
                "Design and upload a level", Ui.Hue.MINT, false, actions.levelEditor()));
        grid.add(new MenuTile("menu-sandbox", "◇", "Sandbox",
                "Free building and schematics", Ui.Hue.PEACH, false, actions.sandbox()));
        grid.add(new MenuTile("menu-settings", "⚙", "Settings",
                "Theme, scale and board", Ui.Hue.LAVENDER, false, actions.settings()));
        accountTile = new MenuTile("menu-account", "☺", "", "", Ui.Hue.ROSE, false, this::switchAccount);
        grid.add(accountTile);

        menu.add(featured, BorderLayout.NORTH);
        menu.add(grid, BorderLayout.CENTER);
        return menu;
    }

    private JPanel buildFooter() {
        JPanel footer = Ui.clear(new BorderLayout());
        footer.add(Ui.dim("v1.0  ·  Made with Java Swing", 11f), BorderLayout.WEST);
        JButton exit = Ui.ghost("Exit");
        exit.setName("menu-exit");
        exit.setFocusable(false);
        exit.addActionListener(e -> System.exit(0));
        footer.add(exit, BorderLayout.EAST);
        return footer;
    }

    /** Updates the session chip and account tile for the current session. */
    private void refreshSessionState() {
        if (session.isGuest()) {
            sessionChip.setText("●  Playing as guest");
            sessionChip.setHue(Ui.Hue.PEACH);
            accountTile.setTexts("Sign In", "Log in or create an account");
        } else {
            sessionChip.setText("●  Signed in as " + session.getUsername());
            sessionChip.setHue(Ui.Hue.MINT);
            accountTile.setTexts("Log Out", "Signed in as " + session.getUsername());
        }
    }

    /** Visible for tests: the account tile's current title. */
    String accountTitle() {
        return accountTile.title();
    }

    /** Updates the panel after the session was changed elsewhere (e.g. signing in from the editor). */
    public void setSession(UserSession session) {
        this.session = session;
        refreshSessionState();
    }

    /**
     * Signing in opens the login dialog; logging out returns to guest mode. The current
     * session is kept if the user cancels the dialog.
     */
    private void switchAccount() {
        UserSession newSession;
        if (session.isGuest()) {
            Frame owner = SwingUtilities.getWindowAncestor(this) instanceof Frame frame ? frame : null;
            newSession = new LoginDialog(owner).showDialog();
        } else {
            newSession = UserSession.guest();
        }
        if (newSession != null) {
            setSession(newSession);
            actions.sessionChanged().accept(newSession);
        }
    }

    // ------------------------------------------------------------ components

    /** A rounded, hue-tinted navigation tile with an icon disc, a title and a caption. */
    private static final class MenuTile extends JButton {
        private static final int ARC = 20;
        private final Ui.Hue hue;
        private final boolean featured;
        private final String icon;
        private final JLabel title;
        private final JLabel caption;

        MenuTile(String name, String icon, String titleText, String captionText, Ui.Hue hue, boolean featured,
                 Runnable action) {
            this.hue = hue;
            this.featured = featured;
            this.icon = icon;
            setName(name);
            setFocusable(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            int iconSpace = featured ? 62 : 50;
            setBorder(new EmptyBorder(featured ? 18 : 12, iconSpace, featured ? 18 : 12, 12));
            setLayout(new BorderLayout(0, 2));

            title = new JLabel(titleText);
            title.setFont(title.getFont().deriveFont(Font.BOLD, featured ? 17f : 14f));
            caption = new JLabel(captionText);
            caption.setFont(caption.getFont().deriveFont(Font.PLAIN, 11.5f));
            caption.setVerticalAlignment(SwingConstants.TOP);
            add(title, BorderLayout.NORTH);
            add(caption, BorderLayout.CENTER);
            getAccessibleContext().setAccessibleName(titleText);
            addActionListener(e -> {
                if (action != null) {
                    action.run();
                }
            });
        }

        void setTexts(String titleText, String captionText) {
            title.setText(titleText);
            caption.setText(captionText);
            getAccessibleContext().setAccessibleName(titleText);
        }

        /** The tile's title, for tests. */
        String title() {
            return title.getText();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            ThemePalette p = ThemeManager.palette();
            boolean hover = getModel().isRollover();
            boolean pressed = getModel().isPressed();
            Color soft = hue.soft();
            Color strong = hue.strong();
            Color fill = featured ? soft : (hover ? soft : p.surfaceAlt());
            if (featured && hover) {
                fill = ThemePalette.mix(soft, strong, 0.12);
            }
            if (pressed) {
                fill = ThemePalette.mix(soft, strong, 0.22);
            }
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ARC, ARC);
            g2.setStroke(new BasicStroke(hover ? 1.6f : 1f));
            g2.setColor(hover ? strong : ThemePalette.mix(p.border(), soft, 0.4));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ARC, ARC);

            int disc = featured ? 40 : 32;
            int discX = featured ? 14 : 10;
            int discY = (getHeight() - disc) / 2;
            g2.setColor(featured ? strong : soft);
            g2.fillOval(discX, discY, disc, disc);
            g2.setFont(getFont().deriveFont(Font.BOLD, featured ? 18f : 15f));
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(featured ? p.onAccent() : strong);
            g2.drawString(icon, discX + (disc - fm.stringWidth(icon)) / 2,
                    discY + (disc - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();

            title.setForeground(p.text());
            caption.setForeground(p.textDim());
            super.paintComponent(g);
        }
    }

    /** Small logo: a gradient rounded square holding a stylised AND gate. */
    private static final class LogoMark extends JComponent {
        LogoMark() {
            setPreferredSize(new Dimension(76, 76));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            ThemePalette p = ThemeManager.palette();
            int size = Math.min(getWidth(), getHeight()) - 4;
            int x = (getWidth() - size) / 2;
            int y = (getHeight() - size) / 2;
            g2.setPaint(new GradientPaint(x, y, p.lavenderStrong(), x + size, y + size, p.skyStrong()));
            g2.fillRoundRect(x, y, size, size, 24, 24);

            // AND gate silhouette.
            float s = size / 76f;
            g2.setColor(p.onAccent());
            g2.setStroke(new BasicStroke(4f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int gx = x + Math.round(24 * s);
            int gy = y + Math.round(22 * s);
            int gw = Math.round(18 * s);
            int gh = Math.round(32 * s);
            g2.drawLine(gx, gy, gx + gw, gy);
            g2.drawLine(gx, gy + gh, gx + gw, gy + gh);
            g2.drawLine(gx, gy, gx, gy + gh);
            g2.drawArc(gx + gw - gh / 2, gy, gh, gh, -90, 180);
            // Pins.
            g2.drawLine(gx - Math.round(10 * s), gy + Math.round(9 * s), gx, gy + Math.round(9 * s));
            g2.drawLine(gx - Math.round(10 * s), gy + gh - Math.round(9 * s), gx, gy + gh - Math.round(9 * s));
            g2.drawLine(gx + gw + gh / 2, gy + gh / 2, gx + gw + gh / 2 + Math.round(9 * s), gy + gh / 2);
            g2.setColor(p.mint());
            int dot = Math.round(8 * s);
            g2.fillOval(gx + gw + gh / 2 + Math.round(9 * s) - dot / 2, gy + gh / 2 - dot / 2, dot, dot);
            g2.dispose();
        }
    }
}
