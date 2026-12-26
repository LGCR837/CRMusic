package com.crmusic.legacy.api;

import java.security.MessageDigest;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

public final class Eapi {

    private static final String KEY = "e82ckenh8dichen8";

    private static final String SEP = "-36cd479b6b5-";

    private Eapi() {
    }

    public static String params(String apiPath, String json) {
        String text = json == null ? "{}" : json;
        String digest = md5Hex("nobody" + apiPath + "use" + text + "md5forencrypt");
        String payload = apiPath + SEP + text + SEP + digest;
        return aesEcbHex(payload).toUpperCase();
    }

    private static String aesEcbHex(String text) {
        try {
            Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(KEY.getBytes("UTF-8"), "AES"));
            byte[] enc = cipher.doFinal(text.getBytes("UTF-8"));
            return toHex(enc);
        } catch (Throwable t) {
            return "";
        }
    }

    private static String md5Hex(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            return toHex(md.digest(text.getBytes("UTF-8")));
        } catch (Throwable t) {
            return "";
        }
    }

    private static String toHex(byte[] data) {
        char[] out = new char[data.length * 2];
        final char[] DIGITS = "0123456789abcdef".toCharArray();
        for (int i = 0; i < data.length; i++) {
            int b = data[i] & 0xFF;
            out[i * 2] = DIGITS[b >>> 4];
            out[i * 2 + 1] = DIGITS[b & 0x0F];
        }
        return new String(out);
    }
}
