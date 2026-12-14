package com.logictory.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.logictory.auth.UserSession;
import com.logictory.game.CircuitState;
import com.logictory.game.GateType;
import com.logictory.level.GateLimits;
import com.logictory.level.Level;
import com.logictory.level.LevelDraft;
import com.logictory.level.LevelDraftStore;
import com.logictory.level.LevelStoreException;
import com.logictory.level.OnlineLevelStore;
import com.logictory.ui.kit.GradientBackground;
import com.logictory.ui.kit.RoundedCard;
import com.logictory.ui.kit.Ui;
import com.logictory.ui.theme.ThemePalette;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.EmptyBorder;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Level editor: set the name, description, 1-8 inputs and 1-8 outputs with their labels,
 * optional gate rules (which gates players may use, and how many), then build a
 * free-form goal table (any number of rows). "Test &amp; Verify" opens the
 * level on the board; solving it verifies the draft. Upload needs a signed-in account
 * and a verification that still matches the current pins and rows.
 */
public final class LevelEditorPanel extends GradientBackground {
    private final LevelDraft draft = new LevelDraft();
    private final LevelDraftStore draftStore;
    private final OnlineLevelStore onlineStore;
    private final Runnable onBack;
    private final Supplier<UserSession> sessionSupplier;
    private final Consumer<UserSession> onSessionChanged;
    private final BiConsumer<Level, CircuitState> onTest;

    private final JTextField nameField = new JTextField(18);
    private final JTextArea descriptionArea = new JTextArea(3, 18);
    private final JSpinner inputSpinner = new JSpinner(new SpinnerNumberModel(2, 1, Level.MAX_PINS, 1));
    private final JSpinner outputSpinner = new JSpinner(new SpinnerNumberModel(1, 1, Level.MAX_PINS, 1));
    private final JPanel inputLabelsPanel = Ui.clear(new GridLayout(0, 4, 6, 6));
    private final JPanel outputLabelsPanel = Ui.clear(new GridLayout(0, 4, 6, 6));
    /** One number field per playable gate: blank for no limit, 0 for not allowed, otherwise the maximum. */
    private final Map<GateType, JTextField> limitFields = new EnumMap<>(GateType.class);
    private final EditableGoalTable table;
    private final JLabel rowSummary = Ui.dim("", 12f);
    private final JLabel problemLabel = new JLabel(" ");
    private final Ui.Chip verifyChip = Ui.chip("", Ui.Hue.PEACH);
    private final JButton testButton = Ui.primary("▶  Test & Verify");
    private final JButton uploadButton = Ui.filled(new JButton("⇪  Upload"), Ui.Hue.MINT);

    /** {@link LevelDraft#fingerprint()} of the draft when it was last solved, or null. */
    private String verifiedFingerprint;
    private CircuitState verifiedSolution;
    /** The author's last board in test mode, restored on the next test if the pins still match. */
    private CircuitState lastBoard;
    private String lastBoardShape;
    /** Suppresses field listeners while controls are filled from the draft. */
    private boolean loading;

    /**
     * @param onBack           returns to the main menu
     * @param sessionSupplier  the current session (uploads need a signed-in one)
     * @param onSessionChanged told when the user signs in from the editor
     * @param onTest           opens the level on the board in verify mode, with an optional board to restore
     */
    public LevelEditorPanel(Runnable onBack, Supplier<UserSession> sessionSupplier,
                            Consumer<UserSession> onSessionChanged, BiConsumer<Level, CircuitState> onTest) {
        this(onBack, sessionSupplier, onSessionChanged, onTest, new LevelDraftStore(), new OnlineLevelStore());
    }

    LevelEditorPanel(Runnable onBack, Supplier<UserSession> sessionSupplier, Consumer<UserSession> onSessionChanged,
                     BiConsumer<Level, CircuitState> onTest, LevelDraftStore draftStore, OnlineLevelStore onlineStore) {
        super(new BorderLayout(0, 14));
        this.onBack = onBack;
        this.sessionSupplier = sessionSupplier;
        this.onSessionChanged = onSessionChanged;
        this.onTest = onTest;
        this.draftStore = draftStore;
        this.onlineStore = onlineStore;
        draft.addRow();
        draft.addRow();
        this.table = new EditableGoalTable(draft, this::draftChanged);

        setBorder(new EmptyBorder(18, 24, 20, 24));
        add(buildHeader(), BorderLayout.NORTH);
        add(buildContent(), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);
        loadControlsFromDraft();
    }

