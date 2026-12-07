package com.logictory.ui.freeplay;

import com.logictory.game.Circuit;
import com.logictory.game.Gate;
import com.logictory.game.Wire;

import java.awt.Point;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Computes the drawn shape of every wire:
 * <ul>
 *   <li>square or curved (bezier) routing, selectable at runtime;</li>
 *   <li>wires whose paths run on top of each other are pushed into separate lanes;</li>
 *   <li>when two wires cross, the later wire draws a small hop (bridge) over the earlier one.</li>
 * </ul>
 *
 * <h2>Algorithm</h2>
 * Routing is a three-pass process over the circuit's wires, in list order:
 * <ol>
 *   <li><b>Probe</b> - every wire is routed with a lane offset of zero, giving a "natural"
 *       polyline per wire.</li>
 *   <li><b>Lane assignment</b> - a greedy colouring: wire {@code i} looks at every earlier wire
 *       {@code j < i} whose probe runs collinear with its own probe (see
 *       {@link #collinearOverlap}) and takes the smallest free lane in the sequence
 *       {@code 0, 1, -1, 2, -2, ...}. Lanes shift the middle leg of the route by
 *       {@link #LANE_GAP} pixels per lane, so overlapping wires fan out side by side.</li>
 *   <li><b>Crossings</b> - wires are re-routed with their lane offset, then each wire {@code i}
 *       is intersected with every earlier wire {@code j < i}. Each proper crossing becomes a
 *       hop on wire {@code i}'s display path.</li>
 * </ol>
 * Because both passes only look "backwards" ({@code j < i}), results are deterministic for a
 * given wire order, and the first wire always stays in lane 0 with no hops.
 *
 * <p>Both passes are O(n^2) in the number of wires (with bounding-box rejection to keep the
 * constant small). Results are cached and recomputed lazily after {@link #invalidate()}.
 * While the user drags gates, {@link #setFastMode(boolean)} skips the lane/crossing analysis
 * so the board stays fluid; full routing is restored on release. Boards larger than
 * {@link #FULL_ROUTING_LIMIT} wires always use the fast path.</p>
 *
 * <p>Not thread-safe; intended to be used from the Swing event dispatch thread only.</p>
 */
public final class WireRouter {
    /** Horizontal length of the straight lead that leaves an output / enters an input. */
    private static final double STUB = 24.0;
    /** Distance between adjacent lanes, in board pixels. */
    private static final double LANE_GAP = 8.0;
    /** Half-width of a hop (bridge) drawn over a crossed wire. */
    private static final double HOP_RADIUS = 5.0;
    /** Number of straight segments used to approximate a bezier wire. */
    private static final int BEZIER_SAMPLES = 32;
    /** Minimum horizontal distance of a bezier control point from its endpoint. */
    private static final double MIN_BEZIER_HANDLE = 40;

    /** Max perpendicular distance for two segments to count as "on top of each other". */
    private static final double PARALLEL_DISTANCE = 2.0;
    /** Max |sin(angle)| between two segments for them to count as parallel. */
    private static final double PARALLEL_SIN = 0.15;
    /** Shared length two parallel segments need before they are treated as overlapping. */
    private static final double MIN_OVERLAP = 4.0;

    /** Min |sin(angle)| for an intersection to count as a crossing (ignores near-parallel grazes). */
    private static final double MIN_CROSSING_SIN = 0.3;
    /**
     * Intersections within this fraction of either segment's ends are ignored, so wires that
     * merely meet at a shared corner or port do not get a hop.
     */
    private static final double CROSSING_END_MARGIN = 0.05;
    /** Hops closer than this (measured along the wire) are merged into the earlier one. */
    private static final double MIN_HOP_SPACING = HOP_RADIUS * 2.2;
    /** A hop needs at least this much straight segment on either side of it. */
    private static final double HOP_END_CLEARANCE = HOP_RADIUS * 1.5;
    /**
     * Distance of the hop's bezier control points from the wire. With both handles at
     * {@code 4/3 * r} the cubic closely approximates a semicircle of radius {@code r}.
     */
    private static final double HOP_HANDLE = HOP_RADIUS * 1.34;

    /** Click tolerance around a wire, in board pixels. */
    private static final double HIT_RADIUS = 5.0;
    /** Lengths below this are treated as zero (degenerate segments). */
    private static final double EPSILON = 1e-6;
    /** Squared-length threshold used by {@link #distanceToSegment}. */
    private static final double EPSILON_SQUARED = 1e-9;
    /** Upper bound on the lane search; far beyond anything a real board needs. */
    private static final int MAX_LANE = 1000;
    /** Beyond this size, lane/crossing analysis costs more than it is worth. */
    private static final int FULL_ROUTING_LIMIT = 250;

    private final Circuit circuit;
    private WireStyle style = WireStyle.SQUARE;
    /** Set whenever the cached {@link #paths} no longer reflect the circuit or settings. */
    private boolean dirty = true;
    private boolean fastMode;
    private Map<Wire, WirePath> paths = Map.of();

    /** Creates a router for the given circuit; routing happens lazily on first query. */
    public WireRouter(Circuit circuit) {
        this.circuit = circuit;
    }

    /** The routing style currently in use. */
    public WireStyle style() {
        return style;
    }

    /** Switches routing style; cached paths are discarded only if the style actually changes. */
    public void setStyle(WireStyle style) {
        if (this.style != style) {
            this.style = style;
            dirty = true;
        }
    }

    /**
     * Marks cached routes stale. Callers must invoke this after any change to gates or wires
     * (moves, additions, removals); the router does not observe the circuit itself.
     */
    public void invalidate() {
        dirty = true;
    }

    /** Skips lane/crossing analysis for smoother dragging on busy boards. */
    public void setFastMode(boolean fastMode) {
        if (this.fastMode != fastMode) {
            this.fastMode = fastMode;
            dirty = true;
        }
    }

    /** Whether lane/crossing analysis is currently being skipped. */
    public boolean fastMode() {
        return fastMode;
    }

    /**
     * Path used for painting (already contains lane offsets and hops), or {@code null} if the
     * wire is not part of the circuit.
     */
    public Path2D pathFor(Wire wire) {
        WirePath path = routed(wire);
        return path == null ? null : path.display();
    }

    /** True when the point is within the wire's clickable width. */
    public boolean hitTest(Wire wire, Point2D point) {
        WirePath path = routed(wire);
        if (path == null) {
            return false;
        }
        return distanceToPolyline(path.hitPolyline(), point) <= HIT_RADIUS;
    }

    /** True when any segment of the wire touches the marquee rectangle. */
    public boolean intersects(Wire wire, Rectangle2D area) {
        WirePath path = routed(wire);
        if (path == null) {
            return false;
        }
        List<Point2D.Double> points = path.hitPolyline();
        for (int i = 0; i + 1 < points.size(); i++) {
            Point2D.Double from = points.get(i);
            Point2D.Double to = points.get(i + 1);
            if (area.intersectsLine(from.x, from.y, to.x, to.y)) {
                return true;
            }
        }
        return false;
    }

    /** Rubber-band path while dragging a new connection; no lanes or hops needed. */
    public Path2D previewPath(Point from, Point2D to) {
        return polylinePath(routePoints(from, to, 0));
    }

    /**
     * Lane index assigned to the wire: 0 is the natural route, then 1, -1, 2, -2, ... for
     * wires that would otherwise overlap an earlier one. Always 0 in fast mode.
     */
    public int laneOf(Wire wire) {
        WirePath path = routed(wire);
        return path == null ? 0 : path.lane();
    }

    /** Number of crossings this wire hops over (before hop merging). Always 0 in fast mode. */
    public int hopCount(Wire wire) {
        WirePath path = routed(wire);
        return path == null ? 0 : path.hops();
    }

    // ------------------------------------------------------------------ cache

    /** Looks up the wire's routed path, rebuilding the cache first if it is stale. */
    private WirePath routed(Wire wire) {
        ensureRouted();
        return paths.get(wire);
    }

    private void ensureRouted() {
        if (!dirty) {
            return;
        }
        rebuild();
        dirty = false;
    }

    private void rebuild() {
        List<Wire> wires = circuit.wires();
        Map<Integer, Gate> gatesById = indexGatesById();

        if (fastMode || wires.size() > FULL_ROUTING_LIMIT) {
            paths = routeWithoutAnalysis(wires, gatesById);
            return;
        }

        // Pass 1: natural routes, used only to decide which wires share a path.
        List<List<Point2D.Double>> probes = new ArrayList<>(wires.size());
        for (Wire wire : wires) {
            probes.add(polyline(wire, gatesById, 0));
        }
        int[] lanes = assignLanes(probes);

        // Pass 2: final routes with lane offsets applied.
        List<List<Point2D.Double>> routes = new ArrayList<>(wires.size());
        for (int i = 0; i < wires.size(); i++) {
            routes.add(polyline(wires.get(i), gatesById, lanes[i] * LANE_GAP));
        }

        // Pass 3: crossings against earlier wires become hops on the later wire.
        paths = buildPathsWithHops(wires, routes, lanes);
    }

    private Map<Integer, Gate> indexGatesById() {
        Map<Integer, Gate> gatesById = new HashMap<>();
        for (Gate gate : circuit.gates()) {
            gatesById.put(gate.id(), gate);
        }
        return gatesById;
    }

    /** Fast path: plain polylines, every wire in lane 0 and no hops. */
    private Map<Wire, WirePath> routeWithoutAnalysis(List<Wire> wires, Map<Integer, Gate> gatesById) {
        Map<Wire, WirePath> quick = new HashMap<>(wires.size() * 2);
        for (Wire wire : wires) {
            List<Point2D.Double> points = polyline(wire, gatesById, 0);
            quick.put(wire, new WirePath(polylinePath(points), 0, 0, points));
        }
        return quick;
    }

    /**
     * Greedy lane assignment: each wire takes the smallest lane not already used by an earlier
     * wire whose probe route overlaps its own.
     */
    private static int[] assignLanes(List<List<Point2D.Double>> probes) {
        List<Rectangle2D> bounds = boundsOfAll(probes);
        int[] lanes = new int[probes.size()];
        for (int i = 0; i < probes.size(); i++) {
            Set<Integer> usedByOverlapping = new HashSet<>();
            for (int j = 0; j < i; j++) {
                if (overlaps(probes.get(i), bounds.get(i), probes.get(j), bounds.get(j))) {
                    usedByOverlapping.add(lanes[j]);
                }
            }
            lanes[i] = smallestFreeLane(usedByOverlapping);
        }
        return lanes;
    }

    private static Map<Wire, WirePath> buildPathsWithHops(List<Wire> wires,
                                                          List<List<Point2D.Double>> routes,
                                                          int[] lanes) {
        List<Rectangle2D> bounds = boundsOfAll(routes);
        Map<Wire, WirePath> result = new HashMap<>(wires.size() * 2);
        for (int i = 0; i < wires.size(); i++) {
            List<Crossing> crossings = new ArrayList<>();
            Rectangle2D ownBounds = bounds.get(i);
            for (int j = 0; j < i; j++) {
                if (ownBounds.intersects(bounds.get(j))) {
                    collectCrossings(routes.get(i), routes.get(j), crossings);
                }
            }
            Path2D display = buildDisplay(routes.get(i), crossings);
            result.put(wires.get(i), new WirePath(display, crossings.size(), lanes[i], routes.get(i)));
        }
        return result;
    }

    // ------------------------------------------------------------------ route shapes

    /** Routes a wire between its gates' ports; empty if either gate no longer exists. */
    private List<Point2D.Double> polyline(Wire wire, Map<Integer, Gate> gatesById, double laneOffset) {
        Gate source = gatesById.get(wire.sourceId());
        Gate target = gatesById.get(wire.targetId());
        if (source == null || target == null) {
            return List.of();
        }
        return routePoints(source.outputPort(), target.inputPort(wire.targetPort()), laneOffset);
    }

    /** Polyline from {@code from} to {@code to} in the current style. */
    private List<Point2D.Double> routePoints(Point from, Point2D to, double laneOffset) {
        return style == WireStyle.SQUARE
                ? squarePoints(from, to, laneOffset)
                : bezierPoints(from, to, laneOffset);
    }

    /**
     * Orthogonal route. When the target is comfortably to the right of the source, a simple
     * Z shape is used and the lane offset shifts its vertical leg sideways:
     * <pre>
     *   from ----+
     *            |
     *            +---- to
     * </pre>
     * Otherwise (target behind or too close) the wire leaves right by {@link #STUB}, loops
     * through a horizontal middle leg - shifted vertically by the lane offset - and enters the
     * target from the left:
     * <pre>
     *        +-- from
     *        |
     *   +----+
     *   |
     *   +-- to
     * </pre>
     */
    private static List<Point2D.Double> squarePoints(Point from, Point2D to, double offset) {
        double x1 = from.x;
        double y1 = from.y;
        double x2 = to.getX();
        double y2 = to.getY();

        List<Point2D.Double> points = new ArrayList<>();
        points.add(new Point2D.Double(x1, y1));
        if (x2 >= x1 + STUB * 2) {
            double midX = (x1 + x2) / 2 + offset;
            points.add(new Point2D.Double(midX, y1));
            points.add(new Point2D.Double(midX, y2));
        } else {
            double outX = x1 + STUB;
            double inX = x2 - STUB;
            double midY = (y1 + y2) / 2 + offset;
            points.add(new Point2D.Double(outX, y1));
            points.add(new Point2D.Double(outX, midY));
            points.add(new Point2D.Double(inX, midY));
            points.add(new Point2D.Double(inX, y2));
        }
        points.add(new Point2D.Double(x2, y2));
        return points;
    }

    /**
     * Cubic bezier sampled into {@link #BEZIER_SAMPLES} segments. Control points sit
     * horizontally out from each port (so the wire leaves and enters horizontally) and are
     * shifted vertically by the lane offset, which bows overlapping wires apart.
     */
    private static List<Point2D.Double> bezierPoints(Point from, Point2D to, double offset) {
        double x1 = from.x;
        double y1 = from.y;
        double x2 = to.getX();
        double y2 = to.getY();
        double handle = Math.max(MIN_BEZIER_HANDLE, Math.abs(x2 - x1) / 2);

        double c1x = x1 + handle;
        double c1y = y1 + offset;
        double c2x = x2 - handle;
        double c2y = y2 + offset;

        List<Point2D.Double> points = new ArrayList<>(BEZIER_SAMPLES + 1);
        for (int i = 0; i <= BEZIER_SAMPLES; i++) {
            double t = i / (double) BEZIER_SAMPLES;
            points.add(new Point2D.Double(
                    cubicBezier(t, x1, c1x, c2x, x2),
                    cubicBezier(t, y1, c1y, c2y, y2)));
        }
        return points;
    }

    /** One coordinate of a cubic bezier at parameter {@code t} (Bernstein form). */
    private static double cubicBezier(double t, double p0, double p1, double p2, double p3) {
        double mt = 1 - t;
        return mt * mt * mt * p0 + 3 * mt * mt * t * p1 + 3 * mt * t * t * p2 + t * t * t * p3;
    }

    // ------------------------------------------------------------------ lane analysis

    private static List<Rectangle2D> boundsOfAll(List<List<Point2D.Double>> polylines) {
        List<Rectangle2D> bounds = new ArrayList<>(polylines.size());
        for (List<Point2D.Double> polyline : polylines) {
            bounds.add(boundsOf(polyline));
        }
        return bounds;
    }

    private static Rectangle2D boundsOf(List<Point2D.Double> points) {
        if (points.isEmpty()) {
            return new Rectangle2D.Double();
        }
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (Point2D.Double point : points) {
            minX = Math.min(minX, point.x);
            minY = Math.min(minY, point.y);
            maxX = Math.max(maxX, point.x);
            maxY = Math.max(maxY, point.y);
        }
        return new Rectangle2D.Double(minX, minY, maxX - minX, maxY - minY);
    }

    /**
     * Smallest lane not in {@code used}, searching outward from the natural route:
     * 0, 1, -1, 2, -2, ... Falls back to 0 if (implausibly) every lane is taken.
     */
    private static int smallestFreeLane(Set<Integer> used) {
        if (!used.contains(0)) {
            return 0;
        }
        for (int k = 1; k < MAX_LANE; k++) {
            if (!used.contains(k)) {
                return k;
            }
            if (!used.contains(-k)) {
                return -k;
            }
        }
        return 0;
    }

    /** True when any segment of {@code a} runs on top of any segment of {@code b}. */
    private static boolean overlaps(List<Point2D.Double> a, Rectangle2D aBounds,
                                    List<Point2D.Double> b, Rectangle2D bBounds) {
        // Cheap rejection for wires that are nowhere near each other.
        if (!aBounds.intersects(
                bBounds.getX() - PARALLEL_DISTANCE,
                bBounds.getY() - PARALLEL_DISTANCE,
                bBounds.getWidth() + PARALLEL_DISTANCE * 2,
                bBounds.getHeight() + PARALLEL_DISTANCE * 2)) {
            return false;
        }
        for (int i = 0; i + 1 < a.size(); i++) {
            for (int j = 0; j + 1 < b.size(); j++) {
                if (collinearOverlap(a.get(i), a.get(i + 1), b.get(j), b.get(j + 1))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * True when segment b lies on segment a's line (both endpoints within
     * {@link #PARALLEL_DISTANCE}), points the same way or exactly opposite (within
     * {@link #PARALLEL_SIN}), and the two share more than {@link #MIN_OVERLAP} of length.
     * Works in a frame where {@code (ux, uy)} is a's direction and a1 is the origin.
     */
    private static boolean collinearOverlap(Point2D a1, Point2D a2, Point2D b1, Point2D b2) {
        double dx = a2.getX() - a1.getX();
        double dy = a2.getY() - a1.getY();
        double length = Math.hypot(dx, dy);
        if (length < EPSILON) {
            return false;
        }
        double ux = dx / length;
        double uy = dy / length;

        // Perpendicular distance of b's endpoints from a's infinite line.
        double db1 = Math.abs((b1.getX() - a1.getX()) * -uy + (b1.getY() - a1.getY()) * ux);
        double db2 = Math.abs((b2.getX() - a1.getX()) * -uy + (b2.getY() - a1.getY()) * ux);
        if (db1 > PARALLEL_DISTANCE || db2 > PARALLEL_DISTANCE) {
            return false;
        }

        double bdx = b2.getX() - b1.getX();
        double bdy = b2.getY() - b1.getY();
        double bLength = Math.hypot(bdx, bdy);
        if (bLength < EPSILON) {
            return false;
        }
        // |sin| of the angle between the two directions (2D cross product of unit vectors).
        double sin = Math.abs((bdx / bLength) * uy - (bdy / bLength) * ux);
        if (sin > PARALLEL_SIN) {
            return false;
        }

        // Project b onto a's axis and intersect that interval with [0, length].
        double t1 = (b1.getX() - a1.getX()) * ux + (b1.getY() - a1.getY()) * uy;
        double t2 = (b2.getX() - a1.getX()) * ux + (b2.getY() - a1.getY()) * uy;
        double lo = Math.max(0, Math.min(t1, t2));
        double hi = Math.min(length, Math.max(t1, t2));
        return hi - lo > MIN_OVERLAP;
    }

    // ------------------------------------------------------------------ crossings and hops

    /**
     * Appends to {@code out} every proper crossing of polyline {@code a} by polyline {@code b},
     * expressed as (segment index in a, parameter along that segment). Near-parallel touches
     * and intersections close to segment ends are skipped - see {@link #MIN_CROSSING_SIN} and
     * {@link #CROSSING_END_MARGIN}.
     */
    private static void collectCrossings(List<Point2D.Double> a, List<Point2D.Double> b,
                                         List<Crossing> out) {
        for (int i = 0; i + 1 < a.size(); i++) {
            Point2D.Double p1 = a.get(i);
            Point2D.Double p2 = a.get(i + 1);
            double d1x = p2.x - p1.x;
            double d1y = p2.y - p1.y;
            double len1 = Math.hypot(d1x, d1y);
            if (len1 < EPSILON) {
                continue;
            }
            double aMinX = Math.min(p1.x, p2.x);
            double aMaxX = Math.max(p1.x, p2.x);
            double aMinY = Math.min(p1.y, p2.y);
            double aMaxY = Math.max(p1.y, p2.y);
            for (int j = 0; j + 1 < b.size(); j++) {
                Point2D.Double p3 = b.get(j);
                Point2D.Double p4 = b.get(j + 1);
                // Segment-level bounding-box rejection avoids the expensive math below.
                if (aMaxX < Math.min(p3.x, p4.x) || aMinX > Math.max(p3.x, p4.x)
                        || aMaxY < Math.min(p3.y, p4.y) || aMinY > Math.max(p3.y, p4.y)) {
                    continue;
                }
                double d2x = p4.x - p3.x;
                double d2y = p4.y - p3.y;
                double len2 = Math.hypot(d2x, d2y);
                if (len2 < EPSILON) {
                    continue;
                }
                // Standard parametric line intersection: p1 + t*d1 == p3 + u*d2.
                double denom = d1x * d2y - d1y * d2x;
                if (Math.abs(denom) < EPSILON * len1 * len2) {
                    continue; // parallel
                }
                double sin = Math.abs((d1x / len1) * (d2y / len2) - (d1y / len1) * (d2x / len2));
                if (sin < MIN_CROSSING_SIN) {
                    continue;
                }
                double t = ((p3.x - p1.x) * d2y - (p3.y - p1.y) * d2x) / denom;
                double u = ((p3.x - p1.x) * d1y - (p3.y - p1.y) * d1x) / denom;
                if (t <= CROSSING_END_MARGIN || t >= 1 - CROSSING_END_MARGIN
                        || u <= CROSSING_END_MARGIN || u >= 1 - CROSSING_END_MARGIN) {
                    continue;
                }
                out.add(new Crossing(i, t));
            }
        }
    }

    /**
     * Turns a polyline into its display path, replacing each usable crossing with a
     * semicircular hop. Hops too close to the previous hop or to a segment end are dropped
     * (the line simply continues straight there).
     */
    private static Path2D buildDisplay(List<Point2D.Double> polyline, List<Crossing> crossings) {
        Map<Integer, List<Double>> crossingsBySegment = groupBySegment(crossings);

        Path2D path = new Path2D.Double();
        if (polyline.isEmpty()) {
            return path;
        }
        path.moveTo(polyline.get(0).x, polyline.get(0).y);

        double travelled = 0;
        double lastHopAlong = Double.NEGATIVE_INFINITY;
        for (int i = 0; i + 1 < polyline.size(); i++) {
            Point2D.Double a = polyline.get(i);
            Point2D.Double b = polyline.get(i + 1);
            double segmentLength = a.distance(b);
            if (segmentLength < EPSILON) {
                continue;
            }
            List<Double> ts = crossingsBySegment.get(i);
            if (ts != null) {
                for (double t : ts) {
                    double along = travelled + t * segmentLength;
                    if (along - lastHopAlong < MIN_HOP_SPACING) {
                        continue;
                    }
                    if (t * segmentLength < HOP_END_CLEARANCE
                            || (1 - t) * segmentLength < HOP_END_CLEARANCE) {
                        continue;
                    }
                    appendHop(path, a, b, t, segmentLength);
                    lastHopAlong = along;
                }
            }
            path.lineTo(b.x, b.y);
            travelled += segmentLength;
        }
        return path;
    }

    /** Crossing parameters grouped by segment index, each list sorted along the segment. */
    private static Map<Integer, List<Double>> groupBySegment(List<Crossing> crossings) {
        Map<Integer, List<Double>> bySegment = new HashMap<>();
        for (Crossing crossing : crossings) {
            bySegment.computeIfAbsent(crossing.segment(), key -> new ArrayList<>()).add(crossing.t());
        }
        bySegment.values().forEach(values -> values.sort(Double::compare));
        return bySegment;
    }

    /**
     * Draws a straight line up to just before the crossing at {@code t} on segment a-b, then a
     * cubic arc that bulges to the segment's left-hand normal and lands just after it.
     */
    private static void appendHop(Path2D path, Point2D.Double a, Point2D.Double b,
                                  double t, double segmentLength) {
        double x = a.x + (b.x - a.x) * t;
        double y = a.y + (b.y - a.y) * t;
        double ux = (b.x - a.x) / segmentLength;
        double uy = (b.y - a.y) / segmentLength;
        double beforeX = x - ux * HOP_RADIUS;
        double beforeY = y - uy * HOP_RADIUS;
        double afterX = x + ux * HOP_RADIUS;
        double afterY = y + uy * HOP_RADIUS;
        // Normal (uy, -ux): for a left-to-right wire this points up on screen.
        double nx = uy;
        double ny = -ux;

        path.lineTo(beforeX, beforeY);
        path.curveTo(beforeX + nx * HOP_HANDLE, beforeY + ny * HOP_HANDLE,
                afterX + nx * HOP_HANDLE, afterY + ny * HOP_HANDLE,
                afterX, afterY);
    }

    // ------------------------------------------------------------------ geometry helpers

    private static double distanceToPolyline(List<Point2D.Double> points, Point2D point) {
        if (points.isEmpty()) {
            return Double.MAX_VALUE;
        }
        if (points.size() == 1) {
            return point.distance(points.get(0));
        }
        double best = Double.MAX_VALUE;
        for (int i = 0; i + 1 < points.size(); i++) {
            best = Math.min(best, distanceToSegment(point, points.get(i), points.get(i + 1)));
        }
        return best;
    }

    /** Distance from {@code point} to the closest point on segment from-to. */
    private static double distanceToSegment(Point2D point, Point2D from, Point2D to) {
        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double lengthSquared = dx * dx + dy * dy;
        if (lengthSquared < EPSILON_SQUARED) {
            return point.distance(from);
        }
        // Project onto the segment's line, then clamp to the segment.
        double t = ((point.getX() - from.getX()) * dx + (point.getY() - from.getY()) * dy)
                / lengthSquared;
        t = Math.max(0, Math.min(1, t));
        double x = from.getX() + t * dx;
        double y = from.getY() + t * dy;
        return Math.hypot(point.getX() - x, point.getY() - y);
    }

    private static Path2D polylinePath(List<Point2D.Double> polyline) {
        Path2D path = new Path2D.Double();
        if (polyline.isEmpty()) {
            return path;
        }
        path.moveTo(polyline.get(0).x, polyline.get(0).y);
        for (int i = 1; i < polyline.size(); i++) {
            path.lineTo(polyline.get(i).x, polyline.get(i).y);
        }
        return path;
    }

    /** A crossing on segment {@code segment} of a polyline, at parameter {@code t} in (0, 1). */
    private record Crossing(int segment, double t) {
    }

    /**
     * Cached routing result for one wire.
     *
     * @param display      path to paint, including any hops
     * @param hops         number of crossings detected against earlier wires
     * @param lane         assigned lane index
     * @param hitPolyline  the lane-offset route without hops, used for hit-testing
     */
    private record WirePath(Path2D display, int hops, int lane,
                            List<Point2D.Double> hitPolyline) {
    }
}
