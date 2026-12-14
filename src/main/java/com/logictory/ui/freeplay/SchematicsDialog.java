package com.logictory.ui.freeplay;

import com.logictory.auth.UserSession;
import com.logictory.game.CircuitState;
import com.logictory.schematic.SchematicException;
import com.logictory.schematic.SchematicStore;
import com.logictory.schematic.SchematicSummary;

import com.logictory.ui.kit.RoundedCard;
import com.logictory.ui.kit.Ui;
import com.logictory.ui.theme.ThemeManager;
import com.logictory.ui.theme.ThemePalette;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Window;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Browse, search, and copy saved and community schematics to the clipboard.
 * Saving a schematic requires a gate selection on the board.
 *
 * <p>All database/file access runs on worker threads; the dialog stays responsive
 * even when MySQL is slow or offline.</p>
 *
 * <h2>Data flow</h2>
 * <ul>
 *   <li>Each tab keeps the full list it last loaded ({@link #savedAll} / {@link #onlineAll});
 *       the visible list models are rebuilt from those by {@link #applyFilter()} whenever the
 *       search text or the loaded data changes.</li>
 *   <li>Loads are tagged with a request counter. A load that finishes after a newer one was
 *       started is discarded, so rapid refreshes can't leave stale data on screen.</li>
 *   <li>If loading the account's saved schematics fails (e.g. database offline), the dialog
 *       falls back to locally stored schematics and shows the failure as a warning.</li>
 *   <li>"Copy to Clipboard" loads the full schematic and hands it to the canvas' internal
 *       clipboard, ready to paste on the board.</li>
 * </ul>
 */
public final class SchematicsDialog extends JDialog {
    /** Tab index of the user's saved schematics. */
    public static final int SAVED_TAB = 0;
    /** Tab index of published (community) schematics. */
    public static final int ONLINE_TAB = 1;

    private static final int PREFERRED_WIDTH = 760;
    private static final int PREFERRED_HEIGHT = 520;
    private static final int MINIMUM_WIDTH = 620;
    private static final int MINIMUM_HEIGHT = 420;
    private static final float SMALL_FONT_SIZE = 11f;

    private final CircuitCanvas canvas;
    private final Supplier<UserSession> sessionSupplier;
    private final SchematicStore store;
    /** False in contexts (levels) where the Online tab and publishing are hidden. */
    private final boolean showOnline;

    private final JTextField searchField = new JTextField(20);
    private final DefaultListModel<SchematicSummary> savedModel = new DefaultListModel<>();
    private final DefaultListModel<SchematicSummary> onlineModel = new DefaultListModel<>();
    private final JList<SchematicSummary> savedList = new JList<>(savedModel);
    private final JList<SchematicSummary> onlineList = new JList<>(onlineModel);
    private final JLabel savedStatus = new JLabel(" ");
    private final JLabel onlineStatus = new JLabel(" ");
    private final JTabbedPane tabs = new JTabbedPane();

    private final JButton savedCopy = Ui.primary("Copy to Clipboard");
    private final JButton savedPublish = Ui.secondary("Publish Online");
    private final JButton savedDelete = Ui.danger("Delete");
    private final JButton onlineCopy = Ui.primary("Copy to Clipboard");

    /** Unfiltered results of the latest completed load, per tab. */
    private List<SchematicSummary> savedAll = List.of();
    private List<SchematicSummary> onlineAll = List.of();

    /** Incremented per load; only the newest load's result is applied. */
    private int savedRequest;
    private int onlineRequest;
    /** Name to select once the next saved-list refresh completes (after a save). */
    private String pendingSelection;

    /** Opens on the Saved tab with the Online tab available. */
    public SchematicsDialog(Window owner, CircuitCanvas canvas,
                            Supplier<UserSession> sessionSupplier, SchematicStore store) {
        this(owner, canvas, sessionSupplier, store, SAVED_TAB);
    }

    /** Opens on {@code initialTab} with the Online tab available. */
    public SchematicsDialog(Window owner, CircuitCanvas canvas,
                            Supplier<UserSession> sessionSupplier, SchematicStore store,
                            int initialTab) {
        this(owner, canvas, sessionSupplier, store, initialTab, true);
    }

    /**
     * Builds the dialog and immediately starts loading its lists in the background.
     *
     * @param canvas          board whose selection is saved and whose clipboard receives copies
     * @param sessionSupplier current user, queried for each operation
     * @param initialTab      {@link #SAVED_TAB} or {@link #ONLINE_TAB}
     * @param showOnline      whether to offer the Online tab and publishing
     */
    public SchematicsDialog(Window owner, CircuitCanvas canvas,
                            Supplier<UserSession> sessionSupplier, SchematicStore store,
                            int initialTab, boolean showOnline) {
        super(owner, "Schematics", ModalityType.APPLICATION_MODAL);
        this.canvas = canvas;
        this.sessionSupplier = sessionSupplier;
        this.store = store;
        this.showOnline = showOnline;

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setContentPane(buildContent());
        setPreferredSize(new Dimension(PREFERRED_WIDTH, PREFERRED_HEIGHT));
        setMinimumSize(new Dimension(MINIMUM_WIDTH, MINIMUM_HEIGHT));
        pack();
        setLocationRelativeTo(owner);
        if (showOnline && initialTab == ONLINE_TAB) {
            tabs.setSelectedIndex(ONLINE_TAB);
        }

        refreshSaved();
        if (showOnline) {
            refreshOnline(false);
        }
        SwingUtilities.invokeLater(searchField::requestFocusInWindow);
    }

    /**
     * Same as {@link #SchematicsDialog(Window, CircuitCanvas, Supplier, SchematicStore, int, boolean)};
     * {@code uiScalePercent} is currently ignored (scaling is applied globally).
     */
    public SchematicsDialog(Window owner, CircuitCanvas canvas,
                            Supplier<UserSession> sessionSupplier, SchematicStore store,
                            int initialTab, boolean showOnline, int uiScalePercent) {
        this(owner, canvas, sessionSupplier, store, initialTab, showOnline);
    }

    // ---------------------------------------------------------------- layout

    private JPanel buildContent() {
        JPanel root = Ui.background(new JPanel(new BorderLayout(12, 12)), ThemePalette::background);
        root.setBorder(BorderFactory.createEmptyBorder(18, 20, 16, 20));
        root.add(buildHeader(), BorderLayout.NORTH);

        configureList(savedList);
        configureList(onlineList);
        styleStatus(savedStatus);
        styleStatus(onlineStatus);

        tabs.addTab("Saved", buildSavedTab());
        if (showOnline) {
            tabs.addTab("Online", buildOnlineTab());
        } else {
            savedPublish.setVisible(false);
        }
        RoundedCard tabsCard = new RoundedCard(new BorderLayout());
        tabsCard.padding(8, 10, 10, 10);
        tabsCard.add(tabs, BorderLayout.CENTER);
        root.add(tabsCard, BorderLayout.CENTER);

        JButton close = Ui.secondary("Close");
        close.addActionListener(e -> dispose());
        root.add(buildFooter(close), BorderLayout.SOUTH);

        searchField.getDocument().addDocumentListener(onAnyChange(this::applyFilter));

        savedList.addListSelectionListener(e -> updateSelectionButtons());
        onlineList.addListSelectionListener(e -> updateSelectionButtons());

        savedCopy.addActionListener(e -> copySelected(savedList, true));
        savedPublish.addActionListener(e -> publishSaved());
        savedDelete.addActionListener(e -> deleteSaved());
        onlineCopy.addActionListener(e -> copySelected(onlineList, false));

        getRootPane().setDefaultButton(close);
        return root;
    }

    private JPanel buildHeader() {
        JPanel header = Ui.clear(new BorderLayout(12, 0));
        JPanel titles = Ui.clear(new BorderLayout(0, 2));
        titles.add(Ui.eyebrow("Library"), BorderLayout.NORTH);
        titles.add(Ui.title("Schematics", 20f), BorderLayout.CENTER);
        JPanel search = Ui.clear(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        // Placeholder hint; honoured by FlatLaf, ignored by other look-and-feels.
        searchField.putClientProperty("JTextField.placeholderText", "Search by name");
        searchField.putClientProperty("JTextField.leadingIcon", null);
        searchField.putClientProperty(com.formdev.flatlaf.FlatClientProperties.STYLE, "arc: 999; margin: 5,12,5,12");
        search.add(searchField);
        header.add(titles, BorderLayout.WEST);
        header.add(search, BorderLayout.EAST);
        return header;
    }

    private static JPanel buildFooter(JButton close) {
        JPanel footer = Ui.clear(new BorderLayout(12, 0));
        JLabel hint = Ui.dim("Save the selected gates, or the whole board when nothing is selected.", SMALL_FONT_SIZE);
        footer.add(hint, BorderLayout.WEST);
        footer.add(close, BorderLayout.EAST);
        return footer;
    }

    private static void configureList(JList<SchematicSummary> list) {
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new SchematicCellRenderer());
    }

    private static void styleStatus(JLabel status) {
        Ui.foreground(status, ThemePalette::textDim);
        status.setFont(status.getFont().deriveFont(Font.BOLD, SMALL_FONT_SIZE));
    }

    private JPanel buildSavedTab() {
        JButton saveSelection = Ui.secondary("+  Save Schematic...");
        saveSelection.addActionListener(e -> saveSelection());
        JButton refresh = Ui.ghost("↻  Refresh");
        refresh.addActionListener(e -> refreshSaved());
        return buildListTab(savedList, savedStatus,
                saveSelection, savedCopy, savedPublish, savedDelete, refresh);
    }

    private JPanel buildOnlineTab() {
        JButton refresh = Ui.ghost("↻  Refresh");
        refresh.addActionListener(e -> refreshOnline(true));
        return buildListTab(onlineList, onlineStatus, onlineCopy, refresh);
    }

    /** A tab with a status line on top, the scrolling list in the middle and buttons below. */
    private static JPanel buildListTab(JList<SchematicSummary> list, JLabel status, JButton... buttons) {
        JPanel panel = Ui.clear(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 6, 6, 6));

        JScrollPane scroll = new JScrollPane(list);
        ThemeManager.style(scroll, sp -> sp.setBorder(BorderFactory.createLineBorder(ThemeManager.palette().border())));
        panel.add(status, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);

        JPanel buttonRow = Ui.clear(new FlowLayout(FlowLayout.LEFT, 6, 0));
        for (JButton button : buttons) {
            buttonRow.add(button);
        }
        panel.add(buttonRow, BorderLayout.SOUTH);
        return panel;
    }

    // ---------------------------------------------------------------- loading

    /**
     * Reloads the Saved tab. Tries the account's schematics first; on failure falls back to
     * local files and reports the original error as a warning.
     */
    private void refreshSaved() {
        UserSession session = sessionSupplier.get();
        int request = ++savedRequest;
        setStatus(savedStatus, "Loading saved schematics...");

        runInBackground(() -> {
            try {
                return new LoadResult<>(store.listSavedSummaries(session), null);
            } catch (SchematicException e) {
                try {
                    return new LoadResult<>(store.listLocalSummaries(), e.getMessage());
                } catch (SchematicException localFailure) {
                    return new LoadResult<>(List.<SchematicSummary>of(), e.getMessage());
                }
            }
        }, result -> {
            if (request != savedRequest) {
                return; // superseded by a newer refresh
            }
            savedAll = result.value();
            if (result.warning() == null) {
                setStatus(savedStatus, savedAll.isEmpty()
                        ? "No saved schematics yet."
                        : savedAll.size() + " saved schematic(s).");
            } else {
                setErrorStatus(savedStatus, savedAll.isEmpty()
                        ? result.warning()
                        : result.warning() + " Showing " + savedAll.size() + " local schematic(s).");
            }
            onSavedLoaded();
        }, failure -> {
            if (request != savedRequest) {
                return;
            }
            savedAll = List.of();
            setErrorStatus(savedStatus, "Could not load saved schematics.");
            onSavedLoaded();
        });
    }

    private void onSavedLoaded() {
        applyFilter();
        if (pendingSelection != null) {
            selectByName(savedList, savedModel, pendingSelection);
            pendingSelection = null;
        }
    }

    /**
     * Reloads the Online tab.
     *
     * @param force bypass the store's cache of online summaries
     */
    private void refreshOnline(boolean force) {
        if (!showOnline) {
            return;
        }
        int request = ++onlineRequest;
        setStatus(onlineStatus, "Loading online schematics...");

        runInBackground(() -> {
            try {
                return new LoadResult<>(store.listOnlineSummaries(force), null);
            } catch (SchematicException e) {
                return new LoadResult<>(List.<SchematicSummary>of(), e.getMessage());
            }
        }, result -> {
            if (request != onlineRequest) {
                return; // superseded by a newer refresh
            }
            onlineAll = result.value();
            if (result.warning() == null) {
                setStatus(onlineStatus, onlineAll.isEmpty()
                        ? "No online schematics found."
                        : onlineAll.size() + " online schematic(s).");
            } else {
                setErrorStatus(onlineStatus, result.warning());
            }
            applyFilter();
        }, failure -> {
            if (request != onlineRequest) {
                return;
            }
            onlineAll = List.of();
            setErrorStatus(onlineStatus, "Could not load online schematics.");
            applyFilter();
        });
    }

    // ---------------------------------------------------------------- filtering and selection

    /** Rebuilds both visible lists from the loaded data and the current search text. */
    private void applyFilter() {
        String query = searchField.getText().trim().toLowerCase(Locale.ROOT);
        fillFiltered(savedModel, savedAll, query);
        fillFiltered(onlineModel, onlineAll, query);
        updateSelectionButtons();
    }

    private static void fillFiltered(DefaultListModel<SchematicSummary> model,
                                     List<SchematicSummary> all, String query) {
        model.clear();
        for (SchematicSummary schematic : all) {
            if (matches(schematic, query)) {
                model.addElement(schematic);
            }
        }
    }

    /** Case-insensitive substring match on name or author; {@code query} is already lower-case. */
    private static boolean matches(SchematicSummary schematic, String query) {
        if (query.isEmpty()) {
            return true;
        }
        if (schematic.name().toLowerCase(Locale.ROOT).contains(query)) {
            return true;
        }
        return schematic.author() != null
                && schematic.author().toLowerCase(Locale.ROOT).contains(query);
    }

    private void updateSelectionButtons() {
        boolean savedSelected = savedList.getSelectedValue() != null;
        boolean onlineSelected = onlineList.getSelectedValue() != null;
        savedCopy.setEnabled(savedSelected);
        savedPublish.setEnabled(savedSelected);
        savedDelete.setEnabled(savedSelected);
        onlineCopy.setEnabled(onlineSelected);
    }

    private static void selectByName(JList<SchematicSummary> list, DefaultListModel<SchematicSummary> model,
                                     String name) {
        for (int i = 0; i < model.size(); i++) {
            if (model.get(i).name().equalsIgnoreCase(name)) {
                list.setSelectedIndex(i);
                list.ensureIndexIsVisible(i);
                return;
            }
        }
    }

    // ---------------------------------------------------------------- actions

    /**
     * Saves the board selection (or whole board) under a user-chosen name, then refreshes the
     * Saved tab and selects the new entry.
     */
    private void saveSelection() {
        CircuitState state = canvas.schematicState();
        String name = JOptionPane.showInputDialog(this,
                "Name this schematic:", "Save Schematic", JOptionPane.QUESTION_MESSAGE);
        if (name == null) {
            return; // cancelled
        }
        String cleanName = name.trim();
        UserSession session = sessionSupplier.get();
        setStatus(savedStatus, "Saving \"" + cleanName + "\"...");
        tabs.setSelectedIndex(SAVED_TAB);

        runInBackground(() -> {
            store.saveSaved(session, cleanName, state);
            return null;
        }, ignored -> {
            pendingSelection = cleanName;
            refreshSaved();
        }, failure -> {
            setErrorStatus(savedStatus, "Could not save the schematic.");
            showError(messageOr(failure, "Could not save the schematic."));
            refreshSaved();
        });
    }

    /**
     * Loads the selected schematic's full contents and puts it on the canvas clipboard.
     *
     * @param saved whether {@code list} is the Saved list (otherwise Online)
     */
    private void copySelected(JList<SchematicSummary> list, boolean saved) {
        SchematicSummary schematic = list.getSelectedValue();
        if (schematic == null) {
            return;
        }
        JLabel status = saved ? savedStatus : onlineStatus;
        setStatus(status, "Loading \"" + schematic.name() + "\"...");
        UserSession session = sessionSupplier.get();

        runInBackground(
                () -> saved ? store.loadSaved(session, schematic) : store.loadOnline(schematic),
                state -> {
                    canvas.copyState(state);
                    setStatus(status, "Copied \"" + schematic.name() + "\" to the clipboard.");
                }, failure -> {
                    String message = messageOr(failure, "Could not load the schematic.");
                    setErrorStatus(status, message);
                    showError(message);
                });
    }

    /** Publishes the selected saved schematic; requires a signed-in (non-guest) account. */
    private void publishSaved() {
        if (!showOnline) {
            return;
        }
        SchematicSummary schematic = savedList.getSelectedValue();
        if (schematic == null) {
            return;
        }
        UserSession session = sessionSupplier.get();
        if (session.isGuest()) {
            JOptionPane.showMessageDialog(this,
                    "Sign in with an account to publish schematics online.",
                    "Publish Online", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        setStatus(savedStatus, "Publishing \"" + schematic.name() + "\"...");

        runInBackground(() -> {
            CircuitState state = store.loadSaved(session, schematic);
            store.publish(session, schematic.name(), state);
            return null;
        }, ignored -> {
            tabs.setSelectedIndex(ONLINE_TAB);
            refreshOnline(true);
        }, failure -> {
            showError(messageOr(failure, "Could not publish the schematic."));
            refreshSaved();
        });
    }

    private void deleteSaved() {
        SchematicSummary schematic = savedList.getSelectedValue();
        if (schematic == null) {
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this,
                "Delete saved schematic \"" + schematic.name() + "\"?",
                "Delete Schematic", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        UserSession session = sessionSupplier.get();
        setStatus(savedStatus, "Deleting \"" + schematic.name() + "\"...");

        runInBackground(() -> {
            store.deleteSaved(session, schematic);
            return null;
        }, ignored -> refreshSaved(), failure -> {
            showError(messageOr(failure, "Could not delete the schematic."));
            refreshSaved();
        });
    }

    // ---------------------------------------------------------------- helpers

    private static void setStatus(JLabel status, String text) {
        Ui.foreground(status, ThemePalette::textDim);
        status.setText(text);
    }

    private static void setErrorStatus(JLabel status, String text) {
        Ui.foreground(status, ThemePalette::error);
        status.setText(text);
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Schematics", JOptionPane.ERROR_MESSAGE);
    }

    /** The failure's own message, or {@code fallback} when there is no cause to report. */
    private static String messageOr(Throwable failure, String fallback) {
        return failure == null ? fallback : failure.getMessage();
    }

    /**
     * Runs {@code task} on a {@link SwingWorker} thread and then, back on the EDT, calls
     * {@code onSuccess} with its result or {@code onFailure} with the exception it threw
     * (possibly {@code null}). Interruption is propagated and neither callback runs.
     */
    private static <T> void runInBackground(BackgroundTask<T> task,
                                            Consumer<T> onSuccess, Consumer<Throwable> onFailure) {
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                T value;
                try {
                    value = get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException e) {
                    onFailure.accept(e.getCause());
                    return;
                }
                onSuccess.accept(value);
            }
        }.execute();
    }

    /** Document listener that runs {@code action} on every insert, remove or attribute change. */
    private static DocumentListener onAnyChange(Runnable action) {
        return new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                action.run();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                action.run();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                action.run();
            }
        };
    }

    /** Work for {@link #runInBackground}; may throw (typically {@link SchematicException}). */
    @FunctionalInterface
    private interface BackgroundTask<T> {
        T call() throws Exception;
    }

    /** A loaded list plus an optional warning to show instead of the normal count message. */
    private record LoadResult<T>(T value, String warning) {
    }

    /** Renders "name   —   author   (local)", omitting the parts that don't apply. */
    private static final class SchematicCellRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value,
                                                      int index, boolean selected, boolean focus) {
            super.getListCellRendererComponent(list, value, index, selected, focus);
            if (value instanceof SchematicSummary schematic) {
                String text = schematic.name();
                if (schematic.author() != null && !schematic.author().isBlank()) {
                    text += "   —   " + schematic.author();
                }
                if (schematic.local()) {
                    text += "   (local)";
                }
                setText(text);
                setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
            }
            return this;
        }
    }
}
