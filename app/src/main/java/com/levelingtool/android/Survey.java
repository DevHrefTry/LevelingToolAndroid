package com.levelingtool.android;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/** All lengths are in metres, including staff readings. Point 0 is a datum only. */
final class Survey {
    static final int LOW = -1, HIGH = -2;
    static final double FOOT = 0.3048;
    static final int MAX_POINTS = 1000;
    String name;
    boolean feet, frozen;
    int plane;
    final LinkedHashMap<Integer, Point> points = new LinkedHashMap<>();
    final List<Integer> boundary = new ArrayList<>();
    final Set<Integer> locks = new HashSet<>();

    Survey(String name, boolean feet) {
        this.name = name;
        this.feet = feet;
    }

    Survey copy() {
        Survey s = new Survey(name, feet);
        s.frozen = frozen;
        s.plane = plane;
        s.points.putAll(points);
        s.boundary.addAll(boundary);
        s.locks.addAll(locks);
        return s;
    }

    Point zero() { return points.get(0); }
    int size() { return Math.max(0, points.size() - 1); }
    double height(Point p) { return zero().staff - p.staff; }
    double horizontalUnit() { return feet ? FOOT : 1; }
    double staffUnit() { return feet ? FOOT : 0.01; }

    int nextId() {
        int n = 1;
        for (int id : points.keySet()) n = Math.max(n, id + 1);
        return n;
    }

    void remove(int id) {
        if (id == 0 || frozen || locks.contains(id)) throw new IllegalStateException();
        points.remove(id);
        boundary.remove(Integer.valueOf(id));
        if (plane == id) plane = 0;
    }

    boolean canRestore(Survey target) {
        if (frozen) return false;
        for (int id : locks) {
            Point p = points.get(id);
            if (p == null || !p.same(target.points.get(id))) return false;
        }
        return true;
    }

    static final class Point {
        final int id;
        final double x, y, staff, lat, lon, accuracy;
        final long time;
        Point(int id, double x, double y, double staff, double lat, double lon, double accuracy, long time) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.staff = staff;
            this.lat = lat;
            this.lon = lon;
            this.accuracy = accuracy;
            this.time = time;
        }
        static Point manual(int id, double x, double y, double staff) {
            return new Point(id, x, y, staff, Double.NaN, Double.NaN, Double.NaN, System.currentTimeMillis());
        }
        boolean gps() { return Double.isFinite(lat); }
        Point reading(double newReading) {
            return new Point(id, x, y, newReading, lat, lon, accuracy, time);
        }
        boolean same(Point b) {
            return b != null && id == b.id && x == b.x && y == b.y && staff == b.staff && time == b.time
                && Double.compare(lat, b.lat) == 0 && Double.compare(lon, b.lon) == 0
                && Double.compare(accuracy, b.accuracy) == 0;
        }
        // Local east/north tangent approximation at the benchmark, using WGS84 radii.
        static Point fromGps(int id, Point zero, double lat, double lon, double accuracy, long time, double staff) {
            if (id == 0) return new Point(0, 0, 0, staff, lat, lon, accuracy, time);
            if (zero == null || !zero.gps()) throw new IllegalArgumentException();
            double phi = Math.toRadians(zero.lat), e2 = 0.0066943799901413165;
            double w2 = 1 - e2 * Math.sin(phi) * Math.sin(phi);
            double radius = 6378137.0 / Math.sqrt(w2);
            double dx = Math.toRadians(Math.IEEEremainder(lon - zero.lon, 360.0)) * radius * Math.cos(phi);
            double dy = Math.toRadians(lat - zero.lat) * radius * (1 - e2) / w2;
            return new Point(id, dx, dy, staff, lat, lon, accuracy, time);
        }
    }

    static Survey example(String title) {
        Survey s = new Survey(title, false);
        double[][] values = {{0,0,165}, {2,2,170}, {3,12,160}, {11,14,145}, {17,10,154},
            {14,3,179}, {9,1,173}, {9,8,157}, {6,5,168}};
        for (int i = 0; i < values.length; i++) {
            double[] v = values[i];
            s.points.put(i, Point.manual(i, v[0], v[1], v[2] / 100));
            if (i > 0 && i < 7) s.boundary.add(i);
        }
        return s;
    }
}
