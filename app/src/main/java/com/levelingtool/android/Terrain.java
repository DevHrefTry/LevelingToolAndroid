package com.levelingtool.android;

import com.levelingtool.android.Survey.Point;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Piecewise-linear terrain over one simple, possibly concave, footprint. */
final class Terrain {
    enum Status { MORE, CROSSED, DUPLICATE, DEGENERATE, OK }
    static final double EPS = 1e-8;
    final Survey s;
    final ArrayList<Face> faces = new ArrayList<>();
    final List<Point> samples = new ArrayList<>();
    final List<Point> outline = new ArrayList<>();
    final List<Patch> patches = new ArrayList<>();
    Status status = Status.MORE;
    double area, cut, fill, low, high, level;
    boolean weakGps;

    static final class Face {
        final Point a, b, c;
        Face(Point a, Point b, Point c) {
            this.a = a;
            if (cross(a, b, c) > 0) { this.b = b; this.c = c; }
            else { this.c = b; this.b = c; }
        }
        double twiceArea() { return cross(a, b, c); }
        boolean contains(Point p) {
            return cross(a, b, p) >= -EPS && cross(b, c, p) >= -EPS && cross(c, a, p) >= -EPS;
        }
    }

    static final class Vertex {
        final double x, y, z;
        Vertex(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
        Vertex intersect(Vertex b) {
            double t = z / (z - b.z);
            return new Vertex(x + (b.x - x) * t, y + (b.y - y) * t, 0);
        }
    }

    static final class Patch {
        final List<Vertex> polygon;
        final int sign;
        Patch(List<Vertex> polygon, int sign) { this.polygon = polygon; this.sign = sign; }
        double volume() {
            Vertex a = polygon.get(0);
            double result = 0;
            for (int i = 2; i < polygon.size(); i++) {
                Vertex b = polygon.get(i - 1), c = polygon.get(i);
                double twiceArea = Math.abs((b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x));
                result += twiceArea * Math.abs(a.z + b.z + c.z) / 6;
            }
            return result;
        }
    }

    Terrain(Survey s) {
        this.s = s;
        for (int id : s.boundary) {
            if (id == 0 || !s.points.containsKey(id)) { status = Status.DEGENERATE; return; }
            outline.add(s.points.get(id));
        }
        if (outline.size() < 3) return;
        int n = outline.size();
        double twice = 0;
        for (int i = 0; i < n; i++) {
            Point a = outline.get(i), b = outline.get((i + 1) % n);
            twice += cross(outline.get(0), a, b);
            for (int j = i + 1; j < n; j++) {
                if (sameXY(a, outline.get(j))) { status = Status.DUPLICATE; return; }
            }
        }
        for (int i = 0; i < n; i++) {
            Point a = outline.get(i), b = outline.get((i + 1) % n), c = outline.get((i + 2) % n);
            if (onSegment(a, b, c) || onSegment(b, c, a)) { status = Status.DEGENERATE; return; }
            for (int j = i + 2; j < n; j++) {
                if (i == 0 && j == n - 1) continue;
                if (intersects(a, b, outline.get(j), outline.get((j + 1) % n))) {
                    status = Status.CROSSED; return;
                }
            }
        }
        status = Status.DEGENERATE;
        if (Math.abs(twice) <= EPS) return;
        if (twice < 0) Collections.reverse(outline);
        List<Point> ring = new ArrayList<>(outline);
        // Straight-edge samples are reinserted after triangulation, preserving their heights.
        for (int i = n - 1; i >= 0 && ring.size() > 3; i--) {
            int m = ring.size();
            if (onSegment(ring.get((i + m - 1) % m), ring.get((i + 1) % m), ring.get(i))) ring.remove(i);
        }
        Set<Point> corners = new HashSet<>(ring);
        if (!ears(ring)) return;
        low = Double.POSITIVE_INFINITY;
        high = Double.NEGATIVE_INFINITY;
        for (Point p : s.points.values()) {
            if (p.id == 0 || !inside(p)) continue;
            for (Point q : samples) {
                if (sameXY(p, q)) { status = Status.DUPLICATE; return; }
                if ((p.gps() || q.gps()) && Math.hypot(p.x - q.x, p.y - q.y)
                    <= (p.gps() ? p.accuracy : 0) + (q.gps() ? q.accuracy : 0)) weakGps = true;
            }
            if (!corners.contains(p) && !insert(p)) return;
            samples.add(p);
            low = Math.min(low, s.height(p));
            high = Math.max(high, s.height(p));
        }
        improveMesh();
        if (s.plane == Survey.LOW) level = low;
        else if (s.plane == Survey.HIGH) level = high;
        else if (s.plane > 0 && s.points.containsKey(s.plane)) level = s.height(s.points.get(s.plane));
        for (Face t : faces) {
            area += t.twiceArea() / 2;
            Vertex[] v = {vertex(t.a), vertex(t.b), vertex(t.c)};
            // Clip each face on z = 0 before integrating. Opposite signs must never cancel.
            if (v[0].z == 0 && v[1].z == 0 && v[2].z == 0) {
                patches.add(new Patch(java.util.Arrays.asList(v), 0));
            } else {
                cut += clip(v, 1);
                fill += clip(v, -1);
            }
        }
        if (Math.abs(area - Math.abs(twice) / 2) <= Math.max(1e-7, 1e-8 * area)) status = Status.OK;
    }

    Vertex vertex(Point p) { return new Vertex(p.x, p.y, s.height(p) - level); }

