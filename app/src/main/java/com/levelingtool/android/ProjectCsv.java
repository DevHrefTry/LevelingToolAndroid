package com.levelingtool.android;

import com.levelingtool.android.Survey.Point;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** One readable, locale-independent project. UTF-8, RFC-style quoted fields, no multiline names. */
final class ProjectCsv {
    static final String HEADER = "type,project,units,plane,surface_locked,id,east_m,north_m,staff_m,height_m,latitude,longitude,accuracy_m,captured_ms,boundary_order,point_locked";
    static final int LIMIT = 1024 * 1024;

    private static String quote(String text) {
        // Prefix spreadsheet formula starters. Double a user-supplied prefix for round trips.
        if ("'=+-@".indexOf(text.charAt(0)) >= 0) text = "'" + text;
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    static String write(Survey s) {
        StringBuilder csv = new StringBuilder(HEADER).append("\r\n");
        String[] meta = new String[16];
        java.util.Arrays.fill(meta, "");
        meta[0] = "LEVELING_1";
        meta[1] = quote(s.name);
        meta[2] = s.feet ? "ft" : "cm";
        meta[3] = String.valueOf(s.plane);
        meta[4] = flag(s.frozen);
        csv.append(String.join(",", meta)).append("\r\n");
        for (Point p : s.points.values()) {
            int order = s.boundary.indexOf(p.id) + 1;
            String[] row = {p.id == 0 ? "ZERO" : "POINT", "", "", "", "", String.valueOf(p.id),
                num(p.x), num(p.y), num(p.staff), num(Math.rint(s.height(p)*1e9)/1e9), num(p.lat), num(p.lon), num(p.accuracy),
                String.valueOf(p.time), order > 0 ? String.valueOf(order) : "", flag(s.locks.contains(p.id))};
            csv.append(String.join(",", row)).append("\r\n");
        }
        return csv.toString();
    }

    private static String flag(boolean b) { return b ? "1" : "0"; }
    private static String num(double x) {
        return Double.isNaN(x) ? "" : java.math.BigDecimal.valueOf(x).stripTrailingZeros().toPlainString();
    }
    private static boolean parseFlag(String f) {
        check("0".equals(f) || "1".equals(f));
        return f.equals("1");
    }
    static boolean validName(String name) {
        return !name.trim().isEmpty() && name.length() <= 80 && name.chars().noneMatch(Character::isISOControl);
    }
    static boolean validPoint(Point p) {
        return p.id >= 0 && p.id <= 1000000000 && p.staff >= 0 && p.staff <= 1000
                && Math.abs(p.x) <= 10000 && Math.abs(p.y) <= 10000 && p.time >= 0
                && (p.id != 0 || p.x == 0 && p.y == 0)
                && (p.gps() ? Math.abs(p.lat) <= 90 && Math.abs(p.lon) <= 180 && p.accuracy >= 0
                     && p.accuracy < 1000000 : Double.isNaN(p.lat) && Double.isNaN(p.lon) && Double.isNaN(p.accuracy));
    }
    private static void check(boolean ok) {
        if (!ok) throw new IllegalArgumentException("Invalid Leveling CSV");
    }
    private static String[] parse(String line) {
        check(line != null && line.length() < 4096);
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false, closed = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c != '"') field.append(c);
                else if (i + 1 < line.length() && line.charAt(i + 1) == '"') { field.append('"'); i++; }
                else { quoted = false; closed = true; }
            } else if (c == ',') {
                row.add(field.toString()); field.setLength(0); closed = false;
            } else {
                check(!closed);
                if (c == '"') { check(field.length() == 0); quoted = true; }
                else field.append(c);
            }
        }
        row.add(field.toString());
        check(!quoted && row.size() == 16);
        return row.toArray(new String[0]);
    }

    static Survey read(String input) {
        try {
            return read(new StringReader(input));
        } catch (IOException e) { throw new IllegalArgumentException(e); }
    }

    static Survey read(Reader source) throws IOException {
        StringBuilder buf = new StringBuilder();
        char[] chunk = new char[8192];
        int n;
        while ((n = source.read(chunk)) != -1) {
            check(buf.length() + n <= LIMIT);
            buf.append(chunk, 0, n);
        }
        if (buf.length() > 0 && buf.charAt(0) == '\ufeff') buf.deleteCharAt(0);
        BufferedReader in = new BufferedReader(new StringReader(buf.toString()));
        check(HEADER.equals(in.readLine()));
        String[] meta = parse(in.readLine());
        check(meta[0].equals("LEVELING_1") && (meta[2].equals("cm") || meta[2].equals("ft")));
        String name = meta[1].trim();
        if (name.startsWith("'")) name = name.substring(1);
        check(validName(name));
        Survey s = new Survey(name, meta[2].equals("ft"));
        s.frozen = parseFlag(meta[4]);
        s.plane = Integer.parseInt(meta[3]);
        TreeMap<Integer, Integer> order = new TreeMap<>();
        String line;
        while ((line = in.readLine()) != null) {
            if (line.trim().isEmpty()) continue;
            String[] r = parse(line);
            int id = Integer.parseInt(r[5]);
            check(r[0].equals(id == 0 ? "ZERO" : "POINT") && !s.points.containsKey(id)
                && (id == 0 || s.zero() != null) && s.points.size() <= Survey.MAX_POINTS);
            boolean gps = !r[10].isEmpty();
            check(gps == !r[11].isEmpty() && gps == !r[12].isEmpty());
            Point p = new Point(id, Double.parseDouble(r[6]), Double.parseDouble(r[7]), Double.parseDouble(r[8]),
                gps ? Double.parseDouble(r[10]) : Double.NaN, gps ? Double.parseDouble(r[11]) : Double.NaN,
                gps ? Double.parseDouble(r[12]) : Double.NaN, Long.parseLong(r[13]));
            check(validPoint(p) && gps == p.gps() && (!gps || id == 0 || s.zero().gps()));
            s.points.put(id, p);
            if (!r[14].isEmpty()) {
                int k = Integer.parseInt(r[14]);
                check(id != 0 && k > 0 && order.put(k, id) == null);
            }
            if (parseFlag(r[15])) s.locks.add(id);
        }
        check(order.isEmpty() || order.lastKey() == order.size());
        s.boundary.addAll(order.values());
        check(s.plane >= Survey.HIGH && (s.plane <= 0 || s.points.containsKey(s.plane)));
        return s;
    }
}
