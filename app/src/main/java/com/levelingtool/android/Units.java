package com.levelingtool.android;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

final class Units {
    final Survey s;
    final String rod, distance;
    final Locale locale;
    Units(Survey s, Locale locale) {
        this.s = s;
        this.locale = locale;
        rod = s.feet ? "ft" : "cm";
        distance = s.feet ? "ft" : "m";
    }
    String num(double x, int digits) {
        DecimalFormat format = new DecimalFormat("0", DecimalFormatSymbols.getInstance(locale));
        format.setMaximumFractionDigits(digits);
        format.setGroupingUsed(false);
        if (Math.abs(x) < 0.5 * Math.pow(10, -digits)) x = 0;
        return format.format(x);
    }
    String raw(double m, boolean reading) {
        return num(m / (reading ? s.staffUnit() : s.horizontalUnit()), 6);
    }
    String staff(double m) { return num(m / s.staffUnit(), s.feet ? 3 : 2) + " " + rod; }
    String delta(double m) { return (m > 0.00005 ? "+" : "") + staff(m); }
    String length(double m) { return num(m / s.horizontalUnit(), 2) + " " + distance; }
    String area(double a) { return num(a / Math.pow(s.horizontalUnit(), 2), 2) + " " + distance + "²"; }
    String volume(double v) {
        double n = v / Math.pow(s.horizontalUnit(), 3);
        return (n > 1e-10 && n < 0.001 ? "< " + num(0.001, 3) : num(n, 3)) + " " + distance + "³";
    }
    String yards(double v) { return num(v / Math.pow(3 * Survey.FOOT, 3), 3) + " yd³"; }
    static double parse(CharSequence input) {
        String str = input.toString().trim().replace(',', '.').replace('−', '-');
        if (!str.matches("[+-]?(?:[0-9]+\\.?[0-9]*|\\.[0-9]+)")) return Double.NaN;
        try { return Double.parseDouble(str); }
        catch (NumberFormatException e) { return Double.NaN; }
    }
}