    private double clip(Vertex[] v, int sign) {
        ArrayList<Vertex> poly = new ArrayList<>(4);
        for (int i = 0; i < 3; i++) {
            Vertex a = v[i], b = v[(i + 1) % 3];
            if (sign * a.z >= 0) poly.add(a);
            if (a.z * b.z < 0) poly.add(a.intersect(b));
        }
        if (poly.size() < 3) return 0;
        Patch patch = new Patch(poly, sign);
        patches.add(patch);
        return patch.volume();
    }

    private static double cross(Point a, Point b, Point p) {
        return (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x);
    }
    private static boolean sameXY(Point a, Point b) {
        return Math.hypot(a.x - b.x, a.y - b.y) < 0.0001;
    }
    private static boolean onSegment(Point a, Point b, Point p) {
        return Math.abs(cross(a, b, p)) <= EPS
            && (p.x - a.x) * (p.x - b.x) + (p.y - a.y) * (p.y - b.y) <= EPS;
    }
    private static boolean intersects(Point a, Point b, Point c, Point d) {
        return onSegment(a,b,c) || onSegment(a,b,d) || onSegment(c,d,a) || onSegment(c,d,b)
            || ((cross(a,b,c) > 0) != (cross(a,b,d) > 0) && (cross(c,d,a) > 0) != (cross(c,d,b) > 0));
    }
    private boolean inside(Point p) {
        boolean inside = false;
        Point a = outline.get(outline.size() - 1);
        for (Point b : outline) {
            if (onSegment(a,b,p)) return true;
            if ((b.y > p.y) != (a.y > p.y) && p.x < (a.x - b.x) * (p.y - b.y) / (a.y - b.y) + b.x)
                inside = !inside;
            a = b;
        }
        return inside;
    }

    private boolean ears(List<Point> ring) {
        while (ring.size() > 3) {
            boolean found = false;
            int n = ring.size();
            for (int i = 0; i < n; i++) {
                Point a = ring.get((i+n-1)%n), b = ring.get(i), c = ring.get((i+1)%n);
                if (cross(a,b,c) <= EPS) continue;
                Face ear = new Face(a,b,c);
                boolean clear = true;
                for (Point q : ring) {
                    if (q != a && q != b && q != c && ear.contains(q)) { clear = false; break; }
                }
                if (clear) {
                    faces.add(ear);
                    ring.remove(i);
                    found = true; break;
                }
            }
            if (!found) return false;
        }
        Face last = new Face(ring.get(0), ring.get(1), ring.get(2));
        if (last.twiceArea() <= EPS) return false;
        faces.add(last);
        return true;
    }

    private boolean insert(Point p) {
        boolean found = false;
        for (int i = faces.size() - 1; i >= 0; i--) {
            Face t = faces.get(i);
            if (!t.contains(p)) continue;
            found = true;
            faces.remove(i);
            add(t.a, t.b, p);
            add(t.b, t.c, p);
            add(t.c, t.a, p);
        }
        return found;
    }
    private void add(Point a, Point b, Point p) {
        if (cross(a,b,p) > EPS) faces.add(new Face(a,b,p));
    }

    // Only shared diagonals are flippable. Footprint edges remain constrained.
    private void improveMesh() {
        for (int pass = 0; pass < 32; pass++) {
            Map<Long, Integer> edges = new HashMap<>();
            boolean[] changed = new boolean[faces.size()];
            boolean more = false;
            for (int i = 0; i < faces.size(); i++) {
                Face t = faces.get(i);
                Point[] v = {t.a, t.b, t.c};
                for (int k = 0; k < 3; k++) {
                    Point a = v[k], b = v[(k+1)%3], p = v[(k+2)%3];
                    long key = ((long)Math.min(a.id,b.id) << 32) | Math.max(a.id,b.id);
                    Integer j = edges.put(key, i);
                    if (j == null || changed[j]) continue;
                    Face other = faces.get(j);
                    Point q = other.a != a && other.a != b ? other.a :
                              other.b != a && other.b != b ? other.b : other.c;
                    double left = cross(p,q,a), right = cross(p,q,b);
                    if (Math.abs(left) <= EPS || Math.abs(right) <= EPS || (left > 0) == (right > 0)) continue;
                    double ax = a.x - q.x, ay = a.y - q.y, bx = b.x - q.x, by = b.y - q.y;
                    double px = p.x - q.x, py = p.y - q.y;
                    double test = (ax*ax+ay*ay)*(bx*py-by*px) - (bx*bx+by*by)*(ax*py-ay*px)
                                + (px*px+py*py)*(ax*by-ay*bx);
                    double scale = ax*ax+ay*ay+bx*bx+by*by+px*px+py*py;
                    if (test > scale*scale*1e-12) {
                        faces.set(i, new Face(p,q,a));
                        faces.set(j, new Face(p,q,b));
                        more = changed[i] = changed[j] = true;
                        break;
                    }
                }
            }
            if (!more) break;
        }
    }

    static List<Integer> hull(Survey s) {
        ArrayList<Point> pts = new ArrayList<>();
        for (Point q : s.points.values()) if (q.id != 0) pts.add(q);
        pts.sort(Comparator.comparingDouble((Point p) -> p.x).thenComparingDouble(p -> p.y));
        ArrayList<Integer> result = new ArrayList<>();
        if (pts.size() < 3) return result;
        for (int i = 0; i < 2; i++) {
            List<Point> chain = new ArrayList<>();
            for (Point p : pts) {
                while (chain.size() >= 2 && cross(chain.get(chain.size()-2), chain.get(chain.size()-1), p) <= EPS)
                    chain.remove(chain.size()-1);
                chain.add(p);
            }
            for (int j = 0; j < chain.size() - 1; j++) result.add(chain.get(j).id);
            Collections.reverse(pts);
        }
        return result;
    }
}
