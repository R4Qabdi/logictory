package com.logictory.ui;

import com.logictory.level.Level;
import com.logictory.level.LevelCatalog;
import com.logictory.level.LevelCategory;
import com.logictory.level.ProgressStore;
import com.logictory.ui.freeplay.GatePainter;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Campaign level browser: one tab per category, with locked levels until the previous is cleared.
 *
 * <p>Layout: header (back button, app name, headline) on top; the category tabs
 * of level tiles on the left and a preview card for the selected level on the
 * right; a small footer at the bottom. Clicking a tile only selects it; the
 * preview's Play button starts the level via the {@code onPlay} callback.
 */
public final class LocalLevelSelectPanel extends JPanel {
    private static final Color TILE_BG = PastelPalette.CREAM;
    private static final Color SELECTED_BG = PastelPalette.LAVENDER;
    private static final Color AMBER = PastelPalette.PEACH_DARK;
    private static final Color GREEN = PastelPalette.MINT_DARK;
    private static final Color CORAL = PastelPalette.ROSE_DARK;

    private static final int TILE_COLUMNS = 3;
    private static final int SCROLL_UNIT = 16;
    /** Width of the colored stripe on the left edge of tiles and the preview card. */
    private static final int ACCENT_STRIPE_WIDTH = 3;
    /** Gap between the tile list and the preview card, split evenly between both sides. */
    private static final int HALF_COLUMN_GAP = 14;
    /** The tile list gets this much more spare width than the preview card. */
    private static final double TILE_LIST_WEIGHT = 1.6;

    /** A level's progress state, as shown on its tile and in the preview. */
    private enum LevelState {
        CLEARED(GREEN), READY(AMBER), LOCKED(CORAL);

        final Color color;

        LevelState(Color color) {
            this.color = color;
        }
    }

    /** The components of a level tile that change with progress or selection. */
    private record LevelTile(JButton button, JLabel number, JLabel status) {
    }

    private final Runnable onBack;
    private final Consumer<Level> onPlay;
    private final ProgressStore progress;
    private final JTabbedPane tabs = new JTabbedPane();
    /** Tiles keyed by {@link Level#key()}. */
    private final Map<String, LevelTile> tiles = new HashMap<>();
    private final Map<LevelCategory, List<Level>> levelsByCategory = new EnumMap<>(LevelCategory.class);

    // Preview card contents, updated by selectLevel().
    private final JLabel previewChapter = new JLabel();
    private final JLabel previewNumber = new JLabel();
    private final JLabel previewName = new JLabel();
    private final JLabel previewDescription = new JLabel();
    private final JLabel previewMeta = new JLabel();
    private final JLabel previewStatus = new JLabel();
    private final JLabel previewLockNote = new JLabel();
    private final JButton playButton = new JButton("Play Level");
    private final JPanel previewTableHost = new JPanel(new BorderLayout());

    private Level selectedLevel;
    /**
     * True while the tab is being switched programmatically by
     * {@link #selectCategory(LevelCategory)}, so the tab listener doesn't also
     * select a level.
     */
    private boolean changingTab;

