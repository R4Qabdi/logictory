package com.logictory.ui;

import com.logictory.auth.UserSession;
import com.logictory.game.Circuit;
import com.logictory.game.CircuitState;
import com.logictory.game.GateType;
import com.logictory.level.Level;
import com.logictory.level.LevelCatalog;
import com.logictory.level.LevelCategory;
import com.logictory.level.LevelChecker;
import com.logictory.level.ProgressStore;
import com.logictory.prefs.AppPreferences;
import com.logictory.schematic.SchematicStore;
import com.logictory.ui.freeplay.CircuitCanvas;
import com.logictory.ui.freeplay.GatePainter;
import com.logictory.ui.freeplay.GatePalette;
import com.logictory.ui.freeplay.SchematicsDialog;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Window;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Plays a campaign level on the same circuit board used by freeplay.
 *
 * <p>Layout: header (back, level title, toolbar) on top, gate palette on the
 * left, the board in the center, an objective/goal-table side panel on the
 * right, and a status bar at the bottom. Opening or resetting a level places
 * fixed INPUT and OUTPUT gates on an otherwise empty board; "Test Circuit"
 * checks the player's wiring against the level's truth table.
 */
public final class LevelPlayPanel extends JPanel {
    private static final Color SIDE_BG = PastelPalette.CREAM;
    private static final Color GREEN = PastelPalette.MINT_DARK;
    private static final Color CORAL = PastelPalette.ROSE_DARK;

    /** Gates the player may place in campaign levels (INPUT/OUTPUT are fixed by the level). */
    private static final List<GateType> PLAYABLE_GATES = List.of(
            GateType.NOT, GateType.AND, GateType.OR, GateType.NAND,
            GateType.NOR, GateType.XOR, GateType.XNOR);

    // Board coordinates of the fixed level gates: inputs in a column on the
    // left, outputs in a column on the right, one gate every GATE_SPACING_Y.
    private static final int INPUT_X = 90;
    private static final int FIRST_INPUT_Y = 90;
    private static final int OUTPUT_X = 650;
    private static final int FIRST_OUTPUT_Y = 110;
    private static final int GATE_SPACING_Y = 100;
    /** Gate ids are assigned sequentially from here. */
    private static final int FIRST_GATE_ID = 1;

    /** Unscaled side panel width; scaled by the UI scale preference when the panel is built. */
    private static final int SIDE_PANEL_BASE_WIDTH = 390;
    /** Upper bound for the side panel's minimum width so the board keeps room on small windows. */
    private static final int SIDE_PANEL_MAX_MIN_WIDTH = 300;
    private static final int SCROLL_UNIT = 16;
    /** Passed to {@link LevelGoalTable#highlightRow(int)} to clear highlighting. */
    private static final int NO_ROW = -1;

    private final Circuit circuit = new Circuit();
    private final CircuitCanvas canvas = new CircuitCanvas(circuit);
    private final ProgressStore progress;
    private final Runnable onBack;
    private final Runnable onProgressChanged;
    private final Supplier<UserSession> sessionSupplier;
    private final Consumer<AppPreferences> preferencesChanged;
    private final SchematicStore schematicStore = new SchematicStore();

    private final JLabel titleLabel = new JLabel();
    private final JLabel nameLabel = new JLabel();
    private final JLabel mappingLabel = new JLabel();
    private final JLabel statusLabel = new JLabel(" ");
    /** Holds the current level's {@link LevelGoalTable}; replaced on every reset. */
    private final JPanel goalHost = new JPanel(new BorderLayout());
    private final JButton testButton = new JButton("Test Circuit");
    private final JButton nextButton = new JButton("Next Level");
    private final JButton resetButton = new JButton("Reset");
    private final JButton preferencesButton = new JButton("Preferences");
    private final JButton schematicsButton = new JButton("Schematics");
    private final JButton pasteButton = new JButton("Paste");

    private Level level;
    private AppPreferences preferences;
    /** Gate ids of the level's fixed INPUT/OUTPUT gates, in label order; passed to the checker. */
    private List<Integer> inputIds = List.of();
    private List<Integer> outputIds = List.of();
    private LevelGoalTable goalTable;

    /** Creates a panel with a guest session, default preferences, and preference changes ignored. */
    public LevelPlayPanel(Runnable onBack, ProgressStore progress, Runnable onProgressChanged) {
        this(onBack, progress, onProgressChanged, UserSession::guest,
                AppPreferences.defaults(), ignored -> { });
    }

