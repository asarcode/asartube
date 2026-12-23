package com.newtube.mobile.discord;

import android.content.Context;

import com.newtube.mobile.player.Media3PlayerController;

/**
 * Discord Rich Presence is intentionally disabled in AsarTube.
 * Kept as a silent no-op so playback code (Media3PlayerController) remains untouched.
 */
public final class DiscordPresence {
    private DiscordPresence() {
    }

    public static void update(Context context, Media3PlayerController player) {
        // No-op: Discord integration removed in AsarTube.
    }

    static void refresh() {
    }

    static void restart() {
    }
}
