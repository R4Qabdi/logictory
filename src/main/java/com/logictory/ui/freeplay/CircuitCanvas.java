package com.logictory.ui.freeplay;

import com.logictory.game.Circuit;
import com.logictory.game.CircuitSimulator;
import com.logictory.game.CircuitState;
import com.logictory.game.Gate;
import com.logictory.game.GateType;
import com.logictory.game.Wire;
import com.logictory.level.GateLimits;
import com.logictory.prefs.AppPreferences;

import javax.swing.AbstractAction;
import javax.swing.InputMap;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.HeadlessException;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.event.WindowFocusListener;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/**
 * Interactive circuit editor used by both freeplay and level play: drag gates around, wire
 * outputs to inputs, toggle inputs, select, copy/paste, undo/redo and pan/zoom.
 *
 * <h2>Responsibilities</h2>
 * <ul>
 *   <li>Editing the {@link Circuit} it was constructed with (the circuit is owned by the caller
 *       and mutated in place).</li>
 *   <li>Re-running the {@link CircuitSimulator} after every change and reporting a one-line
 *       status (zoom, stability, selection) through the {@linkplain #setStatusSink status sink}.</li>
 *   <li>Notifying the host through the {@linkplain #setEditStateListener edit-state listener}
 *       whenever undo/redo, selection or clipboard availability may have changed, so menus and
 *       buttons can be enabled or disabled.</li>
 *   <li>Painting the grid, wires (routed by {@link WireRouter}) and gates (drawn by
 *       {@link GatePainter}).</li>
 * </ul>
 *
 * <h2>Coordinate systems</h2>
 * All circuit geometry (gate positions, ports, wire paths, the marquee, the paste cursor) lives
 * in <em>world</em> coordinates. Mouse events arrive in <em>screen</em> (component) pixels. The
 * view transform is {@code screen = world * zoom + pan}; {@code screenToWorld} is its
 * inverse. While painting, the grid is drawn in screen space (so lines stay one pixel wide) and
 * everything else is drawn after applying the transform to the {@link Graphics2D}. Stroke
 * widths are therefore divided by {@code zoom} to keep a constant on-screen thickness.
 *
 * <h2>Interaction modes</h2>
 * A mouse press decides which gesture is active until release; at most one is active at a time:
 * <ul>
 *   <li><b>Panning</b> - middle button, or left button while Space is held.</li>
 *   <li><b>Wiring</b> - press on an output port, release on another gate's input port.
 *       Pressing an <em>input</em> port that already has a wire disconnects it instead.</li>
 *   <li><b>Gate drag</b> - press on a gate body. Moves every selected gate. A press and release
 *       without movement is a click: it narrows the selection to that gate and, if it was the
 *       only selected item, toggles an INPUT gate.</li>
 *   <li><b>Marquee</b> - press on empty space; selects every gate and wire touching the box.</li>
 * </ul>
 * Pressing on a wire selects it without starting a gesture. Shift or Ctrl makes selection
 * additive (toggle). Escape cancels the current gesture, reverts any partial edit and clears
 * the selection. Independently of the mouse, a gate dragged in from the {@link GatePalette}
 * is shown as a translucent "ghost" until dropped.
 *
 * <h2>Undo model</h2>
 * Undo is snapshot based (see {@link UndoHistory}). Each edit calls {@code beginMutation()}
 * before touching the circuit and {@code commitMutation()} afterwards; a gate drag begins on
 * press and commits on release, so a whole drag is one undo step. Unchanged boards never
 * produce an undo step.
 */
public final class CircuitCanvas extends JPanel {

    // ================================================================ constants

    /** Grid spacing and snap granularity, in world units. */
    private static final int GRID = 10;
    /** Every n-th grid line is drawn as a major line. */
    private static final int MAJOR_GRID_EVERY = 5;
    private static final int MAJOR_GRID = GRID * MAJOR_GRID_EVERY;
    /** Minor grid lines are skipped once they would be closer than this many screen pixels. */
    private static final double MIN_MINOR_GRID_PIXELS = 5;

    private static final double MIN_ZOOM = 0.35;
    private static final double MAX_ZOOM = 3.0;
    /** Zoom factor of one wheel notch or one zoom-in/out command. */
    private static final double ZOOM_STEP = 1.1;
    private static final double DEFAULT_ZOOM = 1.0;
    private static final double DEFAULT_PAN_X = 60;
    private static final double DEFAULT_PAN_Y = 40;
    /** Total padding (world units, split over both sides) added around the content by {@link #fitView()}. */
    private static final double FIT_MARGIN = 80;

    /** How close (world units) the cursor must be to a port centre to hit it. */
    private static final double PORT_HIT_RADIUS = 9.0;
    /** A marquee smaller than this in both directions counts as a plain click on empty space. */
    private static final double MARQUEE_CLICK_SIZE = 3;
    /** Offset step for successive pastes when the cursor position is unknown. */
    private static final int PASTE_OFFSET = GRID * 2;

    private static final int PREFERRED_WIDTH = 900;
    private static final int PREFERRED_HEIGHT = 620;

    /** Wire stroke width in screen pixels; selected wires are drawn thicker. */
    private static final double WIRE_WIDTH = 2.4;
    private static final float SELECTED_WIRE_SCALE = 1.5f;
    /** Translucent accent fill of the selection marquee. */
    private static final double MARQUEE_STROKE = 1.2;
    private static final float[] MARQUEE_DASH = {6, 4};
    private static final double WIRING_PREVIEW_STROKE = 2.0;
    private static final float[] WIRING_PREVIEW_DASH = {8, 6};
    private static final float DASH_MITER_LIMIT = 10f;
    /** Opacity of the palette drag ghost. */
    private static final float GHOST_ALPHA = 0.55f;

    private static final Consumer<String> NO_STATUS_SINK = message -> {
    };
    private static final Runnable NO_EDIT_STATE_LISTENER = () -> {
    };

    // ================================================================ model and collaborators

    private final Circuit circuit;
    private final WireRouter router;
    private final UndoHistory history;
    private Consumer<String> statusSink = NO_STATUS_SINK;
    private Runnable editStateListener = NO_EDIT_STATE_LISTENER;
    /** Result of the last simulation run; {@code false} means a feedback loop did not settle. */
    private boolean stable = true;

    // ================================================================ view state

    // Current view transform: screen = world * zoom + pan.
    private double zoom = DEFAULT_ZOOM;
    private double panX = DEFAULT_PAN_X;
    private double panY = DEFAULT_PAN_Y;
    /** While true the view re-fits itself on resize; any manual pan/zoom turns it off. */
    private boolean autoFit = true;
    private boolean showGrid = true;
    private boolean snapToGrid = true;