    /**
     * Creates the level board.
     *
     * @param onBack             returns to the level browser
     * @param progress           where cleared levels are recorded
     * @param onProgressChanged  notified after a level is cleared
     * @param sessionSupplier    current user session (looked up lazily for the schematics dialog)
     * @param preferences        initial board preferences
     * @param preferencesChanged receives preferences edited from this panel's Preferences dialog
     */
    public LevelPlayPanel(Runnable onBack, ProgressStore progress, Runnable onProgressChanged,
                          Supplier<UserSession> sessionSupplier, AppPreferences preferences,
                          Consumer<AppPreferences> preferencesChanged) {
        this.onBack = onBack;
        this.progress = progress;
        this.onProgressChanged = onProgressChanged;
        this.sessionSupplier = sessionSupplier;
        this.preferences = preferences;
        this.preferencesChanged = preferencesChanged;

        setLayout(new BorderLayout());
        setBackground(GatePainter.BG);

        add(buildHeader(), BorderLayout.NORTH);
        add(buildPalette(), BorderLayout.WEST);
        add(canvas, BorderLayout.CENTER);
        add(buildSidePanel(), BorderLayout.EAST);
        add(buildStatusBar(), BorderLayout.SOUTH);

        canvas.setStatusSink(statusLabel::setText);
        canvas.setName("level-canvas");
        canvas.applyPreferences(preferences);
    }

    /** Loads {@code level}: updates the titles and objective, resets the board, and fits the view. */
    public void open(Level level) {
        this.level = level;
        canvas.applyPreferences(preferences);
        titleLabel.setText(level.category().displayName().toUpperCase()
                + "  /  LEVEL " + level.displayNumber());
        nameLabel.setText(level.name());
        // HTML with a fixed div width makes the label wrap instead of growing the side panel.
        mappingLabel.setText("<html><div style='width: 340px'>Inputs top to bottom: <b>"
                + String.join(", ", level.inputLabels())
                + "</b><br>Outputs top to bottom: <b>"
                + String.join(", ", level.outputLabels()) + "</b></div></html>");
        resetLevel();
        canvas.fitView();
    }

    /** Applies preferences pushed from elsewhere in the app (no change callback is fired). */
    public void applyPreferences(AppPreferences next) {
        preferences = next;
        canvas.applyPreferences(next);
    }

    /** Whether the schematics dialog may show its Online tab for levels of {@code category}. */
    static boolean allowsOnlineSchematics(LevelCategory category) {
        return category == LevelCategory.CHALLENGES;
    }

    // ---------------------------------------------------------------- layout

