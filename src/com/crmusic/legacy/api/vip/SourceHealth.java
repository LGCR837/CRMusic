package com.crmusic.legacy.api.vip;

import java.util.HashSet;
import java.util.Set;

public final class SourceHealth {

    public static final String KEY_SERVER = "server";

    private static final Set<String> FAILED = new HashSet<String>();

    private SourceHealth() {
    }

    public static synchronized boolean isFailed(String key) {
        return key != null && FAILED.contains(key);
    }

    public static synchronized void markFailed(String key) {
        if (key != null && key.length() > 0) FAILED.add(key);
    }

    public static synchronized void clearFailed(String key) {
        if (key != null) FAILED.remove(key);
    }

    public static synchronized void clear() {
        FAILED.clear();
    }

    public static boolean isFatal(Throwable t) {
        if (t == null) return false;
        return t instanceof java.net.UnknownHostException
                || t instanceof java.net.SocketTimeoutException
                || t instanceof java.net.ConnectException
                || t instanceof java.net.NoRouteToHostException
                || t instanceof javax.net.ssl.SSLException;
    }

    public static boolean isFatalStatus(int code) {
        return code >= 400 && code != 404;
    }
}