    // World-space rectangle currently on screen, recomputed at the start of every paint and
    // used to cull off-screen gates, wires and grid lines.
    private double visibleLeft;
    private double visibleTop;
    private double visibleRight;
    private double visibleBottom;

    // ================================================================ selection and hover

    // Insertion-ordered so summaries and drag origins are stable.
    private final Set<Gate> selectedGates = new LinkedHashSet<>();
    private final Set<Wire> selectedWires = new LinkedHashSet<>();

    /** Port under the mouse (highlighted while painting), or {@code null}. */
    private PortHit hover;
    /** Last known mouse position in world coordinates; paste targets it. {@code null} until the mouse is seen. */
    private Point2D cursorWorld;

    // ================================================================ gesture state (at most one active)

    /** Active gate drag, or {@code null}. */
    private GateDrag gateDrag;
    /** Output gate a new wire is being dragged from, or {@code null}. */
    private Gate wiringSource;
    /** Current free end of the wire being dragged. */
    private Point2D wiringPoint;
    /** Active rubber-band selection, or {@code null}. */
    private Marquee marquee;

    // Panning: the screen point where the pan began and the pan offset at that moment.
    private boolean panning;
    private Point panAnchor;
    private double panStartX;
    private double panStartY;
    /** Space is held, so a left drag pans instead of editing. */
    private boolean spaceDown;

    // Palette drag-and-drop preview: gate type being dragged in and its top-left in world space.
    private GateType ghostType;
    private Point2D ghostPoint;

    /** Resets hold-space panning when the window loses focus (e.g. Alt+Tab while Space is down). */
    private final WindowFocusListener windowFocusListener = new WindowAdapter() {
        @Override
        public void windowLostFocus(WindowEvent e) {
            // Do not leave the board stuck in pan mode after Alt+Tab.
            spaceDown = false;
            panning = false;
            updateCursor();
        }
    };

    // ================================================================ clipboard

    /** Copied gates and the wires between them (gate ids refer to the copied gates), or {@code null}. */
    private CircuitState clipboard;

    // ================================================================ fixed level pins

    /**
     * Gates a level fixes on the board (its INPUT and OUTPUT gates), by id, with the name
     * shown under each. They can be moved and wired but not deleted, cut or copied. While any
     * are set, pasting also drops INPUT/OUTPUT gates so no extra pins can be added.
     */
    private Map<Integer, String> fixedGates = Map.of();
    /** Number of cursor-less pastes since the last copy; each one is offset a bit further. */
    private int pasteSerial;
    /** Which gates may be placed, and how many; enforced on palette drops and pastes. */
    private GateLimits gateLimits = GateLimits.none();

    // ================================================================ construction and lifecycle

