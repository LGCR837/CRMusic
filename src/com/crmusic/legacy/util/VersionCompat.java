package com.crmusic.legacy.util;

public final class VersionCompat {

    private VersionCompat() {
    }

    public static boolean isNewer(String a, String b) {
        int[] pa = parse(a), pb = parse(b);
        if (pa == null || pb == null) return false;
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int x = i < pa.length ? pa[i] : 0;
            int y = i < pb.length ? pb[i] : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    private static int[] parse(String s) {
        if (s == null) return null;
        java.util.ArrayList<Integer> list = new java.util.ArrayList<Integer>();
        int i = 0, len = s.length();
        while (i < len) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                int v = 0;
                while (i < len && s.charAt(i) >= '0' && s.charAt(i) <= '9') {
                    v = v * 10 + (s.charAt(i) - '0');
                    i++;
                }
                list.add(v);
            } else {
                i++;
            }
        }
        if (list.isEmpty()) return null;
        int[] out = new int[list.size()];
        for (int k = 0; k < out.length; k++) out[k] = list.get(k);
        return out;
    }
}