    // ---------------------------------------------------------------- public API

    /**
     * Records a successful test. Ignored when the draft changed since the test started
     * (pins or rows differ), so a stale solve can never verify an edited level.
     */
    public void markVerified(Level testedLevel, CircuitState solution) {
        String fingerprint = LevelDraft.fingerprint(testedLevel);
        if (fingerprint.equals(draft.fingerprint())) {
            verifiedFingerprint = fingerprint;
            verifiedSolution = solution;
        }
        rememberBoard(testedLevel, solution);
        refreshStatus();
    }

    /** Remembers the author's board so the next test resumes from it. */
    public void rememberBoard(Level testedLevel, CircuitState board) {
        lastBoard = board;
        lastBoardShape = testedLevel.inputCount() + "x" + testedLevel.outputCount();
    }

    /** Re-evaluates session-dependent controls, e.g. after signing in elsewhere. */
    public void refreshStatus() {
        List<String> problems = draft.validate();
        boolean verified = isVerified();
        boolean signedIn = !sessionSupplier.get().isGuest();

        verifyChip.setText(verified ? "✓  Verified" : "Not verified");
        verifyChip.setHue(verified ? Ui.Hue.MINT : Ui.Hue.PEACH);
        testButton.setEnabled(problems.isEmpty());

        if (!signedIn) {
            uploadButton.setText("Sign In to Upload");
            uploadButton.setEnabled(true);
            uploadButton.setToolTipText("Uploading needs an account.");
        } else {
            uploadButton.setText("⇪  Upload");
            uploadButton.setEnabled(verified && problems.isEmpty());
            uploadButton.setToolTipText(verified ? "Publish this level to Online Levels."
                    : "Solve the level with Test & Verify first.");
        }

        if (!problems.isEmpty()) {
            setProblem(problems.getFirst(), true);
        } else if (!verified) {
            setProblem("Ready to test. Solve your own level to verify it before uploading.", false);
        } else {
            setProblem(signedIn ? "Verified! You can upload this level." : "Verified! Sign in to upload it.", false);
        }
        rowSummary.setText(draft.rowCount() + (draft.rowCount() == 1 ? " row" : " rows")
                + "  ·  " + (1 << draft.inputCount()) + " possible input combinations");
    }

    // ---------------------------------------------------------------- layout