    /**
     * @param onBack   returns to the main menu
     * @param onPlay   starts the given (unlocked) level
     * @param progress source of cleared/unlocked state
     */
    public LocalLevelSelectPanel(Runnable onBack, Consumer<Level> onPlay, ProgressStore progress) {
        this.onBack = onBack;
        this.onPlay = onPlay;
        this.progress = progress;
        for (LevelCategory category : LevelCategory.values()) {
            levelsByCategory.put(category, LevelCatalog.levels(category));
        }

        setLayout(new BorderLayout(0, 22));
        setBackground(GatePainter.BG);
        setBorder(new EmptyBorder(22, 30, 24, 30));
        add(buildHeader(), BorderLayout.NORTH);
        add(buildContent(), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        refresh();
        selectLevel(defaultLevel(LevelCategory.BASIC));
    }

    /** Re-reads progress and refreshes every lock state. */
    public void refreshProgress() {
        refresh();
        if (selectedLevel != null) {
            selectLevel(selectedLevel);
        }
    }

    // ---------------------------------------------------------------- layout

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(14, 14));
        header.setOpaque(false);
        header.add(buildTopBar(), BorderLayout.NORTH);
        header.add(buildHeading(), BorderLayout.CENTER);
        return header;
    }

    /** Back button, app name, and the "LOCAL CAMPAIGN" tag. */
    private JPanel buildTopBar() {
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setOpaque(false);
        JButton backButton = new JButton("←  Back");
        backButton.setName("level-select-back");
        backButton.setFocusable(false);
        backButton.addActionListener(event -> onBack.run());
        topBar.add(backButton, BorderLayout.WEST);

        JLabel appName = new JLabel("logictory");
        appName.setName("app-name");
        styleLabel(appName, GatePainter.TEXT, Font.BOLD, 20f);
        topBar.add(appName, BorderLayout.CENTER);

        JLabel campaign = new JLabel("LOCAL CAMPAIGN", SwingConstants.RIGHT);
        styleLabel(campaign, AMBER, Font.BOLD, 11f);
        topBar.add(campaign, BorderLayout.EAST);
        return topBar;
    }

    private JPanel buildHeading() {
        JPanel heading = new JPanel(new BorderLayout(4, 4));
        heading.setOpaque(false);
        JLabel title = new JLabel("Choose your next circuit");
        styleLabel(title, GatePainter.TEXT, Font.BOLD, 26f);
        JLabel subtitle = new JLabel("Thirty levels per category. Clear a level to unlock the next one.");
        styleLabel(subtitle, GatePainter.TEXT_DIM, Font.PLAIN, 12f);
        heading.add(title, BorderLayout.NORTH);
        heading.add(subtitle, BorderLayout.CENTER);
        return heading;
    }

    /** Tile tabs and preview side by side; both fill the height, the tiles get more of the width. */
    private JPanel buildContent() {
        JPanel content = new JPanel(new GridBagLayout());
        content.setOpaque(false);
        content.add(buildTabs(), columnConstraints(0, TILE_LIST_WEIGHT, new Insets(0, 0, 0, HALF_COLUMN_GAP)));
        content.add(buildPreview(), columnConstraints(1, 1, new Insets(0, HALF_COLUMN_GAP, 0, 0)));
        return content;
    }

    private static GridBagConstraints columnConstraints(int gridx, double weightx, Insets insets) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = gridx;
        constraints.gridy = 0;
        constraints.weightx = weightx;
        constraints.weighty = 1;
        constraints.fill = GridBagConstraints.BOTH;
        constraints.insets = insets;
        return constraints;
    }

    /** One tab per category (in enum order, so tab index == ordinal), each a scrolling tile grid. */
    private JTabbedPane buildTabs() {
        tabs.setName("category-tabs");
        tabs.setBackground(GatePainter.BG);
        tabs.setForeground(GatePainter.TEXT);
        tabs.setOpaque(false);
        tabs.setFont(tabs.getFont().deriveFont(Font.BOLD, 14f));
        for (LevelCategory category : LevelCategory.values()) {
            JScrollPane scroll = new JScrollPane(buildCategoryGrid(category));
            scroll.setName("category-scroll-" + category.name());
            scroll.setBorder(null);
            scroll.getViewport().setBackground(GatePainter.BG);
            scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.getVerticalScrollBar().setUnitIncrement(SCROLL_UNIT);
            // Placeholder title; refresh() replaces it with the cleared count.
            tabs.addTab(category.displayName(), scroll);
        }
        // A user tab switch selects that category's next level to play.
        tabs.addChangeListener(event -> {
            if (!changingTab) {
                selectLevel(defaultLevel(currentCategory()));
            }
        });
        return tabs;
    }

    private JPanel buildCategoryGrid(LevelCategory category) {
        JPanel grid = new JPanel(new GridLayout(0, TILE_COLUMNS, 8, 8));
        grid.setName("category-grid-" + category.name());
        grid.setOpaque(true);
        grid.setBackground(GatePainter.BG);
        grid.setBorder(new EmptyBorder(10, 10, 10, 10));
        for (Level level : levelsByCategory.get(category)) {
            grid.add(createLevelTile(level));
        }
        return grid;
    }

    /**
     * Creates a tile button showing the level number, name, and a status line,
     * and registers it in {@link #tiles}. The button acts as a container for its
     * own labels (via a BorderLayout) instead of using a single text string.
     */
    private JButton createLevelTile(Level level) {
        JButton button = new JButton();
        button.setName("level-" + level.key());
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setFocusPainted(false);
        button.setOpaque(true);
        button.setBackground(TILE_BG);
        button.setForeground(GatePainter.TEXT);
        button.setBorder(accentBorder(accent(level.category()), new EmptyBorder(9, 10, 9, 10)));
        button.setLayout(new BorderLayout(10, 0));

        JLabel number = new JLabel(level.displayNumber());
        number.setName("level-number-" + level.key());
        styleLabel(number, accent(level.category()), Font.BOLD, 12f);

        JLabel name = new JLabel(level.name());
        styleLabel(name, GatePainter.TEXT, Font.BOLD, 12f);

        // Text and color are set by refresh().
        JLabel status = new JLabel();
        status.setName("level-status-" + level.key());
        status.setFont(status.getFont().deriveFont(Font.BOLD, 9f));

        JPanel text = new JPanel(new BorderLayout(0, 3));
        text.setOpaque(false);
        text.add(name, BorderLayout.NORTH);
        text.add(status, BorderLayout.CENTER);

        button.add(number, BorderLayout.WEST);
        button.add(text, BorderLayout.CENTER);
        button.addActionListener(event -> selectLevel(level));

        tiles.put(level.key(), new LevelTile(button, number, status));
        return button;
    }

    /** The selected level's preview card: identity, description, goal table, status and Play button. */
    private JPanel buildPreview() {
        JPanel preview = new JPanel(new BorderLayout(0, 14));
        preview.setName("level-preview");
        preview.setBackground(TILE_BG);
        preview.setBorder(accentBorder(AMBER, new EmptyBorder(22, 22, 22, 22)));

        JLabel eyebrow = new JLabel("SELECTED LEVEL");
        styleLabel(eyebrow, AMBER, Font.BOLD, 10f);
        preview.add(eyebrow, BorderLayout.NORTH);

        JPanel details = new JPanel(new BorderLayout(0, 12));
        details.setOpaque(false);
        details.add(buildPreviewIdentity(), BorderLayout.NORTH);
        details.add(buildPreviewBody(), BorderLayout.CENTER);
        preview.add(details, BorderLayout.CENTER);
        preview.add(buildPreviewFooter(), BorderLayout.SOUTH);
        return preview;
    }

    /** Category, level number and name. */
    private JPanel buildPreviewIdentity() {
        JPanel identity = new JPanel(new BorderLayout(6, 6));
        identity.setOpaque(false);
        styleLabel(previewChapter, GatePainter.TEXT_DIM, Font.BOLD, 11f);
        styleLabel(previewNumber, GREEN, Font.BOLD, 13f);
        previewName.setName("preview-name");
        styleLabel(previewName, GatePainter.TEXT, Font.BOLD, 23f);
        identity.add(previewChapter, BorderLayout.NORTH);
        identity.add(previewNumber, BorderLayout.CENTER);
        identity.add(previewName, BorderLayout.SOUTH);
        return identity;
    }

    /** Description, input/output counts, and the goal table. */
    private JPanel buildPreviewBody() {
        previewDescription.setName("preview-description");
        styleLabel(previewDescription, GatePainter.TEXT_DIM, Font.PLAIN, 13f);
        previewDescription.setVerticalAlignment(SwingConstants.TOP);

        previewMeta.setName("preview-meta");
        styleLabel(previewMeta, GatePainter.TEXT_DIM, Font.BOLD, 11f);

        previewTableHost.setOpaque(false);
        previewTableHost.setName("preview-table-host");

        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setOpaque(false);
        body.add(previewDescription, BorderLayout.NORTH);
        body.add(previewMeta, BorderLayout.CENTER);
        body.add(previewTableHost, BorderLayout.SOUTH);
        return body;
    }

    /** Status tag, lock/replay note, and the Play button. */
    private JPanel buildPreviewFooter() {
        JPanel footer = new JPanel(new BorderLayout(0, 8));
        footer.setOpaque(false);
        previewStatus.setName("preview-status");
        previewStatus.setFont(previewStatus.getFont().deriveFont(Font.BOLD, 10f));
        previewLockNote.setName("preview-lock-note");
        styleLabel(previewLockNote, GatePainter.TEXT_DIM, Font.PLAIN, 11f);
        playButton.setName("play-level");
        playButton.setFocusable(false);
        playButton.addActionListener(event -> playSelectedLevel());
        footer.add(previewStatus, BorderLayout.NORTH);
        footer.add(previewLockNote, BorderLayout.CENTER);
        footer.add(playButton, BorderLayout.SOUTH);
        return footer;
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        JLabel count = new JLabel("90 LEVELS  /  03 CATEGORIES");
        styleLabel(count, GatePainter.TEXT_DIM, Font.BOLD, 10f);
        footer.add(count, BorderLayout.WEST);

        JLabel note = new JLabel("CAMPAIGN PREVIEW", SwingConstants.RIGHT);
        styleLabel(note, GatePainter.TEXT_DIM, Font.BOLD, 10f);
        footer.add(note, BorderLayout.EAST);
        return footer;
    }

    /** A colored stripe on the left edge, outside the given padding. */
    private static Border accentBorder(Color stripe, EmptyBorder padding) {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, ACCENT_STRIPE_WIDTH, 0, 0, stripe), padding);
    }

    private static void styleLabel(JComponent label, Color color, int fontStyle, float fontSize) {
        label.setForeground(color);
        label.setFont(label.getFont().deriveFont(fontStyle, fontSize));
    }

    // --------------------------------------------------------- state updates

    /** Updates tab titles with cleared counts and every tile's enabled state, number color and status. */
    private void refresh() {
        for (LevelCategory category : LevelCategory.values()) {
            List<Level> levels = levelsByCategory.get(category);
            int cleared = progress.completedCount(category);
            tabs.setTitleAt(category.ordinal(), category.displayName() + "  " + cleared + "/" + levels.size());
            for (Level level : levels) {
                LevelTile tile = tiles.get(level.key());
                if (tile != null) {
                    refreshTile(tile, level);
                }
            }
        }
    }

    private void refreshTile(LevelTile tile, Level level) {
        LevelState state = stateOf(level);
        // Uses the raw unlock flag rather than the state: a cleared level is
        // still disabled if its predecessor isn't cleared (e.g. edited progress).
        boolean unlocked = progress.isUnlocked(level);
        tile.button().setEnabled(unlocked);
        tile.number().setForeground(unlocked ? accent(level.category()) : GatePainter.TEXT_DIM);
        tile.status().setText(switch (state) {
            case CLEARED -> "CLEARED";
            case READY -> "READY  →";
            case LOCKED -> "LOCKED";
        });
        tile.status().setForeground(state.color);
    }

    /**
     * Makes {@code level} the selected level: fills in the preview card,
     * highlights its tile, and shows its goal table. Locked levels can be
     * selected (and previewed) but not played.
     */
    private void selectLevel(Level level) {
        selectedLevel = level;
        LevelState state = stateOf(level);

        showPreviewDetails(level);
        showPreviewStatus(level, state);
        highlightTile(level);

        previewTableHost.removeAll();
        previewTableHost.add(new LevelGoalTable(level), BorderLayout.CENTER);
        previewTableHost.revalidate();
        previewTableHost.repaint();
    }

    private void showPreviewDetails(Level level) {
        previewChapter.setText(level.category().displayName().toUpperCase());
        previewNumber.setText("LEVEL " + level.displayNumber());
        previewName.setText(level.name());
        // HTML with a fixed div width makes long descriptions wrap instead of widening the card.
        previewDescription.setText("<html><div style='width: 210px'>" + level.description() + "</div></html>");
        previewDescription.setToolTipText(level.description());
        previewMeta.setText(plural(level.inputCount(), "INPUT") + "  /  " + plural(level.outputCount(), "OUTPUT"));
    }

    /** Formats e.g. "1 INPUT" / "2 INPUTS". */
    private static String plural(int count, String noun) {
        return count + " " + (count == 1 ? noun : noun + "S");
    }

    /** Updates the status tag, explanatory note and Play button for {@code state}. */
    private void showPreviewStatus(Level level, LevelState state) {
        playButton.setEnabled(progress.isUnlocked(level));
        playButton.setText(state == LevelState.CLEARED ? "Replay Level" : "Play Level");
        previewStatus.setForeground(state.color);
        switch (state) {
            case CLEARED -> {
                previewStatus.setText("CLEARED");
                previewLockNote.setText("Replay this level any time.");
            }
            case READY -> {
                previewStatus.setText("READY TO PLAY");
                previewLockNote.setText("The goal table is shown once you start.");
            }
            case LOCKED -> {
                previewStatus.setText("LOCKED");
                // Levels unlock in order, so a locked level is never the first in its category.
                Level previous = LevelCatalog.level(level.category(), level.number() - 1);
                previewLockNote.setText("Clear Level " + previous.displayNumber() + " to unlock this level.");
            }
        }
    }

    /** Gives the tile for {@code level} the selection background and resets all others. */
    private void highlightTile(Level level) {
        for (LevelTile tile : tiles.values()) {
            tile.button().setBackground(TILE_BG);
        }
        LevelTile selectedTile = tiles.get(level.key());
        if (selectedTile != null) {
            selectedTile.button().setBackground(SELECTED_BG);
        }
    }

    private void playSelectedLevel() {
        if (selectedLevel != null && progress.isUnlocked(selectedLevel)) {
            onPlay.accept(selectedLevel);
        }
    }

    /** Completion takes precedence over unlock state. */
    private LevelState stateOf(Level level) {
        if (progress.isCompleted(level)) {
            return LevelState.CLEARED;
        }
        return progress.isUnlocked(level) ? LevelState.READY : LevelState.LOCKED;
    }

    /** The first unlocked level not yet cleared in {@code category}, or its first level if all are cleared. */
    private Level defaultLevel(LevelCategory category) {
        List<Level> levels = levelsByCategory.get(category);
        for (Level level : levels) {
            if (progress.isUnlocked(level) && !progress.isCompleted(level)) {
                return level;
            }
        }
        return levels.getFirst();
    }

    /** Category of the selected tab, clamped in case the pane reports no selection (-1). */
    private LevelCategory currentCategory() {
        LevelCategory[] categories = LevelCategory.values();
        int index = tabs.getSelectedIndex();
        return categories[Math.max(0, Math.min(index, categories.length - 1))];
    }

    /** Per-category accent color for tile stripes and numbers. */
    private static Color accent(LevelCategory category) {
        return switch (category) {
            case BASIC -> AMBER;
            case COMBINATION -> GREEN;
            case CHALLENGES -> CORAL;
        };
    }

    // ------------------------------------------------------- test accessors

    /** Visible for tests; selecting a tab is done through the tabbed pane. */
    Level selectedLevel() {
        return selectedLevel;
    }

    /** Visible for tests: the selected level's name, or "" if none. */
    String selectedLevelName() {
        return selectedLevel == null ? "" : selectedLevel.name();
    }

    /**
     * Visible for tests: switches to {@code category}'s tab and selects its
     * default level, exactly once (the tab listener is suppressed meanwhile).
     */
    void selectCategory(LevelCategory category) {
        changingTab = true;
        try {
            tabs.setSelectedIndex(category.ordinal());
        } finally {
            changingTab = false;
        }
        selectLevel(defaultLevel(category));
    }
}
