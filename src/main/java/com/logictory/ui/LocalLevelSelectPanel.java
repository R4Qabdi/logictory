package com.logictory.ui;

import com.logictory.level.Level;
import com.logictory.level.LevelCatalog;
import com.logictory.level.LevelCategory;
import com.logictory.level.ProgressStore;
import com.logictory.ui.kit.GradientBackground;
import com.logictory.ui.kit.RoundedCard;
import com.logictory.ui.kit.Ui;
import com.logictory.ui.theme.ThemeManager;
import com.logictory.ui.theme.ThemePalette;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Campaign level browser: one tab per category, with locked levels until the previous is cleared.
 *
 * <p>Layout: header (back button, headline, overall progress chip) on top; a card of
 * category tabs with rounded level tiles on the left and a preview card for the
 * selected level on the right. Clicking a tile only selects it; the preview's Play
 * button starts the level via the {@code onPlay} callback.</p>
 */
public final class LocalLevelSelectPanel extends GradientBackground {
    private static final int TILE_COLUMNS = 3;
    private static final int HALF_COLUMN_GAP = 10;
    /** The tile list gets this much more spare width than the preview card. */
    private static final double TILE_LIST_WEIGHT = 1.6;

    /** A level's progress state, as shown on its tile and in the preview. */
    private enum LevelState {
        CLEARED(Ui.Hue.MINT, "CLEARED  ✓"), READY(Ui.Hue.PEACH, "READY  →"), LOCKED(Ui.Hue.ROSE, "LOCKED");

        final Ui.Hue hue;
        final String label;

        LevelState(Ui.Hue hue, String label) {
            this.hue = hue;
            this.label = label;
        }
    }

    private final Runnable onBack;
    private final Consumer<Level> onPlay;
    private final ProgressStore progress;
    private final JTabbedPane tabs = new JTabbedPane();
    /** Tiles keyed by {@link Level#key()}. */
    private final Map<String, LevelTile> tiles = new HashMap<>();
    private final Map<LevelCategory, List<Level>> levelsByCategory = new EnumMap<>(LevelCategory.class);
    private final Map<LevelCategory, JProgressBar> progressBars = new EnumMap<>(LevelCategory.class);
    private final Map<LevelCategory, JLabel> progressLabels = new EnumMap<>(LevelCategory.class);
    private final Ui.Chip overallChip = Ui.chip("", Ui.Hue.LAVENDER);

    // Preview card contents, updated by selectLevel().
    private final JLabel previewChapter = Ui.eyebrow("");
    private final JLabel previewName = Ui.title("", 24f);
    private final JLabel previewDescription = Ui.dim("", 13f);
    private final JLabel previewMeta = Ui.dim("", 11f);
    private final Ui.Chip previewStatus = Ui.chip("", Ui.Hue.PEACH);
    private final JLabel previewLockNote = Ui.dim("", 12f);
    private final JButton playButton = Ui.primary("▶  Play Level");
    private final JPanel previewTableHost = Ui.clear(new BorderLayout());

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
        super(new BorderLayout(0, 18));
        this.onBack = onBack;
        this.onPlay = onPlay;
        this.progress = progress;
        for (LevelCategory category : LevelCategory.campaign()) {
            levelsByCategory.put(category, LevelCatalog.levels(category));
        }

        setBorder(new EmptyBorder(20, 26, 22, 26));
        add(buildHeader(), BorderLayout.NORTH);
        add(buildContent(), BorderLayout.CENTER);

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
        JPanel header = Ui.clear(new BorderLayout(14, 10));

        JButton backButton = Ui.ghost("←  Menu");
        backButton.setName("level-select-back");
        backButton.setFocusable(false);
        backButton.addActionListener(event -> onBack.run());
        JPanel top = Ui.clear(new BorderLayout());
        top.add(backButton, BorderLayout.WEST);
        top.add(overallChip, BorderLayout.EAST);

