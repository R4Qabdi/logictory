package com.logictory.ui;

import com.logictory.level.Level;
import com.logictory.level.LevelCatalog;
import com.logictory.level.LevelCategory;
import com.logictory.level.ProgressStore;
import com.logictory.ui.freeplay.GatePainter;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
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

/** Campaign level browser: one tab per category, with locked levels until the previous is cleared. */
public final class LocalLevelSelectPanel extends JPanel {
    private static final Color TILE_BG = PastelPalette.CREAM;
    private static final Color SELECTED_BG = PastelPalette.LAVENDER;
    private static final Color AMBER = PastelPalette.PEACH_DARK;
    private static final Color GREEN = PastelPalette.MINT_DARK;
    private static final Color CORAL = PastelPalette.ROSE_DARK;

    private final Runnable onBack;
    private final Consumer<Level> onPlay;
    private final ProgressStore progress;
    private final JTabbedPane tabs = new JTabbedPane();
    private final Map<String, LevelTile> tiles = new HashMap<>();
    private final Map<LevelCategory, List<Level>> levelsByCategory = new EnumMap<>(LevelCategory.class);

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
    private boolean changingTab;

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

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(14, 14));
        header.setOpaque(false);

        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setOpaque(false);
        JButton backButton = new JButton("\u2190  Back");
        backButton.setName("level-select-back");
        backButton.setFocusable(false);
        backButton.addActionListener(event -> onBack.run());
        topBar.add(backButton, BorderLayout.WEST);

        JLabel appName = new JLabel("logictory");
        appName.setName("app-name");
        appName.setForeground(GatePainter.TEXT);
        appName.setFont(appName.getFont().deriveFont(Font.BOLD, 20f));
        topBar.add(appName, BorderLayout.CENTER);

        JLabel campaign = new JLabel("LOCAL CAMPAIGN", SwingConstants.RIGHT);
        campaign.setForeground(AMBER);
        campaign.setFont(campaign.getFont().deriveFont(Font.BOLD, 11f));
        topBar.add(campaign, BorderLayout.EAST);

        JPanel heading = new JPanel(new BorderLayout(4, 4));
        heading.setOpaque(false);
        JLabel title = new JLabel("Choose your next circuit");
        title.setForeground(GatePainter.TEXT);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 26f));
        JLabel subtitle = new JLabel("Thirty levels per category. Clear a level to unlock the next one.");
        subtitle.setForeground(GatePainter.TEXT_DIM);
        subtitle.setFont(subtitle.getFont().deriveFont(Font.PLAIN, 12f));
        heading.add(title, BorderLayout.NORTH);
        heading.add(subtitle, BorderLayout.CENTER);

        header.add(topBar, BorderLayout.NORTH);
        header.add(heading, BorderLayout.CENTER);
        return header;
    }

    private JPanel buildContent() {
        JPanel content = new JPanel(new GridBagLayout());
        content.setOpaque(false);

        GridBagConstraints listConstraints = new GridBagConstraints();
        listConstraints.gridx = 0;
        listConstraints.gridy = 0;
        listConstraints.weightx = 1.6;
        listConstraints.weighty = 1;
        listConstraints.fill = GridBagConstraints.BOTH;
        listConstraints.insets = new Insets(0, 0, 0, 14);
        content.add(buildTabs(), listConstraints);

        GridBagConstraints previewConstraints = new GridBagConstraints();
        previewConstraints.gridx = 1;
        previewConstraints.gridy = 0;
        previewConstraints.weightx = 1;
        previewConstraints.weighty = 1;
        previewConstraints.fill = GridBagConstraints.BOTH;
        previewConstraints.insets = new Insets(0, 14, 0, 0);
        content.add(buildPreview(), previewConstraints);
        return content;
    }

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
            scroll.getVerticalScrollBar().setUnitIncrement(16);
            tabs.addTab(category.displayName(), scroll);
        }
        tabs.addChangeListener(event -> {
            if (!changingTab) {
                selectLevel(defaultLevel(currentCategory()));
            }
        });
        return tabs;
    }

    private JPanel buildCategoryGrid(LevelCategory category) {
        JPanel grid = new JPanel(new GridLayout(0, 3, 8, 8));
        grid.setName("category-grid-" + category.name());
        grid.setOpaque(true);
        grid.setBackground(GatePainter.BG);
        grid.setBorder(new EmptyBorder(10, 10, 10, 10));
        for (Level level : levelsByCategory.get(category)) {
            grid.add(createLevelTile(level));
        }
        return grid;
    }

    private JButton createLevelTile(Level level) {
        JButton button = new JButton();
        button.setName("level-" + level.key());
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setFocusPainted(false);
        button.setOpaque(true);
        button.setBackground(TILE_BG);
        button.setForeground(GatePainter.TEXT);
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 3, 0, 0, accent(level.category())),
                new EmptyBorder(9, 10, 9, 10)));
        button.setLayout(new BorderLayout(10, 0));

        JLabel number = new JLabel(level.displayNumber());
        number.setName("level-number-" + level.key());
        number.setForeground(accent(level.category()));
        number.setFont(number.getFont().deriveFont(Font.BOLD, 12f));

        JLabel name = new JLabel(level.name());
        name.setForeground(GatePainter.TEXT);
        name.setFont(name.getFont().deriveFont(Font.BOLD, 12f));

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

    private JPanel buildPreview() {
        JPanel preview = new JPanel(new BorderLayout(0, 14));
        preview.setName("level-preview");
        preview.setBackground(TILE_BG);
        preview.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 3, 0, 0, AMBER),
                new EmptyBorder(22, 22, 22, 22)));

        JLabel eyebrow = new JLabel("SELECTED LEVEL");
        eyebrow.setForeground(AMBER);
        eyebrow.setFont(eyebrow.getFont().deriveFont(Font.BOLD, 10f));
        preview.add(eyebrow, BorderLayout.NORTH);

        JPanel details = new JPanel(new BorderLayout(0, 12));
        details.setOpaque(false);
        JPanel identity = new JPanel(new BorderLayout(6, 6));
        identity.setOpaque(false);
        previewChapter.setForeground(GatePainter.TEXT_DIM);
        previewChapter.setFont(previewChapter.getFont().deriveFont(Font.BOLD, 11f));
        previewNumber.setForeground(GREEN);
        previewNumber.setFont(previewNumber.getFont().deriveFont(Font.BOLD, 13f));
        previewName.setName("preview-name");
        previewName.setForeground(GatePainter.TEXT);
        previewName.setFont(previewName.getFont().deriveFont(Font.BOLD, 23f));
        identity.add(previewChapter, BorderLayout.NORTH);
        identity.add(previewNumber, BorderLayout.CENTER);
        identity.add(previewName, BorderLayout.SOUTH);
        details.add(identity, BorderLayout.NORTH);

        previewDescription.setName("preview-description");
        previewDescription.setForeground(GatePainter.TEXT_DIM);
        previewDescription.setFont(previewDescription.getFont().deriveFont(Font.PLAIN, 13f));
        previewDescription.setVerticalAlignment(SwingConstants.TOP);

        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setOpaque(false);
        previewMeta.setName("preview-meta");
        previewMeta.setForeground(GatePainter.TEXT_DIM);
        previewMeta.setFont(previewMeta.getFont().deriveFont(Font.BOLD, 11f));
        body.add(previewDescription, BorderLayout.NORTH);
        body.add(previewMeta, BorderLayout.CENTER);
        previewTableHost.setOpaque(false);
        previewTableHost.setName("preview-table-host");
        body.add(previewTableHost, BorderLayout.SOUTH);
        details.add(body, BorderLayout.CENTER);
        preview.add(details, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(0, 8));
        footer.setOpaque(false);
        previewStatus.setName("preview-status");
        previewStatus.setFont(previewStatus.getFont().deriveFont(Font.BOLD, 10f));
        previewLockNote.setName("preview-lock-note");
        previewLockNote.setForeground(GatePainter.TEXT_DIM);
        previewLockNote.setFont(previewLockNote.getFont().deriveFont(Font.PLAIN, 11f));
        playButton.setName("play-level");
        playButton.setFocusable(false);
        playButton.addActionListener(event -> {
            if (selectedLevel != null && progress.isUnlocked(selectedLevel)) {
                onPlay.accept(selectedLevel);
            }
        });
        footer.add(previewStatus, BorderLayout.NORTH);
        footer.add(previewLockNote, BorderLayout.CENTER);
        footer.add(playButton, BorderLayout.SOUTH);
        preview.add(footer, BorderLayout.SOUTH);
        return preview;
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        JLabel count = new JLabel("90 LEVELS  /  03 CATEGORIES");
        count.setForeground(GatePainter.TEXT_DIM);
        count.setFont(count.getFont().deriveFont(Font.BOLD, 10f));
        footer.add(count, BorderLayout.WEST);

        JLabel note = new JLabel("CAMPAIGN PREVIEW", SwingConstants.RIGHT);
        note.setForeground(GatePainter.TEXT_DIM);
        note.setFont(note.getFont().deriveFont(Font.BOLD, 10f));
        footer.add(note, BorderLayout.EAST);
        return footer;
    }

    private void refresh() {
        for (LevelCategory category : LevelCategory.values()) {
            int cleared = progress.completedCount(category);
            tabs.setTitleAt(category.ordinal(), category.displayName() + "  " + cleared + "/30");
            for (Level level : levelsByCategory.get(category)) {
                LevelTile tile = tiles.get(level.key());
                if (tile == null) {
                    continue;
                }
                boolean unlocked = progress.isUnlocked(level);
                boolean completed = progress.isCompleted(level);
                tile.button().setEnabled(unlocked);
                tile.number().setForeground(unlocked ? accent(category) : GatePainter.TEXT_DIM);
                if (completed) {
                    tile.status().setText("CLEARED");
                    tile.status().setForeground(GREEN);
                } else if (unlocked) {
                    tile.status().setText("READY  \u2192");
                    tile.status().setForeground(AMBER);
                } else {
                    tile.status().setText("LOCKED");
                    tile.status().setForeground(CORAL);
                }
            }
        }
    }

    private void selectLevel(Level level) {
        selectedLevel = level;
        boolean unlocked = progress.isUnlocked(level);
        boolean completed = progress.isCompleted(level);

        previewChapter.setText(level.category().displayName().toUpperCase());
        previewNumber.setText("LEVEL " + level.displayNumber());
        previewName.setText(level.name());
        previewDescription.setText("<html><div style='width: 210px'>" + level.description() + "</div></html>");
        previewDescription.setToolTipText(level.description());
        previewMeta.setText(level.inputCount() + (level.inputCount() == 1 ? " INPUT" : " INPUTS")
                + "  /  " + level.outputCount() + (level.outputCount() == 1 ? " OUTPUT" : " OUTPUTS"));
        playButton.setEnabled(unlocked);
        playButton.setText(completed ? "Replay Level" : "Play Level");

        if (completed) {
            previewStatus.setText("CLEARED");
            previewStatus.setForeground(GREEN);
            previewLockNote.setText("Replay this level any time.");
        } else if (unlocked) {
            previewStatus.setText("READY TO PLAY");
            previewStatus.setForeground(AMBER);
            previewLockNote.setText("The goal table is shown once you start.");
        } else {
            previewStatus.setText("LOCKED");
            previewStatus.setForeground(CORAL);
            Level previous = LevelCatalog.level(level.category(), level.number() - 1);
            previewLockNote.setText("Clear Level " + previous.displayNumber() + " to unlock this level.");
        }

        for (LevelTile tile : tiles.values()) {
            tile.button().setBackground(TILE_BG);
        }
        LevelTile selectedTile = tiles.get(level.key());
        if (selectedTile != null) {
            selectedTile.button().setBackground(SELECTED_BG);
        }

        previewTableHost.removeAll();
        previewTableHost.add(new LevelGoalTable(level), BorderLayout.CENTER);
        previewTableHost.revalidate();
        previewTableHost.repaint();
    }

    private Level defaultLevel(LevelCategory category) {
        List<Level> levels = levelsByCategory.get(category);
        for (Level level : levels) {
            if (progress.isUnlocked(level) && !progress.isCompleted(level)) {
                return level;
            }
        }
        return levels.getFirst();
    }

    private LevelCategory currentCategory() {
        int index = tabs.getSelectedIndex();
        return LevelCategory.values()[Math.max(0, Math.min(index, LevelCategory.values().length - 1))];
    }

    private static Color accent(LevelCategory category) {
        return switch (category) {
            case BASIC -> AMBER;
            case COMBINATION -> GREEN;
            case CHALLENGES -> CORAL;
        };
    }

    /** Visible for tests; selecting a tab is done through the tabbed pane. */
    Level selectedLevel() {
        return selectedLevel;
    }

    String selectedLevelName() {
        return selectedLevel == null ? "" : selectedLevel.name();
    }

    void selectCategory(LevelCategory category) {
        changingTab = true;
        try {
            tabs.setSelectedIndex(category.ordinal());
        } finally {
            changingTab = false;
        }
        selectLevel(defaultLevel(category));
    }

    private record LevelTile(JButton button, JLabel number, JLabel status) {
    }
}
