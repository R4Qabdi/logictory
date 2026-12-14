package com.logictory.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.logictory.auth.UserSession;
import com.logictory.level.Level;
import com.logictory.level.LevelStoreException;
import com.logictory.level.OnlineLevelStore;
import com.logictory.level.OnlineLevelSummary;
import com.logictory.ui.kit.GradientBackground;
import com.logictory.ui.kit.RoundedCard;
import com.logictory.ui.kit.Ui;
import com.logictory.ui.theme.ThemeManager;
import com.logictory.ui.theme.ThemePalette;

import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Community level browser: search, a list of uploaded levels, and a preview card with
 * the goal table and a Play button. Anyone can browse and play; authors can delete
 * their own uploads.
 */
public final class OnlineLevelsPanel extends GradientBackground {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy");
    private static final int SEARCH_DELAY_MS = 300;

    private final Runnable onBack;
    private final Supplier<UserSession> sessionSupplier;
    private final Consumer<Level> onPlay;
    private final OnlineLevelStore store;

    private final JTextField searchField = new JTextField(18);
    private final DefaultListModel<OnlineLevelSummary> model = new DefaultListModel<>();
    private final JList<OnlineLevelSummary> list = new JList<>(model);
    private final JLabel statusLabel = Ui.dim(" ", 12f);
    private final JLabel previewEyebrow = Ui.eyebrow("");
    private final JLabel previewName = Ui.title("", 22f);
    private final Ui.Chip authorChip = Ui.chip("", Ui.Hue.SKY);
    private final JLabel previewDescription = Ui.dim("", 13f);
    private final JPanel previewTableHost = Ui.clear(new BorderLayout());
    private final JButton playButton = Ui.primary("▶  Play Level");
    private final JButton deleteButton = Ui.danger("Delete");
    private final JPanel previewBody = Ui.clear(new BorderLayout(0, 12));
    private final JLabel emptyPreview = Ui.dim("Select a level to preview it.", 13f);
    private final Timer searchTimer;
    private int request;

    public OnlineLevelsPanel(Runnable onBack, Supplier<UserSession> sessionSupplier, Consumer<Level> onPlay) {
        this(onBack, sessionSupplier, onPlay, new OnlineLevelStore());
    }

    OnlineLevelsPanel(Runnable onBack, Supplier<UserSession> sessionSupplier, Consumer<Level> onPlay,
                      OnlineLevelStore store) {
        super(new BorderLayout(0, 16));
        this.onBack = onBack;
        this.sessionSupplier = sessionSupplier;
        this.onPlay = onPlay;
        this.store = store;
        searchTimer = new Timer(SEARCH_DELAY_MS, e -> refresh());
        searchTimer.setRepeats(false);

        setBorder(new EmptyBorder(20, 26, 22, 26));
        add(buildHeader(), BorderLayout.NORTH);
        add(buildContent(), BorderLayout.CENTER);
        showPreview(null);
    }

    // ---------------------------------------------------------------- layout

