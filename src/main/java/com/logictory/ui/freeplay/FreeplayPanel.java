package com.logictory.ui.freeplay;

import com.logictory.auth.UserSession;
import com.logictory.game.Circuit;
import com.logictory.game.CircuitState;
import com.logictory.game.Gate;
import com.logictory.game.GateType;
import com.logictory.prefs.AppPreferences;
import com.logictory.prefs.PreferencesStore;
import com.logictory.schematic.SchematicException;
import com.logictory.schematic.SchematicStore;
import com.logictory.ui.PreferencesDialog;
import com.logictory.ui.kit.Ui;
import com.logictory.ui.theme.ThemeManager;

import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.HeadlessException;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Freeplay board embedded in the main window: palette on the left, board in the centre,
 * a two-row toolbar on top and a status bar at the bottom.
 *
 * <p>The panel also owns the menu bar that the host frame installs while freeplay is shown
 * (see {@link #menuBar()}). Toolbar buttons and their menu counterparts are kept enabled or
 * disabled together from the canvas' edit-state callback.</p>
 *
 * <p>Preferences flow in two directions: user edits here go through
 * {@link #updatePreferences(AppPreferences)}, which applies them and notifies the host;
 * changes made elsewhere arrive via {@link #applyPreferences(AppPreferences)}, which applies
 * them without notifying back.</p>
 */
public final class FreeplayPanel extends JPanel {
    private static final float HINT_FONT_SIZE = 11f;
    private static final int PALETTE_SCROLL_INCREMENT = 16;

    private final Circuit circuit = new Circuit();
    private final CircuitCanvas canvas = new CircuitCanvas(circuit);
    private final JLabel statusLabel = new JLabel(" ");
    private final Runnable onBack;
    private final Supplier<UserSession> sessionSupplier;
    private final SchematicStore schematicStore = new SchematicStore();
    private final Consumer<AppPreferences> preferencesChanged;
    private final JMenuBar menuBar;

    private AppPreferences preferences;

    // Preference controls; written back from code in syncPreferenceControls().
    private JComboBox<WireStyle> wireStyleCombo;
    private JCheckBoxMenuItem showGridItem;
    private JCheckBoxMenuItem snapToGridItem;
    /**
     * True while controls are being updated programmatically, so their action listeners
     * don't treat the change as a user edit and feed it back into the preferences.
     */
    private boolean syncingPreferences;

    // Edit actions exist both as toolbar buttons and as menu items; see updateEditState().
    private JButton undoButton;
    private JButton redoButton;
    private JButton selectAllButton;
    private JButton copyButton;
    private JButton cutButton;
    private JButton pasteButton;
    private JMenuItem undoMenuItem;
    private JMenuItem redoMenuItem;
    private JMenuItem selectAllMenuItem;
    private JMenuItem copyMenuItem;
    private JMenuItem cutMenuItem;
    private JMenuItem pasteMenuItem;
    private JMenuItem deleteMenuItem;

    /** Guest session, preferences loaded from and saved to the default store. */
    public FreeplayPanel(Runnable onBack) {
        this(onBack, UserSession::guest);
    }

    /** Preferences loaded from and saved to the default store. */
    public FreeplayPanel(Runnable onBack, Supplier<UserSession> sessionSupplier) {
        this(onBack, sessionSupplier, loadPreferences(), FreeplayPanel::savePreferences);
    }

    /**
     * @param onBack             invoked by "Back to Menu"
     * @param sessionSupplier    current user, queried each time a schematic is saved/loaded
     * @param preferences        initial preferences
     * @param preferencesChanged notified whenever the user changes a preference from this panel
     */
    public FreeplayPanel(Runnable onBack, Supplier<UserSession> sessionSupplier,
                         AppPreferences preferences, Consumer<AppPreferences> preferencesChanged) {
        this.onBack = onBack;
        this.sessionSupplier = sessionSupplier;
        this.preferences = preferences;
        this.preferencesChanged = preferencesChanged;
        this.canvas.applyPreferences(preferences);
        setLayout(new BorderLayout());

        menuBar = buildMenuBar();

        add(buildToolbar(), BorderLayout.NORTH);
        add(buildPaletteScroll(), BorderLayout.WEST);
        add(canvas, BorderLayout.CENTER);
        add(buildStatusBar(), BorderLayout.SOUTH);

        canvas.setStatusSink(statusLabel::setText);
        seedDemo();
        canvas.refreshSimulation();
        // Registering the listener fires it once, so buttons/menus must already exist here.
        canvas.setEditStateListener(this::updateEditState);
        syncPreferenceControls();
    }

    /** Menu bar for the host frame to install while this panel is visible. */
    public JMenuBar menuBar() {
        return menuBar;
    }

    /** Zooms and pans so every gate is visible. */
    public void fitView() {
        canvas.fitView();
    }

    /** Gives keyboard focus to the board so shortcuts work immediately. */
    public void focusCanvas() {
        canvas.focusCanvas();
    }

    // ---------------------------------------------------------------- menus

    private JMenuBar buildMenuBar() {
        int mask = menuShortcutMask();
        JMenuBar bar = new JMenuBar();
        bar.add(buildFileMenu(mask));
        bar.add(buildEditMenu(mask));
        bar.add(buildViewMenu(mask));
        bar.add(buildHelpMenu());
        return bar;
    }

    private JMenu buildFileMenu(int mask) {
        JMenu file = new JMenu("File");
        file.add(menuItem("Back to Menu", KeyEvent.VK_LEFT, InputEvent.ALT_DOWN_MASK, onBack));
        file.addSeparator();
        file.add(menuItem("Save Schematic...", KeyEvent.VK_T, mask, this::saveSchematic));
        file.add(menuItem("Open Schematics...", KeyEvent.VK_O, mask, this::showSchematics));
        file.addSeparator();
        file.add(menuItem("Exit", KeyEvent.VK_Q, mask, () -> System.exit(0)));
        return file;
    }

    private JMenu buildEditMenu(int mask) {
        JMenu edit = new JMenu("Edit");
        undoMenuItem = menuItem("Undo", KeyEvent.VK_Z, mask, canvas::undo);
        redoMenuItem = menuItem("Redo", KeyEvent.VK_Y, mask, canvas::redo);
        cutMenuItem = menuItem("Cut", KeyEvent.VK_X, mask, canvas::cutSelection);
        copyMenuItem = menuItem("Copy", KeyEvent.VK_C, mask, canvas::copySelection);
        pasteMenuItem = menuItem("Paste", KeyEvent.VK_V, mask, canvas::pasteClipboard);
        selectAllMenuItem = menuItem("Select All", KeyEvent.VK_A, mask, canvas::selectAll);
        deleteMenuItem = menuItem("Delete", KeyEvent.VK_DELETE, 0, canvas::deleteSelection);
        edit.add(undoMenuItem);
        edit.add(redoMenuItem);
        edit.addSeparator();
        edit.add(cutMenuItem);
        edit.add(copyMenuItem);
        edit.add(pasteMenuItem);
        edit.add(selectAllMenuItem);
        edit.add(deleteMenuItem);
        edit.addSeparator();
        edit.add(menuItem("Preferences...", KeyEvent.VK_COMMA, mask, this::showPreferences));
        return edit;
    }

    private JMenu buildViewMenu(int mask) {
        JMenu view = new JMenu("View");
        view.add(menuItem("Fit View", KeyEvent.VK_0, mask, canvas::fitView));
        view.add(menuItem("Reset View", 0, 0, canvas::resetView));
        view.add(menuItem("Zoom In", KeyEvent.VK_EQUALS, mask, canvas::zoomIn));
        view.add(menuItem("Zoom Out", KeyEvent.VK_MINUS, mask, canvas::zoomOut));
        view.addSeparator();

        showGridItem = new JCheckBoxMenuItem("Show Grid", preferences.showGrid());
        showGridItem.addActionListener(e -> {
            if (!syncingPreferences) {
                updatePreferences(preferences.wireStyle(), showGridItem.isSelected(), preferences.snapToGrid());
            }
        });
        snapToGridItem = new JCheckBoxMenuItem("Snap to Grid", preferences.snapToGrid());
        snapToGridItem.addActionListener(e -> {
            if (!syncingPreferences) {
                updatePreferences(preferences.wireStyle(), preferences.showGrid(), snapToGridItem.isSelected());
            }
        });
        view.add(showGridItem);
        view.add(snapToGridItem);
        return view;
    }

    private JMenu buildHelpMenu() {
        JMenu help = new JMenu("Help");
        help.add(menuItem("Controls & Shortcuts", 0, 0, this::showShortcuts));
        help.add(menuItem("About Logictory", 0, 0, this::showAbout));
        return help;
    }

    /** Menu item running {@code action}; a {@code keyCode} of 0 means no accelerator. */
    private static JMenuItem menuItem(String text, int keyCode, int modifiers, Runnable action) {
        JMenuItem item = new JMenuItem(text);
        if (keyCode != 0) {
            item.setAccelerator(KeyStroke.getKeyStroke(keyCode, modifiers));
        }
        item.addActionListener(e -> action.run());
        return item;
    }

    /** Platform shortcut modifier (Cmd on macOS, Ctrl elsewhere); Ctrl when headless. */
    private static int menuShortcutMask() {
        try {
            return Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        } catch (HeadlessException e) {
            return InputEvent.CTRL_DOWN_MASK;
        }
    }

    // ---------------------------------------------------------------- preferences

    private void showPreferences() {
        Window owner = SwingUtilities.getWindowAncestor(this);
        new PreferencesDialog(owner, preferences, this::updatePreferences).setVisible(true);
    }

    /** Applies a user-initiated change, keeping the current UI scale. */
    private void updatePreferences(WireStyle wireStyle, boolean showGrid, boolean snapToGrid) {
        updatePreferences(preferences.withBoard(wireStyle, showGrid, snapToGrid));
    }

    /** Applies a user-initiated change and notifies the host so it can persist it. */
    private void updatePreferences(AppPreferences next) {
        applyPreferences(next);
        preferencesChanged.accept(next);
    }

    /** Applies preferences changed elsewhere in the app; does not notify the host back. */
    public void applyPreferences(AppPreferences next) {
        preferences = next;
        canvas.applyPreferences(next);
        syncPreferenceControls();
    }

    private static AppPreferences loadPreferences() {
        return new PreferencesStore().load();
    }

    private static void savePreferences(AppPreferences preferences) {
        try {
            new PreferencesStore().save(preferences);
        } catch (IOException ignored) {
            // Standalone panels have no application-level error surface.
        }
    }

    /** Pushes the current preferences into the toolbar combo and View menu check boxes. */
    private void syncPreferenceControls() {
        if (wireStyleCombo == null) {
            return;
        }
        syncingPreferences = true;
        try {
            wireStyleCombo.setSelectedItem(preferences.wireStyle());
            if (showGridItem != null) {
                showGridItem.setSelected(preferences.showGrid());
            }
            if (snapToGridItem != null) {
                snapToGridItem.setSelected(preferences.snapToGrid());
            }
        } finally {
            syncingPreferences = false;
        }
    }

    // ---------------------------------------------------------------- schematics

    /**
     * Asks for a name and saves the selection (or the whole board) as a schematic.
     * The snapshot is taken on the EDT before the prompt; the store write (which may hit the
     * database) runs on a {@link SwingWorker}, and the result is reported back on the EDT.
     */
    private void saveSchematic() {
        CircuitState state = canvas.schematicState();
        String name = JOptionPane.showInputDialog(this,
                "Name this schematic:", "Save Schematic", JOptionPane.QUESTION_MESSAGE);
        if (name == null) {
            return; // cancelled
        }
        UserSession session = sessionSupplier.get();
        String cleanName = name.trim();
        statusLabel.setText("Saving \"" + cleanName + "\"...");
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws SchematicException {
                schematicStore.saveSaved(session, cleanName, state);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    statusLabel.setText(" ");
                    JOptionPane.showMessageDialog(FreeplayPanel.this,
                            "Saved \"" + cleanName + "\" "
                                    + (session.isGuest() ? "locally." : "to your account."),
                            "Save Schematic", JOptionPane.INFORMATION_MESSAGE);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause();
                    statusLabel.setText(" ");
                    showError("Save Schematic",
                            cause == null ? "Could not save the schematic." : cause.getMessage());
                }
            }
        }.execute();
    }

    private void showSchematics() {
        showSchematics(SchematicsDialog.SAVED_TAB);
    }

    /**
     * Opens the (modal) schematics browser.
     *
     * @param initialTab {@link SchematicsDialog#SAVED_TAB} or {@link SchematicsDialog#ONLINE_TAB}
     */
    public void showSchematics(int initialTab) {
        Window owner = SwingUtilities.getWindowAncestor(this);
        new SchematicsDialog(owner, canvas, sessionSupplier, schematicStore, initialTab).setVisible(true);
    }

    // ---------------------------------------------------------------- help

    private void showShortcuts() {
        JOptionPane.showMessageDialog(this, """
                <html><b>Board controls</b><br>
                Click INPUT to toggle it<br>
                Drag output → input to wire<br>
                Drag empty space to select; Shift/Ctrl-click to add or remove<br>
                Drag a selected gate to move the selection<br>
                Hold Space and drag (or middle-drag) = pan; wheel = zoom<br><br>
                <b>Shortcuts</b><br>
                Ctrl+Z = undo; Ctrl+Y / Ctrl+Shift+Z = redo<br>
                Ctrl+C / Ctrl+X / Ctrl+V = copy / cut / paste<br>
                Ctrl+A = select all; Delete = remove<br>
                Ctrl+T = save selected gates as a schematic<br>
                Ctrl+O = open the schematics browser</html>
                """, "Controls & Shortcuts", JOptionPane.INFORMATION_MESSAGE);
    }

    private void showAbout() {
        JOptionPane.showMessageDialog(this, """
                <html><b>Logictory</b><br>
                A logic-circuit sandbox.<br>
                Build, wire, simulate and share circuits.</html>
                """, "About Logictory", JOptionPane.INFORMATION_MESSAGE);
    }

    private void showError(String title, String message) {
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.ERROR_MESSAGE);
    }

    // ---------------------------------------------------------------- layout

    private JScrollPane buildPaletteScroll() {
        GatePalette palette = new GatePalette(canvas);
        JScrollPane paletteScroll = new JScrollPane(palette);
        paletteScroll.setBorder(null);
        paletteScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        ThemeManager.style(paletteScroll, sp -> {
            sp.getViewport().setBackground(ThemeManager.palette().surfaceAlt());
            sp.setBorder(javax.swing.BorderFactory.createMatteBorder(0, 0, 0, 1, ThemeManager.palette().border()));
        });
        paletteScroll.getVerticalScrollBar().setUnitIncrement(PALETTE_SCROLL_INCREMENT);
        return paletteScroll;
    }

    /** Two rows: title/hint/board actions on top, edit buttons below. */
    private JComponent buildToolbar() {
        JPanel bar = new JPanel(new BorderLayout(0, 8));
        ThemeManager.style(bar, b -> {
            b.setBackground(ThemeManager.palette().surface());
            b.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                    javax.swing.BorderFactory.createMatteBorder(0, 0, 1, 0, ThemeManager.palette().border()),
                    new EmptyBorder(10, 14, 10, 14)));
        });
        bar.add(buildToolbarTopRow(), BorderLayout.NORTH);
        bar.add(buildToolbarEditRow(), BorderLayout.SOUTH);
        return bar;
    }

    private JPanel buildToolbarTopRow() {
        JPanel top = Ui.clear(new BorderLayout(12, 0));

        JPanel left = Ui.clear(new FlowLayout(FlowLayout.LEFT, 10, 0));
        JButton back = Ui.ghost("←  Menu");
        back.setName("freeplay-back");
        back.setFocusable(false);
        back.addActionListener(e -> onBack.run());
        left.add(back);
        JPanel titles = Ui.clear(new BorderLayout(0, 0));
        titles.add(Ui.eyebrow("Sandbox"), BorderLayout.NORTH);
        titles.add(Ui.title("Freeplay Board", 17f), BorderLayout.CENTER);
        left.add(titles);

        JPanel right = Ui.clear(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JButton schematics = Ui.secondary("◇  Schematics");
        schematics.setToolTipText("Browse saved and online schematics");
        schematics.setFocusable(false);
        schematics.addActionListener(e -> showSchematics());
        right.add(schematics);
        right.add(dimLabel("Wire", Font.PLAIN, 12f));
        right.add(buildWireStyleCombo());
        right.add(Ui.ghost(toolbarButton("⤢  Fit View", "Zoom to show every gate", canvas::fitView)));
        JButton clear = Ui.danger("Clear Board");
        clear.setFocusable(false);
        clear.addActionListener(e -> confirmClearBoard());
        right.add(clear);

        top.add(left, BorderLayout.WEST);
        top.add(right, BorderLayout.EAST);
        return top;
    }

    private JComboBox<WireStyle> buildWireStyleCombo() {
        wireStyleCombo = new JComboBox<>(WireStyle.values());
        wireStyleCombo.setSelectedItem(preferences.wireStyle());
        wireStyleCombo.addActionListener(e -> {
            if (syncingPreferences) {
                return;
            }
            WireStyle style = (WireStyle) wireStyleCombo.getSelectedItem();
            if (style != null && style != preferences.wireStyle()) {
                updatePreferences(style, preferences.showGrid(), preferences.snapToGrid());
            }
        });
        return wireStyleCombo;
    }

    private void confirmClearBoard() {
        int answer = JOptionPane.showConfirmDialog(this, "Remove all gates and wires?",
                "Clear Board", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer == JOptionPane.OK_OPTION) {
            canvas.clearBoard();
        }
    }

    private JPanel buildToolbarEditRow() {
        JPanel edit = Ui.clear(new BorderLayout(12, 0));

        JPanel editButtons = Ui.clear(new FlowLayout(FlowLayout.LEFT, 4, 0));
        undoButton = Ui.ghost(toolbarButton("↶  Undo", "Undo last change (Ctrl+Z)", canvas::undo));
        redoButton = Ui.ghost(toolbarButton("↷  Redo", "Redo last change (Ctrl+Y or Ctrl+Shift+Z)", canvas::redo));
        selectAllButton = Ui.ghost(toolbarButton("Select All", "Select every gate and wire (Ctrl+A)", canvas::selectAll));
        copyButton = Ui.ghost(toolbarButton("Copy", "Copy selected gates (Ctrl+C)", canvas::copySelection));
        cutButton = Ui.ghost(toolbarButton("Cut", "Cut selected gates (Ctrl+X)", canvas::cutSelection));
        pasteButton = Ui.ghost(toolbarButton("Paste", "Paste copied gates (Ctrl+V)", canvas::pasteClipboard));
        editButtons.add(undoButton);
        editButtons.add(redoButton);
        editButtons.add(selectAllButton);
        editButtons.add(copyButton);
        editButtons.add(cutButton);
        editButtons.add(pasteButton);

        JLabel shortcuts = dimLabel("Ctrl+Z/Y undo  •  Ctrl+C/X/V copy  •  Ctrl+A select",
                Font.PLAIN, HINT_FONT_SIZE);

        edit.add(editButtons, BorderLayout.WEST);
        edit.add(shortcuts, BorderLayout.EAST);
        return edit;
    }

    /**
     * Non-focusable button (so clicking it leaves keyboard focus on the board).
     *
     * @param tooltip tooltip text, or {@code null} for none
     */
    private static JButton toolbarButton(String text, String tooltip, Runnable action) {
        JButton button = new JButton(text);
        if (tooltip != null) {
            button.setToolTipText(tooltip);
        }
        button.setFocusable(false);
        button.addActionListener(e -> action.run());
        return button;
    }

    /** Label in the secondary text colour with the given font style and size. */
    private static JLabel dimLabel(String text, int fontStyle, float fontSize) {
        JLabel label = Ui.dim(text, fontSize);
        label.setFont(label.getFont().deriveFont(fontStyle, fontSize));
        return label;
    }

    /** Enables/disables toolbar buttons and menu items to match what the canvas can do now. */
    private void updateEditState() {
        boolean canUndo = canvas.canUndo();
        boolean canRedo = canvas.canRedo();
        boolean hasItems = !circuit.gates().isEmpty() || !circuit.wires().isEmpty();
        boolean hasGateSelection = canvas.hasGateSelection();
        boolean hasSelection = canvas.hasSelection();
        boolean hasClipboard = canvas.hasClipboard();

        if (undoButton != null) {
            undoButton.setEnabled(canUndo);
            redoButton.setEnabled(canRedo);
            selectAllButton.setEnabled(hasItems);
            copyButton.setEnabled(hasGateSelection);
            cutButton.setEnabled(hasSelection);
            pasteButton.setEnabled(hasClipboard);
        }
        if (undoMenuItem != null) {
            undoMenuItem.setEnabled(canUndo);
            redoMenuItem.setEnabled(canRedo);
            selectAllMenuItem.setEnabled(hasItems);
            copyMenuItem.setEnabled(hasGateSelection);
            cutMenuItem.setEnabled(hasSelection);
            pasteMenuItem.setEnabled(hasClipboard);
            deleteMenuItem.setEnabled(hasSelection);
        }
    }

    private JComponent buildStatusBar() {
        JPanel bar = new JPanel(new BorderLayout(16, 0));
        ThemeManager.style(bar, b -> {
            b.setBackground(ThemeManager.palette().surface());
            b.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                    javax.swing.BorderFactory.createMatteBorder(1, 0, 0, 0, ThemeManager.palette().border()),
                    new EmptyBorder(6, 14, 8, 14)));
        });

        Ui.foreground(statusLabel, p -> p.textDim());
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.PLAIN, 12f));

        JLabel keys = dimLabel("Click INPUT to toggle  •  drag output → input to wire  •  wheel = zoom  •  space + drag = pan",
                Font.PLAIN, HINT_FONT_SIZE);

        bar.add(statusLabel, BorderLayout.WEST);
        bar.add(keys, BorderLayout.EAST);
        return bar;
    }

    /** Half-adder example (sum = A XOR B, carry = A AND B) so the board is not empty on first open. */
    private void seedDemo() {
        Gate a = circuit.addGate(GateType.INPUT, 80, 100);
        Gate b = circuit.addGate(GateType.INPUT, 80, 240);
        Gate xor = circuit.addGate(GateType.XOR, 300, 100);
        Gate and = circuit.addGate(GateType.AND, 300, 240);
        Gate sum = circuit.addGate(GateType.OUTPUT, 520, 100);
        Gate carry = circuit.addGate(GateType.OUTPUT, 520, 240);

        circuit.connect(a.id(), xor.id(), 0);
        circuit.connect(b.id(), xor.id(), 1);
        circuit.connect(a.id(), and.id(), 0);
        circuit.connect(b.id(), and.id(), 1);
        circuit.connect(xor.id(), sum.id(), 0);
        circuit.connect(and.id(), carry.id(), 0);
    }
}