    /** Back button, level title/name, and the toolbar (preferences, schematics, paste, reset). */
    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(14, 0));
        header.setBackground(GatePainter.BG);
        header.setBorder(new EmptyBorder(12, 16, 8, 16));

        JButton back = new JButton("←  Levels");
        configureButton(back, "level-play-back", onBack);

        JPanel titles = new JPanel(new BorderLayout(0, 2));
        titles.setOpaque(false);
        styleLabel(titleLabel, GatePainter.ACCENT, Font.BOLD, 10f);
        styleLabel(nameLabel, GatePainter.TEXT, Font.BOLD, 22f);
        titles.add(titleLabel, BorderLayout.NORTH);
        titles.add(nameLabel, BorderLayout.CENTER);

        configureButton(resetButton, null, this::resetLevel);
        configureButton(preferencesButton, "level-preferences", this::showPreferences);
        configureButton(schematicsButton, "level-schematics", this::showSchematics);
        configureButton(pasteButton, "level-paste", canvas::pasteClipboard);
        pasteButton.setToolTipText("Paste the copied schematic or circuit selection");

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.setOpaque(false);
        actions.add(preferencesButton);
        actions.add(schematicsButton);
        actions.add(pasteButton);
        actions.add(resetButton);

        header.add(back, BorderLayout.WEST);
        header.add(titles, BorderLayout.CENTER);
        header.add(actions, BorderLayout.EAST);
        return header;
    }

    /** Vertically scrolling gate palette that drags gates onto {@link #canvas}. */
    private JScrollPane buildPalette() {
        GatePalette palette = new GatePalette(canvas, PLAYABLE_GATES);
        JScrollPane scroll = new JScrollPane(palette);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(palette.getBackground());
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(SCROLL_UNIT);
        return scroll;
    }

    /** Objective text and goal table, with Test / Next buttons pinned to the bottom. */
    private JPanel buildSidePanel() {
        JPanel side = new JPanel(new BorderLayout(0, 12));
        side.setBackground(SIDE_BG);
        // Sized from the preferences at construction time; only the height is left to the layout.
        int scaledWidth = UiScale.px(SIDE_PANEL_BASE_WIDTH, preferences.uiScalePercent());
        side.setPreferredSize(new Dimension(scaledWidth, 0));
        side.setMinimumSize(new Dimension(Math.min(SIDE_PANEL_MAX_MIN_WIDTH, scaledWidth), 0));
        side.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, GatePainter.BORDER),
                new EmptyBorder(16, 16, 16, 16)));

        JPanel details = new JPanel(new BorderLayout(0, 10));
        details.setOpaque(false);
        JLabel eyebrow = new JLabel("OBJECTIVE");
        styleLabel(eyebrow, GatePainter.ACCENT, Font.BOLD, 11f);
        styleLabel(mappingLabel, GatePainter.TEXT, Font.BOLD, 13f);
        details.add(eyebrow, BorderLayout.NORTH);
        details.add(mappingLabel, BorderLayout.CENTER);

        goalHost.setOpaque(false);
        goalHost.setName("goal-host");

        JPanel body = new JPanel(new BorderLayout(0, 14));
        body.setOpaque(false);
        body.add(details, BorderLayout.NORTH);
        body.add(goalHost, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        configureButton(testButton, "level-test", this::testCircuit);
        configureButton(nextButton, "level-next", this::openNext);
        nextButton.setEnabled(false);
        actions.add(testButton);
        actions.add(nextButton);

        side.add(body, BorderLayout.CENTER);
        side.add(actions, BorderLayout.SOUTH);
        return side;
    }

    /** Live status message on the left, a static controls hint on the right. */
    private JPanel buildStatusBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(GatePainter.BG);
        bar.setBorder(new EmptyBorder(6, 16, 8, 16));
        styleLabel(statusLabel, GatePainter.TEXT_DIM, Font.PLAIN, 11f);
        JLabel keys = new JLabel("Drag gates from the palette  •  drag output → input to wire",
                SwingConstants.RIGHT);
        styleLabel(keys, GatePainter.TEXT_DIM, Font.PLAIN, 11f);
        bar.add(statusLabel, BorderLayout.WEST);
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

    private static void styleLabel(JComponent label, Color color, int fontStyle, float fontSize) {
        label.setForeground(color);
        label.setFont(label.getFont().deriveFont(fontStyle, fontSize));
    }

    // --------------------------------------------------------------- actions

    /** Rebuilds the board with only the level's fixed gates and a fresh goal table. No-op before a level is opened. */
    private void resetLevel() {
        if (level == null) {
            return;
        }
        loadStartingBoard();

        goalTable = new LevelGoalTable(level);
        goalHost.removeAll();
        goalHost.add(goalTable, BorderLayout.NORTH);
        goalHost.revalidate();
        goalHost.repaint();

        nextButton.setEnabled(false);
        testButton.setEnabled(true);
        setStatus(GatePainter.TEXT_DIM, "Wire the logic gates, then test your circuit.");
        canvas.focusCanvas();
    }

    /** Loads a board with one INPUT gate per level input and one OUTPUT gate per level output, unwired. */
    private void loadStartingBoard() {
        List<CircuitState.GateState> gates = new ArrayList<>();
        List<Integer> inputs = new ArrayList<>();
        List<Integer> outputs = new ArrayList<>();
        int id = FIRST_GATE_ID;
        for (int i = 0; i < level.inputCount(); i++) {
            gates.add(new CircuitState.GateState(id, GateType.INPUT,
                    INPUT_X, FIRST_INPUT_Y + i * GATE_SPACING_Y, false));
            inputs.add(id++);
        }
        for (int i = 0; i < level.outputCount(); i++) {
            gates.add(new CircuitState.GateState(id, GateType.OUTPUT,
                    OUTPUT_X, FIRST_OUTPUT_Y + i * GATE_SPACING_Y, false));
            outputs.add(id++);
        }
        inputIds = List.copyOf(inputs);
        outputIds = List.copyOf(outputs);
        // `id` is now the next free gate id for gates the player adds.
        canvas.loadState(new CircuitState(gates, List.of(), id));
    }

    /**
     * Checks the board against the goal table. On success the level is recorded
     * as cleared (a save failure is reported but still counts for this session)
     * and Next is enabled if there is a following level; on failure the first
     * mismatching row is highlighted.
     */
    private void testCircuit() {
        LevelChecker.Result result = LevelChecker.check(circuit, level, inputIds, outputIds);
        // The checker drives the inputs and re-simulates the live circuit, so repaint
        // to make sure the board shows its final signal state.
        canvas.repaint();
        if (result.solved()) {
            goalTable.highlightRow(NO_ROW);
            setStatus(GREEN, "Level cleared! All goal rows match.");
            nextButton.setEnabled(LevelCatalog.next(level) != null);
            try {
                progress.complete(level);
            } catch (IOException e) {
                setStatus(CORAL, "Cleared, but progress could not be saved: " + e.getMessage());
            }
            onProgressChanged.run();
        } else {
            goalTable.highlightRow(result.failedMask());
            setStatus(CORAL, result.message());
        }
    }

    private void setStatus(Color color, String text) {
        statusLabel.setForeground(color);
        statusLabel.setText(text);
    }

    private void openNext() {
        Level next = LevelCatalog.next(level);
        if (next != null) {
            open(next);
        }
    }

    /** Opens the preferences dialog; edits apply to this board immediately and are reported upward. */
    private void showPreferences() {
        Window owner = SwingUtilities.getWindowAncestor(this);
        new PreferencesDialog(owner, preferences, next -> {
            applyPreferences(next);
            preferencesChanged.accept(next);
        }).setVisible(true);
    }

    /** Opens the schematics browser on the Saved tab; the Online tab is only offered for challenge levels. */
    private void showSchematics() {
        Window owner = SwingUtilities.getWindowAncestor(this);
        boolean showOnline = level != null && allowsOnlineSchematics(level.category());
        new SchematicsDialog(owner, canvas, sessionSupplier, schematicStore,
                SchematicsDialog.SAVED_TAB, showOnline).setVisible(true);
    }
}