    private JPanel buildHeader() {
        JPanel header = Ui.clear(new BorderLayout(12, 8));
        JButton back = Ui.ghost("←  Menu");
        back.setName("online-levels-back");
        back.setFocusable(false);
        back.addActionListener(e -> onBack.run());
        JPanel top = Ui.clear(new BorderLayout());
        top.add(back, BorderLayout.WEST);

        JPanel heading = Ui.clear(new BorderLayout(0, 2));
        heading.add(Ui.eyebrow("Community"), BorderLayout.NORTH);
        heading.add(Ui.title("Online Levels", 28f), BorderLayout.CENTER);
        heading.add(Ui.dim("Every level here was solved by its author before upload.", 13f), BorderLayout.SOUTH);

        JPanel search = Ui.clear(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        searchField.setName("online-levels-search");
        searchField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Search levels or authors");
        searchField.putClientProperty(FlatClientProperties.STYLE, "arc: 999; margin: 6,12,6,12");
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                searchTimer.restart();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                searchTimer.restart();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                searchTimer.restart();
            }
        });
        JButton refresh = Ui.ghost("↻  Refresh");
        refresh.setFocusable(false);
        refresh.addActionListener(e -> refresh());
        search.add(searchField);
        search.add(refresh);

        JPanel bottom = Ui.clear(new BorderLayout());
        bottom.add(heading, BorderLayout.WEST);
        bottom.add(search, BorderLayout.EAST);

        header.add(top, BorderLayout.NORTH);
        header.add(bottom, BorderLayout.CENTER);
        return header;
    }

    private JPanel buildContent() {
        JPanel content = Ui.clear(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = 0;
        c.fill = GridBagConstraints.BOTH;
        c.weighty = 1;

        RoundedCard listCard = new RoundedCard(new BorderLayout(0, 8));
        listCard.padding(14, 14, 12, 14);
        list.setName("online-levels-list");
        list.setOpaque(false);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new LevelCellRenderer());
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showPreview(list.getSelectedValue());
            }
        });
        list.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2 && list.getSelectedValue() != null) {
                    onPlay.accept(list.getSelectedValue().level());
                }
            }
        });
        JScrollPane scroll = Ui.clearScroll(list);
        listCard.add(statusLabel, BorderLayout.NORTH);
        listCard.add(scroll, BorderLayout.CENTER);

        c.gridx = 0;
        c.weightx = 1.3;
        c.insets = new Insets(0, 0, 0, 10);
        content.add(listCard, c);

        c.gridx = 1;
        c.weightx = 1;
        c.insets = new Insets(0, 10, 0, 0);
        content.add(buildPreviewCard(), c);
        return content;
    }

    private RoundedCard buildPreviewCard() {
        RoundedCard card = new RoundedCard(new BorderLayout(0, 12));
        card.padding(20, 20, 18, 20);
        card.setName("online-level-preview");

        JPanel identity = Ui.clear(new BorderLayout(0, 6));
        identity.add(previewEyebrow, BorderLayout.NORTH);
        identity.add(previewName, BorderLayout.CENTER);
        JPanel chipRow = Ui.clear(new FlowLayout(FlowLayout.LEFT, 0, 0));
        chipRow.add(authorChip);
        identity.add(chipRow, BorderLayout.SOUTH);

        previewDescription.setVerticalAlignment(SwingConstants.TOP);
        JPanel text = Ui.clear(new BorderLayout(0, 10));
        text.add(identity, BorderLayout.NORTH);
        text.add(previewDescription, BorderLayout.CENTER);

        previewBody.add(text, BorderLayout.NORTH);
        previewBody.add(Ui.clearScroll(previewTableHost), BorderLayout.CENTER);

        playButton.setName("online-play");
        playButton.setFocusable(false);
        playButton.addActionListener(e -> {
            OnlineLevelSummary selected = list.getSelectedValue();
            if (selected != null) {
                onPlay.accept(selected.level());
            }
        });
        deleteButton.setName("online-delete");
        deleteButton.setFocusable(false);
        deleteButton.addActionListener(e -> deleteSelected());
        JPanel actions = Ui.clear(new BorderLayout(8, 0));
        actions.add(deleteButton, BorderLayout.WEST);
        actions.add(playButton, BorderLayout.CENTER);

        emptyPreview.setHorizontalAlignment(SwingConstants.CENTER);
        card.add(previewBody, BorderLayout.CENTER);
        card.add(actions, BorderLayout.SOUTH);
        return card;
    }

    // ---------------------------------------------------------------- behaviour

    /** Reloads the list from the database in the background. */
    public void refresh() {
        int current = ++request;
        String query = searchField.getText();
        statusLabel.setText("Loading levels...");
        Ui.foreground(statusLabel, ThemePalette::textDim);
        new SwingWorker<List<OnlineLevelSummary>, Void>() {
            @Override
            protected List<OnlineLevelSummary> doInBackground() throws LevelStoreException {
                return store.list(query);
            }

            @Override
            protected void done() {
                if (current != request) {
                    return;
                }
                try {
                    showLevels(get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    model.clear();
                    showPreview(null);
                    statusLabel.setText(e.getCause() == null ? "Could not load levels." : e.getCause().getMessage());
                    Ui.foreground(statusLabel, ThemePalette::error);
                }
            }
        }.execute();
    }

    private void showLevels(List<OnlineLevelSummary> levels) {
        OnlineLevelSummary previous = list.getSelectedValue();
        model.clear();
        levels.forEach(model::addElement);
        statusLabel.setText(levels.isEmpty()
                ? (searchField.getText().isBlank() ? "No levels yet. Build one in the Level Editor!" : "No matches.")
                : levels.size() + (levels.size() == 1 ? " level" : " levels"));
        int index = 0;
        if (previous != null) {
            for (int i = 0; i < levels.size(); i++) {
                if (levels.get(i).id() == previous.id()) {
                    index = i;
                }
            }
        }
        if (!levels.isEmpty()) {
            list.setSelectedIndex(index);
            list.ensureIndexIsVisible(index);
        } else {
            showPreview(null);
        }
    }

    private void showPreview(OnlineLevelSummary summary) {
        previewTableHost.removeAll();
        if (summary == null) {
            previewEyebrow.setText("PREVIEW");
            previewName.setText("No level selected");
            authorChip.setVisible(false);
            previewDescription.setText(" ");
            previewTableHost.add(emptyPreview, BorderLayout.NORTH);
            playButton.setEnabled(false);
            deleteButton.setVisible(false);
        } else {
            Level level = summary.level();
            previewEyebrow.setText((level.inputCount() + " in  ·  " + level.outputCount() + " out  ·  "
                    + level.rowCount() + " rows").toUpperCase());
            previewName.setText(level.name());
            authorChip.setVisible(true);
            authorChip.setText("by " + summary.author()
                    + (summary.createdAt() == null ? "" : "  ·  " + DATE.format(summary.createdAt())));
            String description = level.description().isBlank() ? "Match every row of the goal table."
                    : level.description();
            previewDescription.setText("<html><div style='width: 260px'>" + description
                    .replace("&", "&amp;").replace("<", "&lt;") + "</div></html>");
            previewTableHost.add(new LevelGoalTable(level), BorderLayout.NORTH);
            playButton.setEnabled(true);
            UserSession session = sessionSupplier.get();
            deleteButton.setVisible(!session.isGuest()
                    && Objects.equals(session.getUserId(), summary.authorId()));
        }
        previewTableHost.revalidate();
        previewTableHost.repaint();
    }

    private void deleteSelected() {
        OnlineLevelSummary selected = list.getSelectedValue();
        if (selected == null) {
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this,
                "Delete \"" + selected.level().name() + "\" from Online Levels?", "Delete Level",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        UserSession session = sessionSupplier.get();
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws LevelStoreException {
                store.delete(session, selected);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    refresh();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    JOptionPane.showMessageDialog(OnlineLevelsPanel.this,
                            e.getCause() == null ? "Could not delete." : e.getCause().getMessage(),
                            "Delete Level", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    /** Renders a level as a rounded row: name, author and size. */
    private static final class LevelCellRenderer extends JPanel implements ListCellRenderer<OnlineLevelSummary> {
        private final JLabel name = new JLabel();
        private final JLabel meta = new JLabel();
        private final JLabel size = new JLabel();
        private boolean selected;

        LevelCellRenderer() {
            super(new BorderLayout(10, 2));
            setOpaque(false);
            setBorder(new EmptyBorder(10, 14, 10, 14));
            name.setFont(name.getFont().deriveFont(Font.BOLD, 14f));
            meta.setFont(meta.getFont().deriveFont(Font.PLAIN, 12f));
            size.setFont(size.getFont().deriveFont(Font.BOLD, 11f));
            JPanel text = Ui.clear(new BorderLayout(0, 2));
            text.add(name, BorderLayout.NORTH);
            text.add(meta, BorderLayout.CENTER);
            add(text, BorderLayout.CENTER);
            add(size, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends OnlineLevelSummary> list,
                                                      OnlineLevelSummary value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            ThemePalette p = ThemeManager.palette();
            Level level = value.level();
            selected = isSelected;
            name.setText(level.name());
            name.setForeground(p.text());
            meta.setText("by " + value.author());
            meta.setForeground(p.textDim());
            size.setText(level.inputCount() + " → " + level.outputCount() + "  ·  " + level.rowCount() + " rows");
            size.setForeground(isSelected ? p.lavenderStrong() : p.skyStrong());
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            ThemePalette p = ThemeManager.palette();
            g2.setColor(selected ? p.lavender() : p.surfaceAlt());
            g2.fillRoundRect(2, 3, getWidth() - 5, getHeight() - 7, 16, 16);
            if (selected) {
                g2.setColor(p.lavenderStrong());
                g2.drawRoundRect(2, 3, getWidth() - 5, getHeight() - 7, 16, 16);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
