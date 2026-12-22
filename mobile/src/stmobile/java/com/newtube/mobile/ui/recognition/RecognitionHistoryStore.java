package com.newtube.mobile.ui.recognition;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Lightweight recognition history store using SharedPreferences (no Room migration required). */
final class RecognitionHistoryStore {
    static final class Entry {
        final String title;
        final String artist;
        @Nullable final String album;
        @Nullable final String coverArtUrl;
        final long timestamp;

        Entry(String title, String artist, @Nullable String album, @Nullable String coverArtUrl, long timestamp) {
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.coverArtUrl = coverArtUrl;
            this.timestamp = timestamp;
        }
    }

    private static final String PREFS = "fusion_recognition_history";
    private static final String KEY_ITEMS = "items";
    private static final int MAX_ITEMS = 50;

    private RecognitionHistoryStore() {
    }

    static void add(@NonNull Context context, @NonNull ShazamClient.Result result) {
        List<Entry> list = list(context);
        list.removeIf(e -> e.title.equalsIgnoreCase(result.title) && e.artist.equalsIgnoreCase(result.artist));
        list.add(0, new Entry(result.title, result.artist, result.album, result.coverArtUrl, System.currentTimeMillis()));
        if (list.size() > MAX_ITEMS) {
            list = list.subList(0, MAX_ITEMS);
        }
        save(context, list);
    }

    @NonNull
    static List<Entry> list(@NonNull Context context) {
        List<Entry> out = new ArrayList<>();
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_ITEMS, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String title = o.optString("title", "");
                if (title.isEmpty()) continue;
                out.add(new Entry(
                        title,
                        o.optString("artist", ""),
                        o.has("album") && !o.isNull("album") ? o.optString("album") : null,
                        o.has("cover") && !o.isNull("cover") ? o.optString("cover") : null,
                        o.optLong("ts", 0L)));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static void clear(@NonNull Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_ITEMS).apply();
    }

    private static void save(@NonNull Context context, @NonNull List<Entry> entries) {
        JSONArray arr = new JSONArray();
        try {
            for (Entry e : entries) {
                JSONObject o = new JSONObject();
                o.put("title", e.title);
                o.put("artist", e.artist);
                if (e.album != null) o.put("album", e.album);
                if (e.coverArtUrl != null) o.put("cover", e.coverArtUrl);
                o.put("ts", e.timestamp);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ITEMS, arr.toString()).apply();
    }
}