    /**
     * Creates an editor for {@code circuit}. The circuit is edited in place; it is not simulated
     * until {@link #refreshSimulation()} or the first edit.
     */
    public CircuitCanvas(Circuit circuit) {
        this.circuit = circuit;
        this.router = new WireRouter(circuit);
        this.history = new UndoHistory(circuit);
        com.logictory.ui.theme.ThemeManager.style(this, c -> c.setBackground(GatePainter.bg()));
        setOpaque(true);
        setFocusable(true);
        installMouseListeners();
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (autoFit) {
                    fitView();
                }
            }
        });
        installKeyBindings();
    }

    private void installMouseListeners() {
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                handlePressed(e);
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                handleDragged(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                handleReleased(e);
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                handleMoved(e);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                setHover(null);
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(this::handleWheel);
    }

    /** Registers the window focus listener once the canvas is part of a window. */
    @Override
    public void addNotify() {
        super.addNotify();
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window == null) {
            return;
        }
        // Remove first so repeated addNotify calls never register the listener twice.
        window.removeWindowFocusListener(windowFocusListener);
        window.addWindowFocusListener(windowFocusListener);
    }

    /** Unregisters the window focus listener before the canvas leaves its window. */
    @Override
    public void removeNotify() {
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window != null) {
            window.removeWindowFocusListener(windowFocusListener);
        }
        super.removeNotify();
    }

    /** Gives the board keyboard focus so shortcuts (and hold-space panning) work immediately. */
    public void focusCanvas() {
        requestFocusInWindow();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(PREFERRED_WIDTH, PREFERRED_HEIGHT);
    }

    // ================================================================ host wiring and settings

    /** Sets where status-bar text is sent and immediately publishes the current status. */
    public void setStatusSink(Consumer<String> sink) {
        this.statusSink = sink;
        updateStatus();
    }

    /**
     * Sets the callback run whenever undo/redo, selection or clipboard state may have changed,
     * and runs it once immediately. {@code null} removes the listener.
     */
    public void setEditStateListener(Runnable listener) {
        this.editStateListener = listener == null ? NO_EDIT_STATE_LISTENER : listener;
        editStateListener.run();
    }

    /** Changes how wires are routed and drawn. */
    public void setWireStyle(WireStyle style) {
        router.setStyle(style);
        repaint();
    }

    /** Returns the current wire routing style. */
    public WireStyle wireStyle() {
        return router.style();
    }

    /** Applies the persisted preferences to this board. */
    public void applyPreferences(AppPreferences preferences) {
        setWireStyle(preferences.wireStyle());
        showGrid = preferences.showGrid();
        snapToGrid = preferences.snapToGrid();
        repaint();
    }

    /** Returns whether the background grid is drawn. */
    public boolean showGrid() {
        return showGrid;
    }

    /** Returns whether placed and moved gates snap to the grid. */
    public boolean snapToGrid() {
        return snapToGrid;
    }

    /** Re-simulates the circuit and updates the status (stable vs. feedback loop). */
    public void refreshSimulation() {
        stable = CircuitSimulator.simulate(circuit);
        updateStatus();
    }

    // ================================================================ edit state queries

    /** Returns whether there is an edit to undo. */
    public boolean canUndo() {
        return history.canUndo();
    }

    /** Returns whether there is an undone edit to redo. */
    public boolean canRedo() {
        return history.canRedo();
    }

    /** Returns whether any gate or wire is selected. */
    public boolean hasSelection() {
        return !selectedGates.isEmpty() || !selectedWires.isEmpty();
    }

    /** Returns whether at least one copyable gate is selected (only gates can be copied; fixed pins cannot). */
    public boolean hasGateSelection() {
        return selectedGates.stream().anyMatch(gate -> !isFixed(gate));
    }

    /**
     * Marks gates as fixed level pins (see {@link #fixedGates}) and sets the labels drawn
     * under them. Pass an empty map to lift the restriction.
     */
    public void setFixedGates(Map<Integer, String> labelsById) {
        fixedGates = Map.copyOf(labelsById);
        updateStatus();
        repaint();
    }

    /** Whether {@code gate} is a fixed level pin. */
    public boolean isFixed(Gate gate) {
        return fixedGates.containsKey(gate.id());
    }

    /** Sets the gate limits enforced when gates are dropped or pasted ({@link GateLimits#none()} lifts them). */
    public void setGateLimits(GateLimits limits) {
        gateLimits = limits == null ? GateLimits.none() : limits;
        editStateListener.run();
    }

    /** Whether the current gate limits allow {@code type} at all. */
    public boolean allowsGate(GateType type) {
        return gateLimits.allows(type);
    }

    /** How many more gates of {@code type} may be placed, or {@link Integer#MAX_VALUE} if unlimited. */
    public int remainingGates(GateType type) {
        return gateLimits.remaining(type, GateLimits.count(circuit).getOrDefault(type, 0));
    }

    /** Explains in the status bar why a gate cannot be added. */
    private void reportLimit(GateType type) {
        Integer max = gateLimits.limit(type);
        statusSink.accept(max == null || max == 0
                ? type.displayName() + " gates are not allowed in this level."
                : "No " + type.displayName() + " gates left: this level allows " + max + ".");
    }

    /** Forgets the undo history so undo cannot step back past the current board (used when a level starts). */
    public void clearHistory() {
        history.clear();
        updateStatus();
    }

    /** Returns whether the clipboard holds at least one gate. */
    public boolean hasClipboard() {
        return clipboard != null && !clipboard.gates().isEmpty();
    }

    // ================================================================ palette drag and drop

    /**
     * Starts showing a ghost of {@code type} under the pointer while it is dragged from the palette.
     *
     * @param canvasPoint pointer position in this component's coordinates
     */
    public void beginPaletteDrag(GateType type, Point canvasPoint) {
        requestFocusInWindow();
        if (remainingGates(type) <= 0) {
            reportLimit(type);
            return;
        }
        ghostType = type;
        ghostPoint = gateOriginCenteredAt(screenToWorld(canvasPoint));
        repaint();
    }

    /** Moves the palette ghost; ignored if no palette drag is active. */
    public void updatePaletteDrag(Point canvasPoint) {
        if (ghostType == null) {
            return;
        }
        ghostPoint = gateOriginCenteredAt(screenToWorld(canvasPoint));
        repaint();
    }

    /**
     * Ends a palette drag. If the pointer is over the board, a gate is added there (centred on
     * the pointer, snapped) and becomes the only selection; otherwise the drag is just cancelled.
     */
    public void endPaletteDrag(Point canvasPoint) {
        if (ghostType == null) {
            return;
        }
        if (contains(canvasPoint)) {
            Point2D origin = gateOriginCenteredAt(screenToWorld(canvasPoint));
            beginMutation();
            Gate gate = circuit.addGate(ghostType, snap(origin.getX()), snap(origin.getY()));
            clearSelection();
            selectedGates.add(gate);
            finishEdit();
        }
        ghostType = null;
        ghostPoint = null;
        repaint();
    }

    /** Converts a pointer position into the top-left corner of a gate centred on it. */
    private static Point2D gateOriginCenteredAt(Point2D center) {
        return new Point2D.Double(center.getX() - Gate.WIDTH / 2.0,
                center.getY() - Gate.HEIGHT / 2.0);
    }

    // ================================================================ editing commands

    /** Removes every gate and wire, except fixed level pins. Undoable; does nothing on an empty board. */
    public void clearBoard() {
        if (circuit.gates().isEmpty() && circuit.wires().isEmpty()) {
            return;
        }
        beginMutation();
        if (fixedGates.isEmpty()) {
            circuit.clear();
        } else {
            for (Wire wire : new ArrayList<>(circuit.wires())) {
                circuit.disconnect(wire);
            }
            for (Gate gate : new ArrayList<>(circuit.gates())) {
                if (!isFixed(gate)) {
                    circuit.removeGate(gate);
                }
            }
        }
        clearSelection();
        finishEdit();
    }

    /** Replaces the board with a schematic snapshot. The change can be undone. */
    public void loadState(CircuitState state) {
        cancelInteraction();
        beginMutation();
        circuit.restore(state);
        clearSelection();
        finishEdit();
        fitView();
    }

    /**
     * Deletes the selected gates (with their wires) and the selected wires. Fixed level pins
     * are skipped and stay selected. Undoable.
     */
    public void deleteSelection() {
        if (!hasSelection()) {
            return;
        }
        List<Gate> gates = new ArrayList<>();
        List<Gate> kept = new ArrayList<>();
        for (Gate gate : selectedGates) {
            (isFixed(gate) ? kept : gates).add(gate);
        }
        List<Wire> wires = new ArrayList<>(selectedWires);
        if (gates.isEmpty() && wires.isEmpty()) {
            statusSink.accept("The level's inputs and outputs can be moved, but not deleted.");
            return;
        }
        beginMutation();
        clearSelection();
        selectedGates.addAll(kept);
        for (Gate gate : gates) {
            circuit.removeGate(gate);
        }
        // Wires attached to removed gates are already gone; disconnecting them again is harmless.
        for (Wire wire : wires) {
            circuit.disconnect(wire);
        }
        finishEdit();
    }

    /** Selects every gate and wire on the board. */
    public void selectAll() {
        selectedGates.clear();
        selectedWires.clear();
        selectedGates.addAll(circuit.gates());
        selectedWires.addAll(circuit.wires());
        selectionChanged();
    }

    private void clearSelection() {
        selectedGates.clear();
        selectedWires.clear();
    }

    // ================================================================ undo / redo

    /** Reverts the most recent edit, if any. */
    public void undo() {
        CircuitState state = history.undo();
        if (state != null) {
            restoreState(state);
        }
    }

    /** Re-applies the most recently undone edit, if any. */
    public void redo() {
        CircuitState state = history.redo();
        if (state != null) {
            restoreState(state);
        }
    }

    /** Marks the start of an edit; snapshots the board unless an edit is already in progress. */
    private void beginMutation() {
        history.begin();
    }

    /** Marks the end of an edit and records an undo step if the board changed. */
    private void commitMutation() {
        if (history.commit()) {
            updateStatus();
        }
    }

    /** Applies an undo/redo snapshot, dropping the selection and any gesture in progress. */
    private void restoreState(CircuitState state) {
        circuit.restore(state);
        clearSelection();
        cancelInteraction();
        circuitChanged();
        repaint();
    }

    /** Reverts an in-progress gesture (for example a drag cancelled with Escape). */
    private void revertPending() {
        if (history.revertPending()) {
            circuitChanged();
        }
    }

    /** Re-routes wires and re-simulates after the circuit was modified. */
    private void circuitChanged() {
        router.invalidate();
        refreshSimulation();
    }

    /** Common tail of every discrete edit: refresh derived state, record undo, repaint. */
    private void finishEdit() {
        circuitChanged();
        commitMutation();
        repaint();
    }

    // ================================================================ clipboard

    /** Copies the selected gates and the wires between them. Wires to unselected gates are left out. */
    public void copySelection() {
        CircuitState selected = selectedState();
        if (selected == null) {
            if (!selectedGates.isEmpty()) {
                statusSink.accept("The level's inputs and outputs can be moved, but not cut or copied.");
            }
            return;
        }
        setClipboard(selected);
    }

    /** Puts a whole schematic on the clipboard, ready to paste. */
    public void copyState(CircuitState state) {
        setClipboard(state);
    }

    private void setClipboard(CircuitState state) {
        clipboard = state;
        pasteSerial = 0;
        updateStatus();
    }

    /**
     * Returns a standalone snapshot of the selected gates and the wires between them, or
     * {@code null} if no gate is selected. Gate ids are kept; {@code nextId} is one past the
     * highest selected id.
     */
    public CircuitState selectedState() {
        if (!hasGateSelection()) {
            return null;
        }
        return snapshotOf(selectedGates::contains);
    }

    /**
     * Snapshot of the gates matching {@code include} (never fixed level pins) and the wires
     * between them. Gate ids are kept; {@code nextId} is one past the highest included id.
     */
    private CircuitState snapshotOf(java.util.function.Predicate<Gate> include) {
        List<CircuitState.GateState> gates = new ArrayList<>();
        Set<Integer> ids = new LinkedHashSet<>();
        int nextId = 1;
        // Iterate the circuit (not the selection) so the copy keeps the board's z-order.
        for (Gate gate : circuit.gates()) {
            if (include.test(gate) && !isFixed(gate)) {
                gates.add(new CircuitState.GateState(
                        gate.id(), gate.type(), gate.x(), gate.y(), gate.output()));
                ids.add(gate.id());
                nextId = Math.max(nextId, gate.id() + 1);
            }
        }
        List<Wire> wires = new ArrayList<>();
        for (Wire wire : circuit.wires()) {
            if (ids.contains(wire.sourceId()) && ids.contains(wire.targetId())) {
                wires.add(wire);
            }
        }
        return new CircuitState(gates, wires, nextId);
    }

    /**
     * Returns what a new schematic should contain: the selection if there is one, else the
     * whole board. Fixed level pins are never included.
     */
    public CircuitState schematicState() {
        CircuitState selected = selectedState();
        return selected == null ? snapshotOf(gate -> true) : selected;
    }

    /** Copies the selected gates, then deletes the selection (fixed level pins are left in place). */
    public void cutSelection() {
        if (!hasSelection()) {
            return;
        }
        if (selectedWires.isEmpty() && !hasGateSelection()) {
            statusSink.accept("The level's inputs and outputs can be moved, but not cut or copied.");
            return;
        }
        copySelection();
        deleteSelection();
    }

    /** Pastes the clipboard centred on the mouse (or offset from the original if the mouse was never seen). */
    public void pasteClipboard() {
        if (!hasClipboard()) {
            return;
        }
        pasteClipboardAt(cursorWorld);
    }

    /**
     * Pastes the clipboard as new gates (fresh ids) and selects them. Undoable.
     *
     * @param cursor world point to centre the pasted group on, or {@code null} to place it at
     *               the original position shifted diagonally by a growing offset per paste
     */
    void pasteClipboardAt(Point2D cursor) {
        if (!pasteFitsLimits()) {
            return;
        }
        beginMutation();
        clearSelection();
        double offsetX;
        double offsetY;
        if (cursor == null) {
            int offset = PASTE_OFFSET * ++pasteSerial;
            offsetX = offset;
            offsetY = offset;
        } else {
            Rectangle2D bounds = gateBounds(clipboard.gates(),
                    CircuitState.GateState::x, CircuitState.GateState::y);
            offsetX = cursor.getX() - bounds.getCenterX();
            offsetY = cursor.getY() - bounds.getCenterY();
        }
        // New gates get new ids, so wires are re-targeted through old-id -> new-gate.
        Map<Integer, Gate> remapped = new HashMap<>();
        for (CircuitState.GateState gateState : clipboard.gates()) {
            if (!fixedGates.isEmpty()
                    && (gateState.type() == GateType.INPUT || gateState.type() == GateType.OUTPUT)) {
                // Levels have a fixed set of pins; pasted INPUT/OUTPUT gates are dropped.
                continue;
            }
            Gate gate = circuit.addGate(gateState.type(),
                    snap(gateState.x() + offsetX), snap(gateState.y() + offsetY));
            gate.setOutput(gateState.output());
            remapped.put(gateState.id(), gate);
            selectedGates.add(gate);
        }
        for (Wire wire : clipboard.wires()) {
            Gate source = remapped.get(wire.sourceId());
            Gate target = remapped.get(wire.targetId());
            if (source != null && target != null) {
                circuit.connect(source.id(), target.id(), wire.targetPort());
            }
        }
        finishEdit();
    }

    /** Whether pasting the clipboard keeps every gate type within its limit; reports the first that does not. */
    private boolean pasteFitsLimits() {
        if (gateLimits.isEmpty()) {
            return true;
        }
        Map<GateType, Integer> pasted = new HashMap<>();
        for (CircuitState.GateState gateState : clipboard.gates()) {
            pasted.merge(gateState.type(), 1, Integer::sum);
        }
        for (Map.Entry<GateType, Integer> entry : pasted.entrySet()) {
            GateType type = entry.getKey();
            if (type == GateType.INPUT || type == GateType.OUTPUT) {
                continue;
            }
            int remaining = remainingGates(type);
            if (entry.getValue() > remaining) {
                Integer max = gateLimits.limit(type);
                statusSink.accept(max == 0
                        ? "Can't paste: " + type.displayName() + " gates are not allowed in this level."
                        : "Can't paste: it has " + entry.getValue() + " " + type.displayName()
                        + " gates but only " + remaining + " more fit (limit " + max + ").");
                return false;
            }
        }
        return true;
    }

    // ================================================================ view transform

    /** Restores the default zoom and pan and turns off auto-fit. */
    public void resetView() {
        autoFit = false;
        zoom = DEFAULT_ZOOM;
        panX = DEFAULT_PAN_X;
        panY = DEFAULT_PAN_Y;
        updateStatus();
        repaint();
    }

    /** Zooms in one step around the centre of the board. */
    public void zoomIn() {
        zoomAt(ZOOM_STEP, viewCenter());
    }

    /** Zooms out one step around the centre of the board. */
    public void zoomOut() {
        zoomAt(1 / ZOOM_STEP, viewCenter());
    }

    /**
     * Zooms/pans so every gate is visible with a small margin, and keeps doing so on resize until
     * the user pans or zooms manually. Falls back to {@link #resetView()} on an empty board.
     */
    public void fitView() {
        autoFit = true;
        if (getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        if (circuit.gates().isEmpty()) {
            resetView();
            return;
        }
        Rectangle2D content = gateBounds(circuit.gates(), Gate::x, Gate::y);
        double contentWidth = Math.max(1, content.getWidth()) + FIT_MARGIN;
        double contentHeight = Math.max(1, content.getHeight()) + FIT_MARGIN;
        zoom = clampZoom(Math.min(getWidth() / contentWidth, getHeight() / contentHeight));
        // Put the content centre in the middle of the component.
        panX = getWidth() / 2.0 - content.getCenterX() * zoom;
        panY = getHeight() / 2.0 - content.getCenterY() * zoom;
        updateStatus();
        repaint();
    }

    /** Multiplies the zoom by {@code factor} while keeping the world point under {@code anchor} fixed on screen. */
    private void zoomAt(double factor, Point anchor) {
        autoFit = false;
        Point2D before = screenToWorld(anchor);
        double newZoom = clampZoom(zoom * factor);
        if (newZoom == zoom) {
            return;
        }
        zoom = newZoom;
        // Solve anchor = before * zoom + pan for the new pan.
        panX = anchor.x - before.getX() * zoom;
        panY = anchor.y - before.getY() * zoom;
        updateStatus();
        repaint();
    }

    private static double clampZoom(double value) {
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, value));
    }

    private Point viewCenter() {
        return new Point(getWidth() / 2, getHeight() / 2);
    }

    /** Inverse of the view transform: component pixels to world coordinates. */
    private Point2D screenToWorld(Point p) {
        return new Point2D.Double((p.x - panX) / zoom, (p.y - panY) / zoom);
    }

    /** Rounds a world coordinate to whole units and, if enabled, to the nearest grid line. */
    private int snap(double value) {
        int rounded = (int) Math.round(value);
        return snapToGrid ? Math.round(rounded / (float) GRID) * GRID : rounded;
    }

    /**
     * Bounding box (world units) of gates given by their top-left corners, including the full
     * gate size. {@code items} must not be empty.
     */
    private static <T> Rectangle2D gateBounds(Collection<T> items, ToIntFunction<T> x, ToIntFunction<T> y) {
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (T item : items) {
            minX = Math.min(minX, x.applyAsInt(item));
            minY = Math.min(minY, y.applyAsInt(item));
            maxX = Math.max(maxX, x.applyAsInt(item) + Gate.WIDTH);
            maxY = Math.max(maxY, y.applyAsInt(item) + Gate.HEIGHT);
        }
        return new Rectangle2D.Double(minX, minY, maxX - minX, maxY - minY);
    }

    // ================================================================ mouse: press

    private void handlePressed(MouseEvent e) {
        requestFocusInWindow();
        Point2D world = screenToWorld(e.getPoint());
        cursorWorld = world;

        if (SwingUtilities.isMiddleMouseButton(e) || (spaceDown && SwingUtilities.isLeftMouseButton(e))) {
            beginPan(e.getPoint());
            return;
        }
        if (!SwingUtilities.isLeftMouseButton(e)) {
            return;
        }

        boolean additive = e.isShiftDown() || e.isControlDown();
        // Hit-test priority: ports sit on gate edges, so they win over gate bodies;
        // gates are drawn above wires, so they win over wires; anything else is empty space.
        if (pressPort(world)) {
            return;
        }
        Gate gate = findGate(world);
        if (gate != null) {
            pressGate(gate, world, additive);
            return;
        }
        Wire wire = findWire(world);
        if (wire != null) {
            pressWire(wire, additive);
            return;
        }
        beginMarquee(world, additive);
    }

    private void beginPan(Point screen) {
        autoFit = false;
        panning = true;
        panAnchor = screen;
        panStartX = panX;
        panStartY = panY;
        updateCursor();
    }

    /**
     * Handles a press on a port: an output starts a new wire, an input with a wire disconnects it.
     *
     * @return {@code true} if the press was consumed; a free input port falls through to the gate
     */
    private boolean pressPort(Point2D world) {
        PortHit port = findPort(world);
        if (port == null) {
            return false;
        }
        if (port.output()) {
            wiringSource = port.gate();
            wiringPoint = world;
            clearSelection();
            selectedGates.add(port.gate());
            selectionChanged();
            return true;
        }
        Wire existing = circuit.wireInto(port.gate().id(), port.index());
        if (existing == null) {
            return false;
        }
        beginMutation();
        circuit.disconnect(existing);
        selectedWires.remove(existing);
        finishEdit();
        return true;
    }

    /** Updates the selection for a press on a gate and starts dragging the selected gates. */
    private void pressGate(Gate gate, Point2D world, boolean additive) {
        if (additive && selectedGates.contains(gate)) {
            // Shift/Ctrl-click on a selected gate deselects it and does not start a drag.
            selectedGates.remove(gate);
            selectionChanged();
            return;
        }
        // Raised before the undo snapshot is taken, so z-order changes alone are not undo steps.
        circuit.bringToFront(gate);
        if (additive) {
            selectedGates.add(gate);
        } else if (!selectedGates.contains(gate)) {
            clearSelection();
            selectedGates.add(gate);
        }
        // Remembered now because a click (no movement) toggles INPUT gates only if the gate
        // was already the sole selection before this press.
        boolean soleSelection = !additive && selectedGates.size() == 1
                && selectedGates.contains(gate) && selectedWires.isEmpty();
        gateDrag = new GateDrag(gate, world, selectedGates, additive, soleSelection);
        beginMutation();
        selectionChanged();
    }

    /** Selects a wire, or toggles it in the selection when {@code additive}. */
    private void pressWire(Wire wire, boolean additive) {
        if (additive) {
            if (!selectedWires.add(wire)) {
                selectedWires.remove(wire);
            }
        } else {
            clearSelection();
            selectedWires.add(wire);
        }
        selectionChanged();
    }

    private void beginMarquee(Point2D world, boolean additive) {
        if (!additive) {
            clearSelection();
        }
        marquee = new Marquee(world, additive);
        updateCursor();
        selectionChanged();
    }

    // ================================================================ mouse: drag, release, move, wheel

    private void handleDragged(MouseEvent e) {
        if (panning) {
            panX = panStartX + (e.getX() - panAnchor.x);
            panY = panStartY + (e.getY() - panAnchor.y);
            // Computed after the pan moved, so the cursor stays under the same world point.
            cursorWorld = screenToWorld(e.getPoint());
            repaint();
            return;
        }

        Point2D world = screenToWorld(e.getPoint());
        cursorWorld = world;
        if (gateDrag != null) {
            dragGates(world);
        } else if (wiringSource != null) {
            wiringPoint = world;
        } else if (marquee != null) {
            marquee.end = world;
        } else {
            return;
        }
        repaint();
    }

    /** Moves every dragged gate by the (snapped) distance from the press point. */
    private void dragGates(Point2D world) {
        // Snapping the delta rather than each position keeps the group's relative layout intact.
        int dx = snap(world.getX() - gateDrag.startWorld.getX());
        int dy = snap(world.getY() - gateDrag.startWorld.getY());
        boolean changed = false;
        for (Map.Entry<Gate, Point> entry : gateDrag.origins.entrySet()) {
            Gate gate = entry.getKey();
            int nx = entry.getValue().x + dx;
            int ny = entry.getValue().y + dy;
            if (gate.x() != nx || gate.y() != ny) {
                gate.moveTo(nx, ny);
                changed = true;
            }
        }
        if (changed) {
            gateDrag.moved = true;
            // Full lane/hop routing is O(n^2); use simple paths until the drag ends.
            router.setFastMode(true);
            router.invalidate();
        }
    }

    private void handleReleased(MouseEvent e) {
        cursorWorld = screenToWorld(e.getPoint());
        if (panning) {
            panning = false;
            updateCursor();
        } else if (gateDrag != null) {
            finishGateDrag();
        } else if (wiringSource != null) {
            finishWiring(cursorWorld);
        } else if (marquee != null) {
            finishMarquee();
        }
    }

    /** Ends a gate drag; a drag that never moved is treated as a click on the gate. */
    private void finishGateDrag() {
        GateDrag drag = gateDrag;
        gateDrag = null;
        if (!drag.moved) {
            Gate clicked = drag.gate;
            // A plain click inside a multi-selection narrows it to the clicked gate.
            if (!drag.additive && (selectedGates.size() > 1 || !selectedWires.isEmpty())) {
                clearSelection();
                selectedGates.add(clicked);
            }
            if (drag.soleSelection && clicked.type() == GateType.INPUT) {
                clicked.setOutput(!clicked.output());
                refreshSimulation();
            }
        }
        router.setFastMode(false);
        router.invalidate();
        commitMutation();
        repaint();
    }

    /** Ends a wiring gesture, connecting to the input port under {@code world} if there is one. */
    private void finishWiring(Point2D world) {
        PortHit port = findPort(world);
        if (port != null && !port.output() && port.gate() != wiringSource) {
            beginMutation();
            if (circuit.connect(wiringSource.id(), port.gate().id(), port.index())) {
                circuitChanged();
                commitMutation();
            } else {
                history.discardPending();
            }
        }
        wiringSource = null;
        wiringPoint = null;
        repaint();
    }

    /** Ends a marquee: selects everything touching the box, or acts as a click on empty space. */
    private void finishMarquee() {
        Marquee finished = marquee;
        marquee = null;

        Rectangle2D area = finished.area();
        if (area.getWidth() < MARQUEE_CLICK_SIZE && area.getHeight() < MARQUEE_CLICK_SIZE) {
            if (!finished.additive) {
                clearSelection();
            }
        } else {
            for (Gate gate : circuit.gates()) {
                Rectangle2D bounds = new Rectangle2D.Double(
                        gate.x(), gate.y(), Gate.WIDTH, Gate.HEIGHT);
                if (area.intersects(bounds)) {
                    selectedGates.add(gate);
                }
            }
            for (Wire wire : circuit.wires()) {
                if (router.intersects(wire, area)) {
                    selectedWires.add(wire);
                }
            }
        }
        updateCursor();
        selectionChanged();
    }

    private void handleMoved(MouseEvent e) {
        Point2D world = screenToWorld(e.getPoint());
        cursorWorld = world;
        setHover(findPort(world));
        // Defensive: wiring normally ends on release, but keep the preview tracking the mouse regardless.
        if (wiringSource != null) {
            wiringPoint = world;
            repaint();
        }
    }

    /** Changes the hovered port, repainting and updating the cursor only when it actually changed. */
    private void setHover(PortHit port) {
        if (!Objects.equals(hover, port)) {
            hover = port;
            updateCursor();
            repaint();
        }
    }

    private void handleWheel(MouseWheelEvent e) {
        // Wheel up (negative rotation) zooms in; fractional rotations from touchpads zoom smoothly.
        zoomAt(Math.pow(ZOOM_STEP, -e.getPreciseWheelRotation()), e.getPoint());
    }

    /** Picks the cursor for the current mode: move while panning, crosshair over ports/marquee, hand while Space is held. */
    private void updateCursor() {
        if (panning) {
            setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        } else if (hover != null || marquee != null) {
            setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
        } else if (spaceDown) {
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        } else {
            setCursor(Cursor.getDefaultCursor());
        }
    }

    /** Drops any gesture in progress without touching the board or the selection. */
    private void cancelInteraction() {
        gateDrag = null;
        wiringSource = null;
        wiringPoint = null;
        marquee = null;
        history.discardPending();
        router.setFastMode(false);
    }

    // ================================================================ keyboard

    private void installKeyBindings() {
        int menuMask;
        try {
            menuMask = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        } catch (HeadlessException e) {
            menuMask = InputEvent.CTRL_DOWN_MASK;
        }

        bind(KeyStroke.getKeyStroke("DELETE"), "deleteSelection", this::deleteSelection);
        bind(KeyStroke.getKeyStroke("BACK_SPACE"), "deleteSelection", this::deleteSelection);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_Z, menuMask), "undo", this::undo);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_Z, menuMask | InputEvent.SHIFT_DOWN_MASK), "redo", this::redo);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_Y, menuMask), "redo", this::redo);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_A, menuMask), "selectAll", this::selectAll);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_C, menuMask), "copySelection", this::copySelection);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_X, menuMask), "cutSelection", this::cutSelection);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_V, menuMask), "pasteClipboard", this::pasteClipboard);
        bind(KeyStroke.getKeyStroke("ESCAPE"), "cancelInteraction", this::escape);

        // Works wherever focus is inside the freeplay window, not only after clicking
        // the board. The status hint explicitly advertises hold-space panning.
        bindGlobal(KeyStroke.getKeyStroke("pressed SPACE"), "panModeOn", () -> setSpaceDown(true));
        bindGlobal(KeyStroke.getKeyStroke("released SPACE"), "panModeOff", () -> setSpaceDown(false));
    }

    /** Escape: abort the current gesture, undo its partial effect and clear the selection. */
    private void escape() {
        revertPending();
        cancelInteraction();
        clearSelection();
        selectionChanged();
    }

    private void setSpaceDown(boolean down) {
        spaceDown = down;
        updateCursor();
    }

    /** Binds a shortcut that works while the canvas has focus. */
    private void bind(KeyStroke stroke, String name, Runnable action) {
        bindTo(getInputMap(WHEN_FOCUSED), stroke, name, action);
    }

    /** Binds a shortcut that works anywhere in the canvas's window. */
    private void bindGlobal(KeyStroke stroke, String name, Runnable action) {
        bindTo(getInputMap(WHEN_IN_FOCUSED_WINDOW), stroke, name, action);
    }

    private void bindTo(InputMap inputMap, KeyStroke stroke, String name, Runnable action) {
        inputMap.put(stroke, name);
        getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    // ================================================================ hit testing

    /** Returns the topmost gate whose body contains {@code world}, or {@code null}. */
    private Gate findGate(Point2D world) {
        // Later gates are drawn on top, so search back to front.
        List<Gate> gates = circuit.gates();
        for (int i = gates.size() - 1; i >= 0; i--) {
            Gate gate = gates.get(i);
            if (world.getX() >= gate.x() && world.getX() <= gate.x() + Gate.WIDTH
                    && world.getY() >= gate.y() && world.getY() <= gate.y() + Gate.HEIGHT) {
                return gate;
            }
        }
        return null;
    }

    /**
     * Returns the port within {@link #PORT_HIT_RADIUS} of {@code world}, searching gates top to
     * bottom and, per gate, the output before the inputs. {@code null} if none.
     */
    private PortHit findPort(Point2D world) {
        List<Gate> gates = circuit.gates();
        for (int i = gates.size() - 1; i >= 0; i--) {
            Gate gate = gates.get(i);
            if (gate.type().outputCount() > 0
                    && gate.outputPort().distance(world) <= PORT_HIT_RADIUS) {
                return PortHit.output(gate);
            }
            for (int port = 0; port < gate.type().inputCount(); port++) {
                if (gate.inputPort(port).distance(world) <= PORT_HIT_RADIUS) {
                    return PortHit.input(gate, port);
                }
            }
        }
        return null;
    }

    /** Returns the topmost wire whose routed path passes near {@code world}, or {@code null}. */
    private Wire findWire(Point2D world) {
        List<Wire> wires = circuit.wires();
        for (int i = wires.size() - 1; i >= 0; i--) {
            Wire wire = wires.get(i);
            if (router.hitTest(wire, world)) {
                return wire;
            }
        }
        return null;
    }

    // ================================================================ painting

    /**
     * Paints the board. Order matters: grid (screen space), then in world space wires, gate
     * bodies, ports, the marquee, the wiring preview and finally the palette ghost on top.
     */
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        updateVisibleBounds();
        if (showGrid) {
            paintGrid(g2);
        }

        g2.translate(panX, panY);
        g2.scale(zoom, zoom);

        paintWires(g2);
        paintGates(g2);
        paintMarquee(g2);
        paintWiringPreview(g2);
        paintGhost(g2);

        g2.dispose();
    }

    /** Recomputes the world-space rectangle visible in the component, for culling. */
    private void updateVisibleBounds() {
        visibleLeft = -panX / zoom;
        visibleTop = -panY / zoom;
        visibleRight = (getWidth() - panX) / zoom;
        visibleBottom = (getHeight() - panY) / zoom;
    }

    /** Draws grid lines in screen space so they stay crisp one-pixel lines at any zoom. */
    private void paintGrid(Graphics2D g2) {
        // At low zoom the 10px grid becomes visual noise and costs many draw calls,
        // so only the major lines are drawn until there is room for the minor ones.
        boolean drawMinor = zoom * GRID >= MIN_MINOR_GRID_PIXELS;
        int step = drawMinor ? GRID : MAJOR_GRID;
        // First line at or before the visible edge, aligned to the step.
        int startX = ((int) Math.floor(visibleLeft / step)) * step;
        int startY = ((int) Math.floor(visibleTop / step)) * step;

        for (int x = startX; x <= visibleRight; x += step) {
            int sx = (int) Math.round(x * zoom + panX);
            g2.setColor(gridColor(x, drawMinor));
            g2.drawLine(sx, 0, sx, getHeight());
        }
        for (int y = startY; y <= visibleBottom; y += step) {
            int sy = (int) Math.round(y * zoom + panY);
            g2.setColor(gridColor(y, drawMinor));
            g2.drawLine(0, sy, getWidth(), sy);
        }
    }

    private static Color gridColor(int worldCoordinate, boolean drawMinor) {
        return !drawMinor || worldCoordinate % MAJOR_GRID == 0
                ? GatePainter.gridMajor() : GatePainter.gridMinor();
    }

    /** Draws every visible wire: accent if selected, otherwise coloured by its source's signal. */
    private void paintWires(Graphics2D g2) {
        float width = (float) (WIRE_WIDTH / zoom);
        BasicStroke normal = new BasicStroke(width,
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        BasicStroke highlighted = new BasicStroke(width * SELECTED_WIRE_SCALE,
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        for (Wire wire : circuit.wires()) {
            Path2D path = router.pathFor(wire);
            if (path == null || !isVisible(path.getBounds2D())) {
                continue;
            }
            Gate source = circuit.gate(wire.sourceId());
            boolean on = source != null && source.output();
            boolean selected = selectedWires.contains(wire);
            g2.setColor(selected ? GatePainter.accent() : (on ? GatePainter.wireOn() : GatePainter.wireOff()));
            g2.setStroke(selected ? highlighted : normal);
            g2.draw(path);
        }
    }

    /** Draws gate bodies, then all ports in a second pass so no body can cover a neighbour's port. */
    private void paintGates(Graphics2D g2) {
        for (Gate gate : circuit.gates()) {
            if (isGateVisible(gate)) {
                GatePainter.paintGate(g2, gate, selectedGates.contains(gate), zoom, fixedGates.get(gate.id()));
            }
        }
        for (Gate gate : circuit.gates()) {
            if (!isGateVisible(gate)) {
                continue;
            }
            boolean hovered = hover != null && hover.gate() == gate;
            int hoveredInput = hovered && !hover.output() ? hover.index() : -1;
            GatePainter.paintPorts(g2, gate, zoom, hoveredInput, hovered && hover.output());
        }
    }

    private boolean isGateVisible(Gate gate) {
        return isVisible(gate.x(), gate.y(), gate.x() + Gate.WIDTH, gate.y() + Gate.HEIGHT);
    }

    private boolean isVisible(Rectangle2D bounds) {
        return isVisible(bounds.getMinX(), bounds.getMinY(), bounds.getMaxX(), bounds.getMaxY());
    }

    /** Whether a world-space box overlaps the visible area (edges inclusive). */
    private boolean isVisible(double minX, double minY, double maxX, double maxY) {
        return maxX >= visibleLeft && minX <= visibleRight
                && maxY >= visibleTop && minY <= visibleBottom;
    }

    private void paintMarquee(Graphics2D g2) {
        if (marquee == null) {
            return;
        }
        Rectangle2D area = marquee.area();
        g2.setColor(com.logictory.ui.theme.ThemeManager.palette().marquee());
        g2.fill(area);
        g2.setColor(GatePainter.accent());
        g2.setStroke(dashedStroke(MARQUEE_STROKE, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, MARQUEE_DASH));
        g2.draw(area);
    }

    private void paintWiringPreview(Graphics2D g2) {
        if (wiringSource == null || wiringPoint == null) {
            return;
        }
        Path2D path = router.previewPath(wiringSource.outputPort(), wiringPoint);
        g2.setColor(GatePainter.accent());
        g2.setStroke(dashedStroke(WIRING_PREVIEW_STROKE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                WIRING_PREVIEW_DASH));
        g2.draw(path);
    }

    /** Builds a dashed stroke whose width and dash lengths are given in screen pixels. */
    private BasicStroke dashedStroke(double width, int cap, int join, float[] dash) {
        float[] scaledDash = new float[dash.length];
        for (int i = 0; i < dash.length; i++) {
            scaledDash[i] = (float) (dash[i] / zoom);
        }
        return new BasicStroke((float) (width / zoom), cap, join, DASH_MITER_LIMIT, scaledDash, 0f);
    }

    private void paintGhost(Graphics2D g2) {
        if (ghostType == null || ghostPoint == null) {
            return;
        }
        Composite old = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, GHOST_ALPHA));
        GatePainter.paintGhost(g2, ghostType,
                (int) Math.round(ghostPoint.getX()), (int) Math.round(ghostPoint.getY()), zoom);
        g2.setComposite(old);
    }

    // ================================================================ status

    /** Called after a selection-only change: refresh the status line and repaint. */
    private void selectionChanged() {
        updateStatus();
        repaint();
    }

    /** Publishes the status line and notifies the edit-state listener. */
    private void updateStatus() {
        statusSink.accept(String.format("Zoom %d%%  •  %s  •  selected: %s",
                (int) Math.round(zoom * 100),
                stable ? "circuit stable" : "unstable circuit (feedback loop)",
                selectionSummary()));
        editStateListener.run();
    }

    /** Human-readable description of the selection, e.g. "AND #3", "a wire" or "2 gates, 1 wires". */
    private String selectionSummary() {
        int gates = selectedGates.size();
        int wires = selectedWires.size();
        if (gates == 0 && wires == 0) {
            return "nothing";
        }
        if (gates == 1 && wires == 0) {
            Gate gate = selectedGates.iterator().next();
            return gate.type().displayName() + " #" + gate.id();
        }
        if (gates == 0 && wires == 1) {
            return "a wire";
        }
        if (wires == 0) {
            return gates + " gates";
        }
        if (gates == 0) {
            return wires + " wires";
        }
        return gates + " gates, " + wires + " wires";
    }

    // ================================================================ nested types

    /**
     * A port under the pointer.
     *
     * @param index input port index, or {@code -1} for the output port
     */
    private record PortHit(Gate gate, int index, boolean output) {
        static PortHit output(Gate gate) {
            return new PortHit(gate, -1, true);
        }

        static PortHit input(Gate gate, int index) {
            return new PortHit(gate, index, false);
        }
    }

    /** State of an in-progress gate drag, created on mouse press and discarded on release. */
    private static final class GateDrag {
        /** The gate that was pressed. */
        final Gate gate;
        /** World point of the press; drag deltas are measured from here. */
        final Point2D startWorld;
        /** Original top-left of every gate being moved. */
        final Map<Gate, Point> origins = new LinkedHashMap<>();
        /** Shift/Ctrl was held on press. */
        final boolean additive;
        /** The gate was the only selected item before the press (enables INPUT toggling on click). */
        final boolean soleSelection;
        /** Whether any gate has actually moved yet. */
        boolean moved;

        GateDrag(Gate gate, Point2D startWorld, Collection<Gate> movedGates,
                 boolean additive, boolean soleSelection) {
            this.gate = gate;
            this.startWorld = startWorld;
            this.additive = additive;
            this.soleSelection = soleSelection;
            for (Gate moved : movedGates) {
                origins.put(moved, new Point(moved.x(), moved.y()));
            }
        }
    }

    /** An in-progress rubber-band selection in world coordinates. */
    private static final class Marquee {
        final Point2D start;
        Point2D end;
        /** Shift/Ctrl was held, so the existing selection is extended rather than replaced. */
        final boolean additive;

        Marquee(Point2D start, boolean additive) {
            this.start = start;
            this.end = start;
            this.additive = additive;
        }

        /** The normalised rectangle spanned by start and end. */
        Rectangle2D area() {
            double x = Math.min(start.getX(), end.getX());
            double y = Math.min(start.getY(), end.getY());
            return new Rectangle2D.Double(x, y,
                    Math.abs(start.getX() - end.getX()), Math.abs(start.getY() - end.getY()));
        }
    }
}
