package com.crmusic.legacy.util;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class PreferenceCompat {
    private PreferenceCompat() {}

    public static Set<String> getStringSet(SharedPreferences prefs, String key) {
        String json = prefs.getString(key, null);
        if (json == null || json.length() == 0) return new HashSet<String>();
        try {
            JSONArray arr = new JSONArray(json);

            java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<String>();
            for (int i = 0; i < arr.length(); i++) set.add(arr.getString(i));
            return set;
        } catch (JSONException e) {
            return new java.util.LinkedHashSet<String>();
        }
    }

    public static SharedPreferences.Editor putStringSet(SharedPreferences.Editor editor, String key, Set<String> values) {
        JSONArray arr = new JSONArray();
        for (String v : values) arr.put(v);
        return editor.putString(key, arr.toString());
    }
}
