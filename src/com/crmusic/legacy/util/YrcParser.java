package com.crmusic.legacy.util;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

public class YrcParser {

    public static class Word {
        public long start;
        public long end;
        public String text;

        public Word(long start, long end, String text) {
            this.start = start;
            this.end = end;
            this.text = text;
        }
    }

    public static class YrcLine {
        public long start;
        public long end;
        public String text;
        public ArrayList<Word> words;
        public boolean meta;

        public YrcLine(long start, long end, String text,
                       ArrayList<Word> words, boolean meta) {
            this.start = start;
            this.end = end;
            this.text = text;
            this.words = words;
            this.meta = meta;
        }
    }

    public static ArrayList<YrcLine> parse(String raw) {
        ArrayList<YrcLine> out = new ArrayList<YrcLine>();
        if (raw == null || raw.length() == 0) return out;

        int pos = 0;
        int len = raw.length();
        while (pos < len) {
            int nl = raw.indexOf('\n', pos);
            if (nl < 0) nl = len;
            String row = raw.substring(pos, nl).trim();
            pos = nl + 1;
            if (row.length() == 0) continue;

            char first = row.charAt(0);
            if (first == '{') {
                YrcLine meta = parseMetaRow(row);
                if (meta != null) out.add(meta);
            } else if (first == '[') {
                YrcLine line = parseLyricRow(row);
                if (line != null) out.add(line);
            }
        }
        return out;
    }

    private static YrcLine parseMetaRow(String row) {
        try {
            JSONObject o = new JSONObject(row);
            long t = o.optLong("t", 0);
            JSONArray c = o.optJSONArray("c");
            StringBuilder sb = new StringBuilder();
            if (c != null) {
                for (int i = 0; i < c.length(); i++) {
                    JSONObject item = c.optJSONObject(i);
                    if (item != null) sb.append(item.optString("tx", ""));
                }
            }
            String text = sb.toString().trim();
            if (text.length() == 0) return null;
            return new YrcLine(t, t, text, null, true);
        } catch (Throwable t) {
            return null;
        }
    }

    private static YrcLine parseLyricRow(String row) {
        int close = row.indexOf(']');
        if (close <= 1) return null;

        String head = row.substring(1, close);
        int comma = head.indexOf(',');
        long lineStart;
        long lineDur = 0;
        try {
            if (comma > 0) {
                lineStart = Long.parseLong(head.substring(0, comma).trim());
                lineDur = Long.parseLong(head.substring(comma + 1).trim());
            } else {
                lineStart = Long.parseLong(head.trim());
            }
        } catch (Throwable t) {
            return null;
        }
        if (lineStart < 0) return null;

        ArrayList<Word> words = new ArrayList<Word>();
        StringBuilder text = new StringBuilder();
        int p = close + 1;
        int n = row.length();
        while (p < n) {
            int lp = row.indexOf('(', p);
            if (lp < 0) break;
            int rp = row.indexOf(')', lp);
            if (rp < 0) break;

            String inner = row.substring(lp + 1, rp);

            int c1 = inner.indexOf(',');
            if (c1 <= 0) {
                p = rp + 1;
                continue;
            }
            int c2 = inner.indexOf(',', c1 + 1);
            long ws;
            long wd;
            try {
                ws = Long.parseLong(inner.substring(0, c1).trim());
                int endIdx = c2 > 0 ? c2 : inner.length();
                wd = Long.parseLong(inner.substring(c1 + 1, endIdx).trim());
            } catch (Throwable t) {
                p = rp + 1;
                continue;
            }

            int nextLp = row.indexOf('(', rp + 1);
            String txt = nextLp < 0 ? row.substring(rp + 1) : row.substring(rp + 1, nextLp);
            if (txt.length() > 0) {
                words.add(new Word(ws, ws + (wd > 0 ? wd : 0), txt));
                text.append(txt);
            }
            p = nextLp < 0 ? n : nextLp;
        }

        if (text.length() == 0) return null;
        long lineEnd = lineDur > 0 ? lineStart + lineDur : lineStart;
        return new YrcLine(lineStart, lineEnd, text.toString(), words, false);
    }

    public static ArrayList<Word> pseudoWords(long lineStart, long lineEnd, String text) {
        if (text == null || text.length() == 0) return null;
        long dur = lineEnd - lineStart;
        if (dur <= 0) return null;

        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c != ' ' && c != '\t' && c != '\u3000') count++;
        }
        if (count <= 0) return null;
        long step = dur / count;
        if (step <= 0) step = 1;

        ArrayList<Word> words = new ArrayList<Word>(count);
        int made = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == ' ' || c == '\t' || c == '\u3000') continue;
            long s = lineStart + step * made;
            long e = (made == count - 1) ? lineEnd : (s + step);
            words.add(new Word(s, e, String.valueOf(c)));
            made++;
        }
        return words;
    }
}
