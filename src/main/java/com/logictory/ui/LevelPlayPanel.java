package com.logictory.ui;

import com.logictory.auth.UserSession;
import com.logictory.game.Circuit;
import com.logictory.game.CircuitState;
import com.logictory.level.GateLimits;
import com.logictory.level.Level;
import com.logictory.level.LevelBoard;
import com.logictory.level.LevelCatalog;
import com.logictory.level.LevelCategory;
import com.logictory.level.LevelChecker;
import com.logictory.level.ProgressStore;
import com.logictory.prefs.AppPreferences;
import com.logictory.schematic.SchematicStore;
import com.logictory.ui.freeplay.CircuitCanvas;
import com.logictory.ui.freeplay.GatePalette;
import com.logictory.ui.freeplay.SchematicsDialog;
import com.logictory.ui.kit.RoundedCard;
import com.logictory.ui.kit.Ui;
import com.logictory.ui.theme.ThemeManager;
import com.logictory.ui.theme.ThemePalette;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Window;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Plays a level on the same circuit board used by freeplay.
 *
 * <p>Layout: header bar (back, level title, toolbar) on top, gate palette on the
 * left, the board in the centre, an objective/goal-table card on the right, and a
 * status bar at the bottom. Opening or resetting a level places the fixed INPUT and
 * OUTPUT gates from {@link LevelBoard}; "Test Circuit" checks the wiring against the
 * goal table. What happens on success depends on the {@link PlayMode}.</p>
 */
public final class LevelPlayPanel extends JPanel {
    /** Unscaled side panel width; scaled by the UI scale preference when the panel is built. */
    private static final int SIDE_PANEL_BASE_WIDTH = 380;
    /** Upper bound for the side panel's minimum width so the board keeps room on small windows. */
    private static final int SIDE_PANEL_MAX_MIN_WIDTH = 300;
    /** Passed to {@link LevelGoalTable#highlightRow(int)} to clear highlighting. */
    private static final int NO_ROW = -1;

    private final Circuit circuit = new Circuit();
    private final CircuitCanvas canvas = new CircuitCanvas(circuit);
    private final Supplier<UserSession> sessionSupplier;
    private final Consumer<AppPreferences> preferencesChanged;
    private final SchematicStore schematicStore = new SchematicStore();
    private final PlayMode campaignMode;

    private final JLabel titleLabel = Ui.eyebrow("");
    private final JLabel nameLabel = Ui.title("", 20f);
    private final JLabel descriptionLabel = Ui.dim("", 12f);
    private final JLabel mappingLabel = Ui.text("", 12f, Font.PLAIN);
    private final JLabel rulesLabel = Ui.text("", 12f, Font.PLAIN);
    /** Repainted after every edit so its gate-limit badges stay current. */
    private GatePalette palette;
    private final JLabel statusDot = new JLabel("●");
    private final JLabel statusLabel = new JLabel(" ");
    /** Holds the current level's {@link LevelGoalTable}; replaced on every reset. */
    private final JPanel goalHost = Ui.clear(new BorderLayout());
    private final JButton testButton = Ui.filled(new JButton("✓  Test Circuit"), Ui.Hue.MINT);
    private final JButton nextButton = Ui.secondary("Next Level  →");
    private final JButton backButton = Ui.ghost("←  Levels");
    private final JButton resetButton = Ui.ghost("↺  Reset");
    private final JButton preferencesButton = Ui.ghost("⚙  Settings");
    private final JButton schematicsButton = Ui.ghost("◇  Schematics");
    private final JButton pasteButton = Ui.ghost("Paste");

    private Level level;
    private PlayMode mode;
    private AppPreferences preferences;
    private LevelGoalTable goalTable;
    /** Status colour role, re-resolved on theme switches. */
    private Function<ThemePalette, Color> statusColor = ThemePalette::textDim;

    /** Creates a panel with a guest session, default preferences, and preference changes ignored. */
    public LevelPlayPanel(Runnable onBack, ProgressStore progress, Runnable onProgressChanged) {
        this(onBack, progress, onProgressChanged, UserSession::guest,
                AppPreferences.defaults(), ignored -> { });
    }

