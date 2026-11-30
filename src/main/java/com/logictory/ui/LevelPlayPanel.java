package com.logictory.ui;

import com.logictory.game.Circuit;
import com.logictory.game.CircuitState;
import com.logictory.game.GateType;
import com.logictory.level.Level;
import com.logictory.level.LevelCatalog;
import com.logictory.level.LevelChecker;
import com.logictory.level.ProgressStore;
import com.logictory.ui.freeplay.CircuitCanvas;
import com.logictory.ui.freeplay.GatePainter;
import com.logictory.ui.freeplay.GatePalette;
import com.logictory.ui.freeplay.WireStyle;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Plays a campaign level on the same circuit board used by freeplay. */
public final class LevelPlayPanel extends JPanel {
    private static final Color SIDE_BG = new Color(0x2a2c34);
    private static final Color GREEN = new Color(0x5fd07a);
    private static final Color CORAL = new Color(0xe88770);

    private final Circuit circuit = new Circuit();
    private final CircuitCanvas canvas = new CircuitCanvas(circuit);
    private final ProgressStore progress;
    private final Runnable onBack;
    private final Runnable onProgressChanged;

    private final JLabel titleLabel = new JLabel();
    private final JLabel nameLabel = new JLabel();
    private final JLabel mappingLabel = new JLabel();
    private final JLabel statusLabel = new JLabel(" ");
    private final JPanel goalHost = new JPanel(new BorderLayout());
    private final JButton testButton = new JButton("Test Circuit");
    private final JButton nextButton = new JButton("Next Level");
    private final JButton resetButton = new JButton("Reset");

    private Level level;
    private List<Integer> inputIds = List.of();
    private List<Integer> outputIds = List.of();
    private LevelGoalTable goalTable;

    public LevelPlayPanel(Runnable onBack, ProgressStore progress, Runnable onProgressChanged) {
        this.onBack = onBack;
        this.progress = progress;
        this.onProgressChanged = onProgressChanged;

        setLayout(new BorderLayout());
        setBackground(GatePainter.BG);

        add(buildHeader(), BorderLayout.NORTH);
        add(buildPalette(), BorderLayout.WEST);
        add(canvas, BorderLayout.CENTER);
        add(buildSidePanel(), BorderLayout.EAST);
        add(buildStatusBar(), BorderLayout.SOUTH);

        canvas.setStatusSink(statusLabel::setText);
        canvas.setWireStyle(WireStyle.SQUARE);
    }

    public void open(Level level) {
        this.level = level;
        titleLabel.setText(level.category().displayName().toUpperCase()
                + "  /  LEVEL " + level.displayNumber());
        nameLabel.setText(level.name());
        mappingLabel.setText("<html><div style='width: 240px'>Inputs top to bottom: <b>"
                + String.join(", ", level.inputLabels())
                + "</b><br>Outputs top to bottom: <b>"
                + String.join(", ", level.outputLabels()) + "</b></div></html>");
        resetLevel();
        canvas.fitView();
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(14, 0));
        header.setBackground(GatePainter.BG);
        header.setBorder(new EmptyBorder(12, 16, 8, 16));

        JButton back = new JButton("\u2190  Levels");
        back.setName("level-play-back");
        back.setFocusable(false);
        back.addActionListener(event -> onBack.run());