    private JPanel buildHeader() {
        JPanel header = Ui.clear(new BorderLayout(12, 8));
        JButton back = Ui.ghost("←  Menu");
        back.setName("editor-back");
        back.setFocusable(false);
        back.addActionListener(e -> onBack.run());

        JPanel top = Ui.clear(new BorderLayout());
        top.add(back, BorderLayout.WEST);
        JPanel drafts = Ui.clear(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        JButton newButton = Ui.ghost("+  New");
        newButton.addActionListener(e -> newLevel());
        JButton openButton = Ui.ghost("Open Draft");
        openButton.addActionListener(e -> openDraft());
        JButton saveButton = Ui.ghost("Save Draft");
        saveButton.setName("editor-save-draft");
        saveButton.addActionListener(e -> saveDraft());
        drafts.add(newButton);
        drafts.add(openButton);
        drafts.add(saveButton);
        top.add(drafts, BorderLayout.EAST);

        JPanel heading = Ui.clear(new BorderLayout(0, 2));
        heading.add(Ui.eyebrow("Create"), BorderLayout.NORTH);
        heading.add(Ui.title("Level Editor", 28f), BorderLayout.CENTER);
        heading.add(Ui.dim("Pick your pins, write the goal rows, then prove it can be solved.", 13f),
                BorderLayout.SOUTH);

        header.add(top, BorderLayout.NORTH);
        header.add(heading, BorderLayout.CENTER);
        return header;
    }

    private JPanel buildContent() {
        JPanel content = Ui.clear(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = 0;
        c.fill = GridBagConstraints.BOTH;
        c.weighty = 1;

        c.gridx = 0;
        c.weightx = 0;
        c.insets = new Insets(0, 0, 0, 10);
        content.add(buildSetupCard(), c);

        c.gridx = 1;
        c.weightx = 1;
        c.insets = new Insets(0, 10, 0, 0);
        content.add(buildRowsCard(), c);
        return content;
    }

    private JScrollPane buildSetupCard() {
        RoundedCard card = new RoundedCard(new GridBagLayout());
        card.padding(18, 18, 18, 18);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.NORTHWEST;
        int y = 0;

        c.gridy = y++;
        c.insets = new Insets(0, 0, 10, 0);
        card.add(Ui.eyebrow("Level setup"), c);

        nameField.setName("editor-name");
        nameField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "e.g. Majority Vote");
        descriptionArea.setName("editor-description");
        descriptionArea.setLineWrap(true);
        descriptionArea.setWrapStyleWord(true);
        descriptionArea.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "A hint for players (optional)");
        JScrollPane descriptionScroll = new JScrollPane(descriptionArea);
        descriptionScroll.setPreferredSize(new Dimension(260, 70));

        c.insets = new Insets(0, 0, 4, 0);
        c.gridy = y++;
        card.add(Ui.dim("Name", 12f), c);
        c.gridy = y++;
        c.insets = new Insets(0, 0, 10, 0);
        card.add(nameField, c);
        c.gridy = y++;
        c.insets = new Insets(0, 0, 4, 0);
        card.add(Ui.dim("Description", 12f), c);
        c.gridy = y++;
        c.insets = new Insets(0, 0, 14, 0);
        card.add(descriptionScroll, c);

        inputSpinner.setName("editor-input-count");
        outputSpinner.setName("editor-output-count");
        JPanel counts = Ui.clear(new GridLayout(2, 2, 10, 4));
        counts.add(Ui.dim("Inputs (1-8)", 12f));
        counts.add(Ui.dim("Outputs (1-8)", 12f));
        counts.add(inputSpinner);
        counts.add(outputSpinner);
        c.gridy = y++;
        card.add(counts, c);

        c.gridy = y++;
        c.insets = new Insets(0, 0, 4, 0);
        card.add(Ui.text("Input labels", 12f, Font.BOLD), c);
        c.gridy = y++;
        c.insets = new Insets(0, 0, 12, 0);
        card.add(inputLabelsPanel, c);
        c.gridy = y++;
        c.insets = new Insets(0, 0, 4, 0);
        card.add(Ui.text("Output labels", 12f, Font.BOLD), c);
        c.gridy = y++;
        c.insets = new Insets(0, 0, 12, 0);
        card.add(outputLabelsPanel, c);

        c.gridy = y++;
        c.insets = new Insets(4, 0, 2, 0);
        card.add(Ui.text("Gate rules", 12f, Font.BOLD), c);
        c.gridy = y++;
        c.insets = new Insets(0, 0, 6, 0);
        card.add(Ui.dim("Max of each gate. Blank = no limit, 0 = not allowed.", 11.5f), c);
        c.gridy = y++;
        card.add(buildLimitsPanel(), c);

        c.gridy = y;
        c.weighty = 1;
        card.add(Ui.clear(null), c);

        nameField.getDocument().addDocumentListener(onEdit(() -> draft.setName(nameField.getText())));
        descriptionArea.getDocument().addDocumentListener(onEdit(() -> draft.setDescription(descriptionArea.getText())));
        inputSpinner.addChangeListener(e -> {
            if (!loading) {
                draft.setInputCount((Integer) inputSpinner.getValue());
                rebuildLabels();
                table.rebuild();
                draftChanged();
            }
        });
        outputSpinner.addChangeListener(e -> {
            if (!loading) {
                draft.setOutputCount((Integer) outputSpinner.getValue());
                rebuildLabels();
                table.rebuild();
                draftChanged();
            }
        });

        JScrollPane scroll = Ui.clearScroll(card);
        scroll.setPreferredSize(new Dimension(330, 200));
        scroll.setMinimumSize(new Dimension(300, 200));
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        return scroll;
    }