    /**
     * Creates the level board.
     *
     * @param onBack             returns to the campaign level browser
     * @param progress           where cleared campaign levels are recorded
     * @param onProgressChanged  notified after a campaign level is cleared
     * @param sessionSupplier    current user session (looked up lazily for the schematics dialog)
     * @param preferences        initial board preferences
     * @param preferencesChanged receives preferences edited from this panel's Settings dialog
     */
    public LevelPlayPanel(Runnable onBack, ProgressStore progress, Runnable onProgressChanged,
                          Supplier<UserSession> sessionSupplier, AppPreferences preferences,
                          Consumer<AppPreferences> preferencesChanged) {
        this.sessionSupplier = sessionSupplier;
        this.preferences = preferences;
        this.preferencesChanged = preferencesChanged;
        this.campaignMode = campaignMode(onBack, progress, onProgressChanged);

        setLayout(new BorderLayout());
        Ui.background(this, ThemePalette::board);

        add(buildHeader(), BorderLayout.NORTH);
        add(buildPalette(), BorderLayout.WEST);
        add(canvas, BorderLayout.CENTER);
        add(buildSidePanel(), BorderLayout.EAST);
        add(buildStatusBar(), BorderLayout.SOUTH);

        canvas.setStatusSink(statusLabel::setText);
        // Palette badges show how many limited gates are left after every edit.
        canvas.setEditStateListener(() -> {
            if (palette != null) {
                palette.repaint();
            }
        });
        canvas.setName("level-canvas");
        canvas.applyPreferences(preferences);
    }

    /** Campaign behaviour: record progress, offer the next level in the chapter. */
    private static PlayMode campaignMode(Runnable onBack, ProgressStore progress, Runnable onProgressChanged) {
        return new PlayMode() {
            @Override
            public String backLabel() {
                return "Levels";
            }

            @Override
            public void back() {
                onBack.run();
            }

            @Override
            public String solved(Level level, CircuitState solution) {
                String message = "Level cleared! All goal rows match.";
                try {
                    progress.complete(level);
                } catch (IOException e) {
                    message = "Cleared, but progress could not be saved: " + e.getMessage();
                }
                onProgressChanged.run();
                return message;
            }

            @Override
            public Level next(Level level) {
                return LevelCatalog.next(level);
            }

            @Override
            public boolean allowsOnlineSchematics(Level level) {
                return LevelPlayPanel.allowsOnlineSchematics(level.category());
            }
        };
    }

    /** Opens a campaign level: updates the titles and objective, resets the board, and fits the view. */
    public void open(Level level) {
        open(level, campaignMode, null);
    }

    /**
     * Opens {@code level} under {@code mode}.
     *
     * @param board a board to restore instead of the empty scaffold (e.g. the author's last
     *              attempt in the editor), or {@code null}; it must come from the same level shape
     */
    public void open(Level level, PlayMode mode, CircuitState board) {
        this.level = level;
        this.mode = mode;
        canvas.applyPreferences(preferences);
        backButton.setText("←  " + mode.backLabel());
        titleLabel.setText(mode.eyebrow(level).toUpperCase());
        nameLabel.setText(level.name());
        String description = level.description().isBlank()
                ? "Match every row of the goal table." : level.description();
        // HTML with a fixed div width makes the labels wrap instead of growing the side panel.
        descriptionLabel.setText("<html><div style='width: 300px'>" + escape(description) + "</div></html>");
        mappingLabel.setText("<html><div style='width: 300px'>Inputs top to bottom: <b>"
                + escape(String.join(", ", level.inputLabels()))
                + "</b><br>Outputs top to bottom: <b>"
                + escape(String.join(", ", level.outputLabels())) + "</b></div></html>");
        List<String> rules = level.gateLimits().describe();
        rulesLabel.setVisible(!rules.isEmpty());
        rulesLabel.setText("<html><div style='width: 300px'>Gate rules: <b>"
                + escape(String.join(" · ", rules)) + "</b></div></html>");
        canvas.setFixedGates(pinNames(level));
        canvas.setGateLimits(level.gateLimits());
        resetLevel();
        if (board != null) {
            canvas.loadState(board);
            canvas.clearHistory();
        }
        canvas.fitView();
    }

    /**
     * The level's INPUT and OUTPUT gate ids mapped to their goal-table names. The canvas
     * draws these names under the pins and lets them be moved but not deleted, cut or copied.
     */
    static Map<Integer, String> pinNames(Level level) {
        Map<Integer, String> names = new LinkedHashMap<>();
        List<Integer> inputs = LevelBoard.inputIds(level);
        for (int i = 0; i < inputs.size(); i++) {
            names.put(inputs.get(i), level.inputLabels().get(i));
        }
        List<Integer> outputs = LevelBoard.outputIds(level);
        for (int i = 0; i < outputs.size(); i++) {
            names.put(outputs.get(i), level.outputLabels().get(i));
        }
        return names;
    }

