package com.crmusic.legacy.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LrcParser {
    private ArrayList<LrcLine> lines;

    private Pattern timePattern;
    private Pattern secOnlyPattern;
    private Pattern plainSecPattern;

    public static class LrcLine implements Comparable<LrcLine> {
        public long time;
        public String text;

        public LrcLine(long time, String text) {
            this.time = time;
            this.text = text;
        }

        @Override
        public int compareTo(LrcLine other) {
            if (this.time < other.time) return -1;
            if (this.time > other.time) return 1;
            return 0;
        }
    }

    public LrcParser() {
        lines = new ArrayList<LrcLine>();
        timePattern = Pattern.compile("\\[(\\d{1,3}):(\\d{2})[.:](\\d{2,3})(?:-\\d{1,2})?\\]");
        secOnlyPattern = Pattern.compile("\\[(\\d{1,3}):(\\d{2})\\]");
        plainSecPattern = Pattern.compile("\\[(\\d{1,5}(?:\\.\\d{1,3})?)\\]");
    }

    public synchronized ArrayList<LrcLine> parse(String lrcText) {
        lines.clear();
        if (lrcText == null || lrcText.length() == 0) {
            return lines;
        }
        lrcText = lrcText.replace("\uFEFF", "");

        boolean anyTimed = false;
        String[] arr = lrcText.split("\\n");
        for (String line : arr) {
            line = line.trim();
            if (line.length() == 0) continue;

            Matcher matcher = timePattern.matcher(line);

            String text = line.replaceAll("\\[\\d{1,3}:\\d{2}[.:]\\d{2,3}(?:-\\d{1,2})?\\]", "")
                    .replaceAll("\\[\\d{1,3}:\\d{2}\\]", "")
                    .replaceAll("\\[\\d{1,5}(?:\\.\\d{1,3})?\\]", "").trim();
            if (text.length() == 0) continue;

            boolean foundTime = false;
            while (matcher.find()) {
                try {
                    int min = Integer.parseInt(matcher.group(1));
                    int sec = Integer.parseInt(matcher.group(2));
                    String msStr = matcher.group(3);
                    int ms;
                    if (msStr.length() == 2) {
                        ms = Integer.parseInt(msStr) * 10;
                    } else {
                        ms = Integer.parseInt(msStr);
                    }
                    long time = min * 60 * 1000L + sec * 1000L + ms;
                    lines.add(new LrcLine(time, text));
                    foundTime = true;
                    anyTimed = true;
                } catch (NumberFormatException e) {

                }
            }
            if (!foundTime) {

                Matcher m2 = secOnlyPattern.matcher(line);
                while (m2.find()) {
                    try {
                        long time = Integer.parseInt(m2.group(1)) * 60 * 1000L
                                + Integer.parseInt(m2.group(2)) * 1000L;
                        lines.add(new LrcLine(time, text));
                        foundTime = true;
                        anyTimed = true;
                    } catch (NumberFormatException e) {

                    }
                }
            }
            if (!foundTime) {

                Matcher m3 = plainSecPattern.matcher(line);
                while (m3.find()) {
                    try {
                        double s = Double.parseDouble(m3.group(1));
                        if (s < 0 || s > 99999) continue;
                        lines.add(new LrcLine((long) (s * 1000), text));
                        foundTime = true;
                        anyTimed = true;
                    } catch (NumberFormatException e) {

                    }
                }
            }
            if (!foundTime) {
                lines.add(new LrcLine(-1, text));
            }
        }

        if (anyTimed) {

            try {
                Collections.sort(lines, LRC_ORDER);
            } catch (Throwable t) {
                try {
                    stableSortByTime(lines);
                } catch (Throwable ignored) {
                }
            }
        }

        return lines;
    }

    private static final Comparator<LrcLine> LRC_ORDER = new Comparator<LrcLine>() {
        @Override
        public int compare(LrcLine a, LrcLine b) {

            boolean na = a.time < 0, nb = b.time < 0;
            if (na != nb) return na ? 1 : -1;
            if (a.time < b.time) return -1;
            if (a.time > b.time) return 1;
            return 0;
        }
    };

    private static void stableSortByTime(ArrayList<LrcLine> list) {
        int n = list.size();
        for (int i = 1; i < n; i++) {
            LrcLine cur = list.get(i);
            int j = i - 1;
            while (j >= 0 && LRC_ORDER.compare(list.get(j), cur) > 0) {
                list.set(j + 1, list.get(j));
                j--;
            }
            list.set(j + 1, cur);
        }
    }

    public String getPlainText() {
        StringBuilder sb = new StringBuilder();
        for (LrcLine line : lines) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(line.text);
        }
        return sb.toString();
    }

    public synchronized int getCurrentLineIndex(long currentTime) {
        for (int i = lines.size() - 1; i >= 0; i--) {
            long time = lines.get(i).time;
            if (time >= 0 && currentTime >= time) {
                return i;
            }
        }
        return 0;
    }

    public synchronized boolean hasTimedLines() {
        for (LrcLine line : lines) {
            if (line.time >= 0) return true;
        }
        return false;
    }
}