    /** Gate-by-gate limit number fields plus quick presets. */
    private JPanel buildLimitsPanel() {
        JPanel panel = Ui.clear(new BorderLayout(0, 6));
        JPanel grid = Ui.clear(new GridLayout(0, 2, 8, 4));
        for (GateType type : GateLimits.PLAYABLE) {
            JTextField field = new JTextField(4);
            field.setName("editor-limit-" + type.name());
            field.setHorizontalAlignment(JTextField.CENTER);
            field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "No limit");
            field.setToolTipText("Most " + type.displayName() + " gates allowed. Blank = no limit, 0 = not allowed.");
            ((AbstractDocument) field.getDocument()).setDocumentFilter(new DigitsFilter(
                    String.valueOf(GateLimits.MAX_LIMIT).length()));
            field.getDocument().addDocumentListener(onEdit(
                    () -> draft.setGateLimit(type, parseLimit(field.getText()))));
            limitFields.put(type, field);
            grid.add(Ui.text(type.displayName(), 12f, Font.PLAIN));
            grid.add(field);
        }
        JPanel presets = Ui.clear(new FlowLayout(FlowLayout.LEFT, 4, 0));
        JButton nandOnly = Ui.ghost("NAND only");
        nandOnly.setName("editor-limit-nand-only");
        nandOnly.addActionListener(e -> applyLimits(GateLimits.only(GateType.NAND)));
        JButton norOnly = Ui.ghost("NOR only");
        norOnly.addActionListener(e -> applyLimits(GateLimits.only(GateType.NOR)));
        JButton clearLimits = Ui.ghost("No limits");
        clearLimits.setName("editor-limit-clear");
        clearLimits.addActionListener(e -> applyLimits(GateLimits.none()));
        presets.add(nandOnly);
        presets.add(norOnly);
        presets.add(clearLimits);
        panel.add(grid, BorderLayout.CENTER);
        panel.add(presets, BorderLayout.SOUTH);
        return panel;
    }

    /** Field text → limit: blank is no limit ({@code null}), otherwise the number (0 = not allowed). */
    private static Integer parseLimit(String text) {
        String digits = text.trim();
        return digits.isEmpty() ? null : Math.min(GateLimits.MAX_LIMIT, Integer.parseInt(digits));
    }

    private void applyLimits(GateLimits limits) {
        draft.clearGateLimits();
        limits.asMap().forEach(draft::setGateLimit);
        loadLimitFields();
        draftChanged();
    }

    /** Fills the limit fields from the draft. */
    private void loadLimitFields() {
        boolean wasLoading = loading;
        loading = true;
        try {
            for (GateType type : GateLimits.PLAYABLE) {
                Integer limit = draft.gateLimits().limit(type);
                limitFields.get(type).setText(limit == null ? "" : String.valueOf(limit));
            }
        } finally {
            loading = wasLoading;
        }
    }

    /** Lets only digits into a field, up to {@code maxLength} of them. */
    private static final class DigitsFilter extends DocumentFilter {
        private final int maxLength;

        DigitsFilter(int maxLength) {
            this.maxLength = maxLength;
        }

        @Override
        public void insertString(FilterBypass fb, int offset, String text, AttributeSet attrs)
                throws BadLocationException {
            replace(fb, offset, 0, text, attrs);
        }

        @Override
        public void replace(FilterBypass fb, int offset, int length, String text, AttributeSet attrs)
                throws BadLocationException {
            String insert = text == null ? "" : text.replaceAll("[^0-9]", "");
            int room = maxLength - (fb.getDocument().getLength() - length);
            if (insert.length() > room) {
                insert = insert.substring(0, Math.max(0, room));
            }
            fb.replace(offset, length, insert, attrs);
        }
    }

    private RoundedCard buildRowsCard() {
        RoundedCard card = new RoundedCard(new BorderLayout(0, 10));
        card.padding(18, 18, 14, 18);

        JPanel top = Ui.clear(new BorderLayout(10, 6));
        JPanel titles = Ui.clear(new BorderLayout(0, 2));
        titles.add(Ui.eyebrow("Goal rows"), BorderLayout.NORTH);
        titles.add(rowSummary, BorderLayout.CENTER);
        top.add(titles, BorderLayout.WEST);

        JPanel tools = Ui.clear(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        JButton add = Ui.secondary("+  Add Row");
        add.setName("editor-add-row");
        add.addActionListener(e -> structural(draft::addRow));
        JButton fill = Ui.ghost("Fill All Combinations");
        fill.setName("editor-fill-rows");
        fill.setToolTipText("Append every input combination that is not listed yet");
        fill.addActionListener(e -> structural(draft::fillMissingRows));
        JButton clear = Ui.ghost("Clear");
        clear.addActionListener(e -> {
            if (draft.rowCount() == 0 || JOptionPane.showConfirmDialog(this, "Remove every goal row?",
                    "Clear Rows", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                structural(draft::clearRows);
            }
        });
        tools.add(add);
        tools.add(fill);
        tools.add(clear);
        top.add(tools, BorderLayout.EAST);
        top.add(Ui.dim("Click a pill to flip it. You only need the rows you want to test, in any order.", 11.5f),
                BorderLayout.SOUTH);

        JScrollPane scroll = Ui.clearScroll(table);
        card.add(top, BorderLayout.NORTH);
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    private RoundedCard buildFooter() {
        RoundedCard footer = new RoundedCard(new BorderLayout(12, 0));
        footer.padding(10, 16, 10, 12);
        JPanel left = Ui.clear(new FlowLayout(FlowLayout.LEFT, 10, 0));
        verifyChip.setName("editor-verify-status");
        problemLabel.setName("editor-problem");
        problemLabel.setFont(problemLabel.getFont().deriveFont(Font.BOLD, 12f));
        left.add(verifyChip);
        left.add(problemLabel);

        JPanel right = Ui.clear(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        testButton.setName("editor-test");
        testButton.setFocusable(false);
        testButton.addActionListener(e -> testLevel());
        uploadButton.setName("editor-upload");
        uploadButton.setFocusable(false);
        uploadButton.addActionListener(e -> upload());
        right.add(testButton);
        right.add(uploadButton);

        footer.add(left, BorderLayout.CENTER);
        footer.add(right, BorderLayout.EAST);
        return footer;
    }

    // ---------------------------------------------------------------- draft <-> controls

    private void loadControlsFromDraft() {
        loading = true;
        try {
            nameField.setText(draft.name());
            descriptionArea.setText(draft.description());
            inputSpinner.setValue(draft.inputCount());
            outputSpinner.setValue(draft.outputCount());
        } finally {
            loading = false;
        }
        rebuildLabels();
        loadLimitFields();
        table.rebuild();
        refreshStatus();
    }

    private void rebuildLabels() {
        inputLabelsPanel.removeAll();
        for (int i = 0; i < draft.inputCount(); i++) {
            int index = i;
            inputLabelsPanel.add(labelField(draft.inputLabels().get(i), "editor-input-label-" + i,
                    text -> draft.setInputLabel(index, text)));
        }
        outputLabelsPanel.removeAll();
        for (int i = 0; i < draft.outputCount(); i++) {
            int index = i;
            outputLabelsPanel.add(labelField(draft.outputLabels().get(i), "editor-output-label-" + i,
                    text -> draft.setOutputLabel(index, text)));
        }
        inputLabelsPanel.revalidate();
        outputLabelsPanel.revalidate();
        inputLabelsPanel.repaint();
        outputLabelsPanel.repaint();
    }

    private JTextField labelField(String value, String name, Consumer<String> setter) {
        JTextField field = new JTextField(value, 4);
        field.setName(name);
        field.setHorizontalAlignment(JTextField.CENTER);
        field.getDocument().addDocumentListener(onEdit(() -> {
            setter.accept(field.getText());
            // Header labels in the table follow the label text.
            table.rebuild();
        }));
        return field;
    }

    /** Runs a row-structure change, then rebuilds the table and status. */
    private void structural(Runnable change) {
        change.run();
        table.rebuild();
        draftChanged();
    }

    private void draftChanged() {
        refreshStatus();
    }

    private boolean isVerified() {
        return verifiedFingerprint != null && verifiedFingerprint.equals(draft.fingerprint())
                && draft.validate().isEmpty();
    }

    private void setProblem(String text, boolean error) {
        problemLabel.setText(text);
        Ui.foreground(problemLabel, error ? ThemePalette::error : ThemePalette::textDim);
    }

    private DocumentListener onEdit(Runnable action) {
        return new DocumentListener() {
            private void changed() {
                if (!loading) {
                    action.run();
                    draftChanged();
                }
            }

            @Override
            public void insertUpdate(DocumentEvent e) {
                changed();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                changed();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                changed();
            }
        };
    }

    // ---------------------------------------------------------------- actions

    private void testLevel() {
        List<String> problems = draft.validate();
        if (!problems.isEmpty()) {
            JOptionPane.showMessageDialog(this, String.join("\n", problems), "Fix these first",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        Level level = draft.toLevel();
        String shape = level.inputCount() + "x" + level.outputCount();
        onTest.accept(level, shape.equals(lastBoardShape) ? lastBoard : null);
    }

    private void newLevel() {
        int answer = JOptionPane.showConfirmDialog(this, "Start a new level? Unsaved changes are lost.",
                "New Level", JOptionPane.OK_CANCEL_OPTION);
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        LevelDraft fresh = new LevelDraft();
        fresh.addRow();
        fresh.addRow();
        replaceDraft(fresh);
        loadControlsFromDraft();
    }

    private void replaceDraft(LevelDraft source) {
        // The table holds a reference to `draft`, so copy into it rather than replacing it.
        draft.replaceWith(source);
        verifiedFingerprint = null;
        verifiedSolution = null;
        lastBoard = null;
        lastBoardShape = null;
    }

    private void saveDraft() {
        if (draft.name().isBlank()) {
            JOptionPane.showMessageDialog(this, "Give the level a name before saving.", "Save Draft",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            draftStore.save(draft.toLevel());
            setProblem("Draft \"" + draft.name().trim() + "\" saved.", false);
        } catch (LevelStoreException e) {
            JOptionPane.showMessageDialog(this, e.getMessage(), "Save Draft", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openDraft() {
        List<LevelDraftStore.DraftFile> drafts;
        try {
            drafts = draftStore.list();
        } catch (LevelStoreException e) {
            JOptionPane.showMessageDialog(this, e.getMessage(), "Open Draft", JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (drafts.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No saved drafts yet.", "Open Draft",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        JComboBox<LevelDraftStore.DraftFile> choice = new JComboBox<>(drafts.toArray(LevelDraftStore.DraftFile[]::new));
        int answer = JOptionPane.showConfirmDialog(this, choice, "Open Draft", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (answer != JOptionPane.OK_OPTION || choice.getSelectedItem() == null) {
            return;
        }
        try {
            Level level = draftStore.load((LevelDraftStore.DraftFile) choice.getSelectedItem());
            replaceDraft(LevelDraft.of(level));
            loadControlsFromDraft();
        } catch (LevelStoreException e) {
            JOptionPane.showMessageDialog(this, e.getMessage(), "Open Draft", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void upload() {
        UserSession session = sessionSupplier.get();
        if (session.isGuest()) {
            Frame owner = SwingUtilities.getWindowAncestor(this) instanceof Frame frame ? frame : null;
            UserSession signedIn = new LoginDialog(owner).showDialog();
            if (signedIn != null) {
                onSessionChanged.accept(signedIn);
            }
            refreshStatus();
            return;
        }
        if (!isVerified()) {
            refreshStatus();
            return;
        }
        Level level = draft.toLevel();
        CircuitState solution = verifiedSolution;
        uploadButton.setEnabled(false);
        setProblem("Uploading...", false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws LevelStoreException {
                onlineStore.publish(session, level, solution);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    refreshStatus();
                    setProblem("Uploaded \"" + level.name() + "\" to Online Levels!", false);
                    JOptionPane.showMessageDialog(LevelEditorPanel.this,
                            "\"" + level.name() + "\" is now live in Online Levels.", "Uploaded",
                            JOptionPane.INFORMATION_MESSAGE);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    refreshStatus();
                    String message = e.getCause() == null ? "Upload failed." : e.getCause().getMessage();
                    setProblem(message, true);
                    JOptionPane.showMessageDialog(LevelEditorPanel.this, message, "Upload",
                            JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    // ---------------------------------------------------------------- test hooks

    LevelDraft draft() {
        return draft;
    }

    boolean verified() {
        return isVerified();
    }
}
