package com.starkforge.browser;

import java.util.ArrayList;
import java.util.List;

/** RFC 4180 CSV: Chrome, Edge, Brave, Firefox sifre disa aktarimlarini okur. */
final class Csv {
    static List<List<String>> parse(String s) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder f = new StringBuilder();
        boolean q = false;
        if (s.startsWith("\uFEFF")) s = s.substring(1);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (q) {
                if (c != '"') f.append(c);
                else if (i + 1 < s.length() && s.charAt(i + 1) == '"') { f.append('"'); i++; }
                else q = false;
            } else if (c == '"') q = true;
            else if (c == ',') { row.add(f.toString()); f.setLength(0); }
            else if (c == '\n') { row.add(f.toString()); f.setLength(0); rows.add(row); row = new ArrayList<>(); }
            else if (c != '\r') f.append(c);
        }
        if (f.length() > 0 || !row.isEmpty()) { row.add(f.toString()); rows.add(row); }
        return rows;
    }

    static String cell(String v) { return "\"" + v.replace("\"", "\"\"") + "\""; }
}