        JPanel titles = new JPanel(new BorderLayout(0, 2));
        titles.setOpaque(false);
        titleLabel.setForeground(GatePainter.ACCENT);
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 10f));
        nameLabel.setForeground(GatePainter.TEXT);
        nameLabel.setFont(nameLabel.getFont().deriveFont(Font.BOLD, 22f));
        titles.add(titleLabel, BorderLayout.NORTH);
        titles.add(nameLabel, BorderLayout.CENTER);

        resetButton.setFocusable(false);
        resetButton.addActionListener(event -> resetLevel());

        header.add(back, BorderLayout.WEST);
        header.add(titles, BorderLayout.CENTER);
        header.add(resetButton, BorderLayout.EAST);
        return header;
    }

    private JScrollPane buildPalette() {
        GatePalette palette = new GatePalette(canvas, List.of(
                GateType.NOT, GateType.AND, GateType.OR, GateType.NAND,
                GateType.NOR, GateType.XOR, GateType.XNOR));
        JScrollPane scroll = new JScrollPane(palette);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(palette.getBackground());
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    private JPanel buildSidePanel() {
        JPanel side = new JPanel(new BorderLayout(0, 12));
        side.setBackground(SIDE_BG);
        side.setPreferredSize(new Dimension(310, 0));
        side.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, GatePainter.BORDER),
                new EmptyBorder(16, 16, 16, 16)));

        JPanel details = new JPanel(new BorderLayout(0, 10));
        details.setOpaque(false);
        JLabel eyebrow = new JLabel("OBJECTIVE");
        eyebrow.setForeground(GatePainter.ACCENT);
        eyebrow.setFont(eyebrow.getFont().deriveFont(Font.BOLD, 9f));
        mappingLabel.setForeground(GatePainter.TEXT_DIM);
        mappingLabel.setFont(mappingLabel.getFont().deriveFont(Font.PLAIN, 11f));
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
        testButton.setName("level-test");
        testButton.setFocusable(false);
        testButton.addActionListener(event -> testCircuit());
        nextButton.setName("level-next");
        nextButton.setFocusable(false);
        nextButton.setEnabled(false);
        nextButton.addActionListener(event -> openNext());
        actions.add(testButton);
        actions.add(nextButton);

        side.add(body, BorderLayout.CENTER);
        side.add(actions, BorderLayout.SOUTH);
        return side;
    }

    private JPanel buildStatusBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(GatePainter.BG);
        bar.setBorder(new EmptyBorder(6, 16, 8, 16));
        statusLabel.setForeground(GatePainter.TEXT_DIM);
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.PLAIN, 11f));
        JLabel keys = new JLabel("Drag gates from the palette  \u2022  drag output \u2192 input to wire",
                SwingConstants.RIGHT);
        keys.setForeground(GatePainter.TEXT_DIM);
        keys.setFont(keys.getFont().deriveFont(Font.PLAIN, 11f));
        bar.add(statusLabel, BorderLayout.WEST);
        bar.add(keys, BorderLayout.EAST);
        return bar;
    }

    private void resetLevel() {
        if (level == null) {
            return;
        }
        List<CircuitState.GateState> gates = new ArrayList<>();
        List<Integer> inputs = new ArrayList<>();
        List<Integer> outputs = new ArrayList<>();
        int id = 1;
        for (int i = 0; i < level.inputCount(); i++) {
            gates.add(new CircuitState.GateState(id, GateType.INPUT, 90, 90 + i * 100, false));
            inputs.add(id++);
        }
        for (int i = 0; i < level.outputCount(); i++) {
            gates.add(new CircuitState.GateState(id, GateType.OUTPUT, 650, 110 + i * 100, false));
            outputs.add(id++);
        }
        inputIds = List.copyOf(inputs);
        outputIds = List.copyOf(outputs);
        canvas.loadState(new CircuitState(gates, List.of(), id));

        goalTable = new LevelGoalTable(level);
        goalHost.removeAll();
        goalHost.add(goalTable, BorderLayout.NORTH);
        goalHost.revalidate();
        goalHost.repaint();

        nextButton.setEnabled(false);
        testButton.setEnabled(true);
        statusLabel.setForeground(GatePainter.TEXT_DIM);
        statusLabel.setText("Wire the logic gates, then test your circuit.");
        canvas.focusCanvas();
    }

    private void testCircuit() {
        LevelChecker.Result result = LevelChecker.check(circuit, level, inputIds, outputIds);
        canvas.repaint();
        if (result.solved()) {
            goalTable.highlightRow(-1);
            statusLabel.setForeground(GREEN);
            statusLabel.setText("Level cleared! All goal rows match.");
            nextButton.setEnabled(LevelCatalog.next(level) != null);
            try {
                progress.complete(level);
            } catch (IOException e) {
                statusLabel.setForeground(CORAL);
                statusLabel.setText("Cleared, but progress could not be saved: " + e.getMessage());
            }
            onProgressChanged.run();
        } else {
            goalTable.highlightRow(result.failedMask());
            statusLabel.setForeground(CORAL);
            statusLabel.setText(result.message());
        }
    }

    private void openNext() {
        Level next = LevelCatalog.next(level);
        if (next == null) {
            return;
        }
        open(next);
    }
}
