package com.newtube.mobile.ui.recognition;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Pure-Java Shazam discovery client ported from Flow's ShazamClient (GPL-3.0).
 * Posts a DejaVu signature URI to Shazam's Android discovery endpoint and parses the match.
 */
final class ShazamClient {
    static final class Result {
        final String title;
        final String artist;
        @Nullable final String album;
        @Nullable final String coverArtUrl;
        @Nullable final String shazamUrl;

        Result(String title, String artist, @Nullable String album,
               @Nullable String coverArtUrl, @Nullable String shazamUrl) {
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.coverArtUrl = coverArtUrl;
            this.shazamUrl = shazamUrl;
        }
    }

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final String[] USER_AGENTS = {
            "Dalvik/2.1.0 (Linux; U; Android 5.0.2; VS980 4G Build/LRX22G)",
            "Dalvik/1.6.0 (Linux; U; Android 4.4.2; SM-T210 Build/KOT49H)",
            "Dalvik/2.1.0 (Linux; U; Android 5.1.1; SM-P905V Build/LMY47X)",
            "Dalvik/2.1.0 (Linux; U; Android 6.0.1; SM-G920F Build/MMB29K)",
            "Dalvik/2.1.0 (Linux; U; Android 5.0; SM-G900F Build/LRX21T)"
    };
    private static final String[] TIMEZONES = {
            "Europe/Paris", "Europe/London", "America/New_York",
            "America/Los_Angeles", "Asia/Tokyo", "Asia/Dubai"
    };

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build();

    private static final Random RNG = new Random();

    private ShazamClient() {
    }

    @Nullable
    static Result recognize(@NonNull String signatureUri, long sampleDurationMs) throws Exception {
        long timestamp = System.currentTimeMillis() / 1000L;
        String uuid1 = UUID.randomUUID().toString().toUpperCase();
        String uuid2 = UUID.randomUUID().toString();

        JSONObject geo = new JSONObject()
                .put("altitude", RNG.nextDouble() * 400.0 + 100.0)
                .put("latitude", RNG.nextDouble() * 180.0 - 90.0)
                .put("longitude", RNG.nextDouble() * 360.0 - 180.0);

        JSONObject sig = new JSONObject()
                .put("samplems", sampleDurationMs)
                .put("timestamp", timestamp)
                .put("uri", signatureUri);

        JSONObject body = new JSONObject()
                .put("geolocation", geo)
                .put("signature", sig)
                .put("timestamp", timestamp)
                .put("timezone", TIMEZONES[RNG.nextInt(TIMEZONES.length)]);

        String url = "https://amp.shazam.com/discovery/v5/en/US/android/-/tag/" + uuid1 + "/" + uuid2
                + "?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true&video=v3";

        Request request = new Request.Builder()
                .url(url)
                .post(RequestBody.create(JSON, body.toString()))
                .header("User-Agent", USER_AGENTS[RNG.nextInt(USER_AGENTS.length)])
                .header("Content-Language", "en_US")
                .build();

        try (Response response = CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new Exception("HTTP " + response.code());
            }
            JSONObject json = new JSONObject(response.body().string());
            JSONObject track = json.optJSONObject("track");
            if (track == null) {
                return null;
            }
            String title = track.optString("title", "").trim();
            String artist = track.optString("subtitle", "").trim();
            if (title.isEmpty()) {
                return null;
            }
            String album = null;
            JSONArray sections = track.optJSONArray("sections");
            if (sections != null) {
                for (int i = 0; i < sections.length(); i++) {
                    JSONObject s = sections.optJSONObject(i);
                    if (s != null && "SONG".equals(s.optString("type"))) {
                        JSONArray meta = s.optJSONArray("metadata");
                        if (meta != null) {
                            for (int j = 0; j < meta.length(); j++) {
                                JSONObject m = meta.optJSONObject(j);
                                if (m != null && "Album".equals(m.optString("title"))) {
                                    album = m.optString("text", null);
                                    break;
                                }
                            }
                        }
                        break;
                    }
                }
            }
            JSONObject images = track.optJSONObject("images");
            String cover = null;
            if (images != null) {
                cover = images.optString("coverarthq", null);
                if (cover == null || cover.isEmpty()) {
                    cover = images.optString("coverart", null);
                }
            }
            String shazamUrl = track.optString("url", null);
            return new Result(title, artist, album, cover, shazamUrl);
        }
    }
}