        JPanel heading = Ui.clear(new BorderLayout(0, 2));
        heading.add(Ui.eyebrow("Local campaign"), BorderLayout.NORTH);
        heading.add(Ui.title("Choose your next circuit", 28f), BorderLayout.CENTER);
        heading.add(Ui.dim("Thirty levels per chapter. Clear a level to unlock the next one.", 13f),
                BorderLayout.SOUTH);

        header.add(top, BorderLayout.NORTH);
        header.add(heading, BorderLayout.CENTER);
        return header;
    }

    /** Tile tabs and preview side by side; both fill the height, the tiles get more of the width. */
    private JPanel buildContent() {
        JPanel content = Ui.clear(new GridBagLayout());
        RoundedCard tabsCard = new RoundedCard(new BorderLayout());
        tabsCard.padding(10, 10, 10, 10);
        tabsCard.add(buildTabs(), BorderLayout.CENTER);
        content.add(tabsCard, columnConstraints(0, TILE_LIST_WEIGHT, new Insets(0, 0, 0, HALF_COLUMN_GAP)));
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

    /** One tab per campaign category (tab index == position in {@link LevelCategory#campaign()}). */
    private JTabbedPane buildTabs() {
        tabs.setName("category-tabs");
        tabs.setOpaque(false);
        tabs.setFont(tabs.getFont().deriveFont(Font.BOLD, 14f));
        for (LevelCategory category : LevelCategory.campaign()) {
            JPanel page = Ui.clear(new BorderLayout(0, 8));
            page.setBorder(new EmptyBorder(10, 6, 0, 6));
            page.add(buildCategoryProgress(category), BorderLayout.NORTH);

            JScrollPane scroll = Ui.clearScroll(buildCategoryGrid(category));
            scroll.setName("category-scroll-" + category.name());
            scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            page.add(scroll, BorderLayout.CENTER);
            // Placeholder title; refresh() replaces it with the cleared count.
            tabs.addTab(category.displayName(), page);
        }
        // A user tab switch selects that category's next level to play.
        tabs.addChangeListener(event -> {
            if (!changingTab) {
                selectLevel(defaultLevel(currentCategory()));
            }
        });
        return tabs;
    }

    private JPanel buildCategoryProgress(LevelCategory category) {
        JProgressBar bar = new JProgressBar(0, levelsByCategory.get(category).size());
        Ui.Hue hue = hue(category);
        ThemeManager.style(bar, b -> {
            b.setForeground(hue.strong());
            b.setBackground(ThemeManager.palette().surfaceAlt());
        });
        bar.setBorderPainted(false);
        bar.setPreferredSize(new java.awt.Dimension(10, 8));
        JLabel label = Ui.dim("", 11f);
        label.setFont(label.getFont().deriveFont(Font.BOLD));
        progressBars.put(category, bar);
        progressLabels.put(category, label);

        JPanel row = Ui.clear(new BorderLayout(12, 0));
        JPanel barHost = Ui.clear(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        barHost.add(bar, c);
        row.add(barHost, BorderLayout.CENTER);
        row.add(label, BorderLayout.EAST);
        return row;
    }

    private JPanel buildCategoryGrid(LevelCategory category) {
        JPanel grid = Ui.clear(new GridLayout(0, TILE_COLUMNS, 8, 8));
        grid.setName("category-grid-" + category.name());
        grid.setBorder(new EmptyBorder(4, 2, 8, 2));
        for (Level level : levelsByCategory.get(category)) {
            LevelTile tile = new LevelTile(level);
            tile.addActionListener(event -> selectLevel(level));
            tiles.put(level.key(), tile);
            grid.add(tile);
        }
        return grid;
    }

    /** The selected level's preview card: identity, description, goal table, status and Play button. */
    private JPanel buildPreview() {
        RoundedCard preview = new RoundedCard(new BorderLayout(0, 14));
        preview.padding(22, 22, 20, 22);
        preview.setName("level-preview");

        JPanel identity = Ui.clear(new BorderLayout(0, 4));
        previewName.setName("preview-name");
        identity.add(previewChapter, BorderLayout.NORTH);
        identity.add(previewName, BorderLayout.CENTER);

        previewDescription.setName("preview-description");
        previewDescription.setVerticalAlignment(SwingConstants.TOP);
        previewMeta.setName("preview-meta");
        previewMeta.setFont(previewMeta.getFont().deriveFont(Font.BOLD));
        previewTableHost.setName("preview-table-host");

        JPanel body = Ui.clear(new BorderLayout(0, 10));
        JPanel text = Ui.clear(new BorderLayout(0, 6));
        text.add(previewDescription, BorderLayout.NORTH);
        text.add(previewMeta, BorderLayout.CENTER);
        body.add(text, BorderLayout.NORTH);
        JScrollPane tableScroll = Ui.clearScroll(previewTableHost);
        body.add(tableScroll, BorderLayout.CENTER);

        JPanel top = Ui.clear(new BorderLayout(0, 12));
        top.add(identity, BorderLayout.NORTH);
        top.add(body, BorderLayout.CENTER);

        JPanel footer = Ui.clear(new BorderLayout(0, 10));
        previewStatus.setName("preview-status");
        previewLockNote.setName("preview-lock-note");
        JPanel statusRow = Ui.clear(new BorderLayout(10, 0));
        statusRow.add(previewStatus, BorderLayout.WEST);
        statusRow.add(previewLockNote, BorderLayout.CENTER);
        playButton.setName("play-level");
        playButton.setFocusable(false);
        playButton.addActionListener(event -> playSelectedLevel());
        footer.add(statusRow, BorderLayout.NORTH);
        footer.add(playButton, BorderLayout.SOUTH);

        preview.add(top, BorderLayout.CENTER);
        preview.add(footer, BorderLayout.SOUTH);
        return preview;
    }

    // --------------------------------------------------------- state updates

    /** Updates tab titles, progress bars and every tile's state. */
    private void refresh() {
        int totalCleared = 0;
        int total = 0;
        List<LevelCategory> categories = LevelCategory.campaign();
        for (int index = 0; index < categories.size(); index++) {
            LevelCategory category = categories.get(index);
            List<Level> levels = levelsByCategory.get(category);
            int cleared = progress.completedCount(category);
            totalCleared += cleared;
            total += levels.size();
            tabs.setTitleAt(index, category.displayName() + "  " + cleared + "/" + levels.size());
            progressBars.get(category).setValue(cleared);
            progressLabels.get(category).setText(cleared + " of " + levels.size() + " cleared");
            for (Level level : levels) {
                LevelTile tile = tiles.get(level.key());
                if (tile != null) {
                    tile.setState(stateOf(level), progress.isUnlocked(level));
                }
            }
        }
        overallChip.setText("★  " + totalCleared + " / " + total + " cleared");
    }

    /**
     * Makes {@code level} the selected level: fills in the preview card,
     * highlights its tile, and shows its goal table. Locked levels can be
     * selected (and previewed) but not played.
     */
    private void selectLevel(Level level) {
        selectedLevel = level;
        LevelState state = stateOf(level);

        previewChapter.setText((level.category().displayName() + "  ·  Level " + level.displayNumber()).toUpperCase());
        previewName.setText(level.name());
        // HTML with a fixed div width makes long descriptions wrap instead of widening the card.
        previewDescription.setText("<html><div style='width: 230px'>" + level.description() + "</div></html>");
        previewDescription.setToolTipText(level.description());
        previewMeta.setText(plural(level.inputCount(), "INPUT") + "  /  " + plural(level.outputCount(), "OUTPUT"));
        showPreviewStatus(level, state);
        tiles.values().forEach(tile -> tile.setSelected(tile.level == level));

        previewTableHost.removeAll();
        previewTableHost.add(new LevelGoalTable(level), BorderLayout.NORTH);
        previewTableHost.revalidate();
        previewTableHost.repaint();
    }

    /** Formats e.g. "1 INPUT" / "2 INPUTS". */
    private static String plural(int count, String noun) {
        return count + " " + (count == 1 ? noun : noun + "S");
    }

    /** Updates the status chip, explanatory note and Play button for {@code state}. */
    private void showPreviewStatus(Level level, LevelState state) {
        playButton.setEnabled(progress.isUnlocked(level));
        playButton.setText(state == LevelState.CLEARED ? "↻  Replay Level" : "▶  Play Level");
        previewStatus.setText(state.label);
        previewStatus.setHue(state.hue);
        switch (state) {
            case CLEARED -> previewLockNote.setText("Replay this level any time.");
            case READY -> previewLockNote.setText("Wire it up to match every goal row.");
            case LOCKED -> {
                // Levels unlock in order, so a locked level is never the first in its category.
                Level previous = LevelCatalog.level(level.category(), level.number() - 1);
                previewLockNote.setText("Clear Level " + previous.displayNumber() + " to unlock.");
            }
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
        List<LevelCategory> categories = LevelCategory.campaign();
        int index = tabs.getSelectedIndex();
        return categories.get(Math.max(0, Math.min(index, categories.size() - 1)));
    }

    /** Per-category hue for tile badges and progress bars. */
    static Ui.Hue hue(LevelCategory category) {
        return switch (category) {
            case BASIC -> Ui.Hue.PEACH;
            case INTERMEDIATE -> Ui.Hue.LAVENDER;
            case COMBINATION -> Ui.Hue.MINT;
            case CHALLENGES -> Ui.Hue.ROSE;
            case CUSTOM -> Ui.Hue.SKY;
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
            tabs.setSelectedIndex(LevelCategory.campaign().indexOf(category));
        } finally {
            changingTab = false;
        }
        selectLevel(defaultLevel(category));
    }

    // ------------------------------------------------------------ level tile

    /**
     * A rounded, custom-painted level tile: a numbered badge in the category hue, the
     * level name and a status line. Colours are resolved on every paint.
     */
    private static final class LevelTile extends JButton {
        private static final int ARC = 16;
        private static final int BADGE = 30;

        private final Level level;
        private final JLabel name = new JLabel();
        private final JLabel status = new JLabel();
        private LevelState state = LevelState.LOCKED;
        private boolean selected;

        LevelTile(Level level) {
            this.level = level;
            setName("level-" + level.key());
            setFocusPainted(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setLayout(new BorderLayout(0, 2));
            setBorder(new EmptyBorder(9, 14 + BADGE, 9, 10));

            name.setText(level.name());
            name.setFont(name.getFont().deriveFont(Font.BOLD, 12f));
            status.setName("level-status-" + level.key());
            status.setFont(status.getFont().deriveFont(Font.BOLD, 9f));
            add(name, BorderLayout.NORTH);
            add(status, BorderLayout.CENTER);
            setToolTipText(level.name());
        }

        void setState(LevelState state, boolean unlocked) {
            this.state = state;
            setEnabled(unlocked);
            status.setText(state.label);
            repaint();
        }

        @Override
        public void setSelected(boolean selected) {
            this.selected = selected;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            ThemePalette p = ThemeManager.palette();
            Ui.Hue hue = hue(level.category());
            boolean rollover = isEnabled() && getModel().isRollover();

            Color fill = selected ? hue.soft() : rollover ? p.surfaceAlt() : p.surface();
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ARC, ARC);
            g2.setColor(selected ? hue.strong() : rollover ? ThemePalette.mix(p.border(), hue.strong(), 0.5) : p.border());
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ARC, ARC);

            // Number badge.
            int badgeY = (getHeight() - BADGE) / 2;
            g2.setColor(isEnabled() ? (selected ? p.surface() : hue.soft()) : p.surfaceAlt());
            g2.fillOval(8, badgeY, BADGE, BADGE);
            g2.setFont(getFont().deriveFont(Font.BOLD, 12f));
            FontMetrics fm = g2.getFontMetrics();
            String number = isEnabled() ? level.displayNumber() : "—";
            g2.setColor(isEnabled() ? hue.strong() : p.textDim());
            g2.drawString(number, 8 + (BADGE - fm.stringWidth(number)) / 2,
                    badgeY + (BADGE - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();

            name.setForeground(isEnabled() ? p.text() : p.textDim());
            status.setForeground(isEnabled() ? state.hue.strong() : p.textDim());
            super.paintComponent(g);
        }
    }
}