    /** The current board, e.g. for the editor to remember the author's attempt. */
    public CircuitState boardState() {
        return circuit.snapshot();
    }

    /** Applies preferences pushed from elsewhere in the app (no change callback is fired). */
    public void applyPreferences(AppPreferences next) {
        preferences = next;
        canvas.applyPreferences(next);
    }

    /** Whether the schematics dialog may show its Online tab for campaign levels of {@code category}. */
    static boolean allowsOnlineSchematics(LevelCategory category) {
        return category == LevelCategory.CHALLENGES || category == LevelCategory.CUSTOM;
    }

    // ---------------------------------------------------------------- layout

    /** Back button, level title/name, and the toolbar (settings, schematics, paste, reset). */
    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(14, 0));
        ThemeManager.style(header, h -> {
            h.setBackground(ThemeManager.palette().surface());
            h.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, ThemeManager.palette().border()),
                    new EmptyBorder(10, 14, 10, 14)));
        });

        configureButton(backButton, "level-play-back", () -> mode.back());

        JPanel titles = Ui.clear(new BorderLayout(0, 0));
        titles.add(titleLabel, BorderLayout.NORTH);
        titles.add(nameLabel, BorderLayout.CENTER);

        configureButton(resetButton, "level-reset", this::resetLevel);
        configureButton(preferencesButton, "level-preferences", this::showPreferences);
        configureButton(schematicsButton, "level-schematics", this::showSchematics);
        configureButton(pasteButton, "level-paste", canvas::pasteClipboard);
        pasteButton.setToolTipText("Paste the copied schematic or circuit selection");
        resetButton.setToolTipText("Remove everything except the level's inputs and outputs");

        JPanel actions = Ui.clear(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        actions.add(preferencesButton);
        actions.add(schematicsButton);
        actions.add(pasteButton);
        actions.add(resetButton);

        JPanel left = Ui.clear(new FlowLayout(FlowLayout.LEFT, 10, 0));
        left.add(backButton);
        left.add(titles);

        header.add(left, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);
        return header;
    }

    /**
     * Vertically scrolling gate palette that drags gates onto {@link #canvas}. Every playable
     * gate is always listed; gates the level forbids are shown locked.
     */
    private JScrollPane buildPalette() {
        palette = new GatePalette(canvas, GateLimits.PLAYABLE);
        palette.setName("level-palette");
        JScrollPane scroll = new JScrollPane(palette);
        ThemeManager.style(scroll, sp -> {
            sp.getViewport().setBackground(ThemeManager.palette().surfaceAlt());
            sp.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, ThemeManager.palette().border()));
        });
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    /** Objective card with the goal table, and Test / Next buttons pinned to the bottom. */
    private JPanel buildSidePanel() {
        JPanel side = new JPanel(new BorderLayout(0, 12));
        ThemeManager.style(side, s -> {
            s.setBackground(ThemeManager.palette().surfaceAlt());
            s.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 1, 0, 0, ThemeManager.palette().border()),
                    new EmptyBorder(14, 14, 14, 14)));
        });
        // Sized from the preferences at construction time; only the height is left to the layout.
        int scaledWidth = UiScale.px(SIDE_PANEL_BASE_WIDTH, preferences.uiScalePercent());
        side.setPreferredSize(new Dimension(scaledWidth, 0));
        side.setMinimumSize(new Dimension(Math.min(SIDE_PANEL_MAX_MIN_WIDTH, scaledWidth), 0));

        RoundedCard card = new RoundedCard(new BorderLayout(0, 12));
        card.padding(16, 16, 14, 16);

        JPanel details = Ui.clear(new BorderLayout(0, 8));
        details.add(Ui.eyebrow("Objective"), BorderLayout.NORTH);
        JPanel text = Ui.clear(new BorderLayout(0, 8));
        text.add(descriptionLabel, BorderLayout.NORTH);
        text.add(mappingLabel, BorderLayout.CENTER);
        rulesLabel.setName("level-gate-rules");
        rulesLabel.setVisible(false);
        text.add(rulesLabel, BorderLayout.SOUTH);
        details.add(text, BorderLayout.CENTER);

        goalHost.setName("goal-host");
        JScrollPane goalScroll = Ui.clearScroll(goalHost);

        card.add(details, BorderLayout.NORTH);
        card.add(goalScroll, BorderLayout.CENTER);

        JPanel actions = Ui.clear(new GridLayout(1, 2, 8, 0));
        configureButton(testButton, "level-test", this::testCircuit);
        configureButton(nextButton, "level-next", this::openNext);
        nextButton.setEnabled(false);
        actions.add(testButton);
        actions.add(nextButton);

        side.add(card, BorderLayout.CENTER);
        side.add(actions, BorderLayout.SOUTH);
        return side;
    }

    /** Coloured dot and live status message on the left, a static controls hint on the right. */
    private JPanel buildStatusBar() {
        JPanel bar = new JPanel(new BorderLayout(8, 0));
        ThemeManager.style(bar, b -> {
            b.setBackground(ThemeManager.palette().surface());
            b.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(1, 0, 0, 0, ThemeManager.palette().border()),
                    new EmptyBorder(6, 16, 8, 16)));
        });
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.BOLD, 12f));
        statusDot.setFont(statusDot.getFont().deriveFont(12f));
        ThemeManager.style(statusLabel, l -> l.setForeground(statusColor.apply(ThemeManager.palette())));
        ThemeManager.style(statusDot, l -> l.setForeground(statusColor.apply(ThemeManager.palette())));
        JPanel left = Ui.clear(new FlowLayout(FlowLayout.LEFT, 6, 0));
        left.add(statusDot);
        left.add(statusLabel);
        JLabel keys = Ui.dim("Drag gates from the palette  •  drag output → input to wire  •  wheel = zoom", 11f);
        bar.add(left, BorderLayout.WEST);
        bar.add(keys, BorderLayout.EAST);
        return bar;
    }

    /**
     * Makes a toolbar button non-focusable (so the board keeps keyboard focus),
     * optionally names it for tests, and wires its action.
     */
    private static void configureButton(JButton button, String name, Runnable action) {
        if (name != null) {
            button.setName(name);
        }
        button.setFocusable(false);
        button.addActionListener(event -> action.run());
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // --------------------------------------------------------------- actions

    /** Rebuilds the board with only the level's fixed gates and a fresh goal table. No-op before a level is opened. */
    private void resetLevel() {
        if (level == null) {
            return;
        }
        canvas.loadState(LevelBoard.startingState(level));
        // Undo must not step back to a previous level's board or bring back other pins.
        canvas.clearHistory();

        goalTable = new LevelGoalTable(level);
        goalHost.removeAll();
        goalHost.add(goalTable, BorderLayout.NORTH);
        goalHost.revalidate();
        goalHost.repaint();

        nextButton.setEnabled(false);
        testButton.setEnabled(true);
        setStatus(ThemePalette::textDim, "Wire the logic gates, then test your circuit.");
        canvas.focusCanvas();
    }

    /**
     * Checks the board against the goal table. On success the mode decides what is
     * recorded and Next is enabled if there is a following level; on failure the
     * first mismatching row is highlighted.
     */
    private void testCircuit() {
        LevelChecker.Result result = LevelChecker.check(circuit, level,
                LevelBoard.inputIds(level), LevelBoard.outputIds(level));
        // The checker drives the inputs and re-simulates the live circuit, so repaint
        // to make sure the board shows its final signal state.
        canvas.repaint();
        if (result.solved()) {
            goalTable.highlightRow(NO_ROW);
            String message = mode.solved(level, circuit.snapshot());
            setStatus(ThemePalette::success, message);
            nextButton.setEnabled(mode.next(level) != null);
        } else {
            goalTable.highlightRow(result.failedRow());
            setStatus(ThemePalette::error, result.message());
        }
    }

    private void setStatus(Function<ThemePalette, Color> color, String text) {
        statusColor = color;
        statusLabel.setForeground(color.apply(ThemeManager.palette()));
        statusDot.setForeground(color.apply(ThemeManager.palette()));
        statusLabel.setText(text);
    }

    private void openNext() {
        Level next = mode.next(level);
        if (next != null) {
            open(next, mode, null);
        }
    }

    /** Opens the settings dialog; edits apply to this board immediately and are reported upward. */
    private void showPreferences() {
        Window owner = SwingUtilities.getWindowAncestor(this);
        new PreferencesDialog(owner, preferences, next -> {
            applyPreferences(next);
            preferencesChanged.accept(next);
        }).setVisible(true);
    }

    /** Opens the schematics browser on the Saved tab; the Online tab depends on the mode. */
    private void showSchematics() {
        Window owner = SwingUtilities.getWindowAncestor(this);
        boolean showOnline = level != null && mode.allowsOnlineSchematics(level);
        new SchematicsDialog(owner, canvas, sessionSupplier, schematicStore,
                SchematicsDialog.SAVED_TAB, showOnline).setVisible(true);
    }
}
