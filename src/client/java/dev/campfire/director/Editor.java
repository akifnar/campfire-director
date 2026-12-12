package dev.campfire.director;

import java.util.Locale;

/**
 * The shot being edited in the panel and timeline, and everything you can do with it.
 * No Minecraft classes here: camera capture, chat and particles go through Studio, which is the
 * version-specific layer.
 */
public final class Editor {
    /** The shot being edited. Panel points, templates and the timeline all work on this one. */
    static Shot shot = new Shot();
    /** Index of the selected key in the timeline, or -1. */
    static int selected = -1;
    /** Playhead position in seconds. */
    static double playhead = 0;
    /** Seconds added after the last key when a new key is appended. */
    static final double SPACING = 3;

    // ---- editing

    /** Appends a key at the current camera, spaced after the last one. */
    static void addKeyAtEnd(double[] cam) {
        double t = shot.keys.isEmpty() ? 0 : shot.duration() + SPACING;
        setKeyAt(t, cam);
    }

    /** Puts a key at time t from a camera pose (x, y, z, yaw, pitch); replaces a key within 0.05 s. */
    static void setKeyAt(double t, double[] cam) {
        t = Math.max(0, t);
        Shot.Key k = null;
        for (int i = 0; i < shot.keys.size(); i++) if (Math.abs(shot.keys.get(i).t - t) < 0.05) { k = shot.keys.get(i); selected = i; }
        if (k == null) {
            k = new Shot.Key();
            k.t = t;
            shot.keys.add(k);
        }
        k.x = cam[0]; k.y = cam[1]; k.z = cam[2]; k.yaw = cam[3]; k.pitch = cam[4];
        shot.normalize();
        selected = shot.keys.indexOf(k);
    }

    static void removeLast() {
        if (!shot.keys.isEmpty()) shot.keys.remove(shot.keys.size() - 1);
        selected = Math.min(selected, shot.keys.size() - 1);
    }

    static void removeSelected() {
        if (selected >= 0 && selected < shot.keys.size()) shot.keys.remove(selected);
        shot.normalize();
        selected = Math.min(selected, shot.keys.size() - 1);
    }

    static void clear() {
        String name = shot.name;
        shot = new Shot();
        shot.name = name;
        selected = -1;
        playhead = 0;
    }

    static Shot.Key selectedKey() {
        return selected >= 0 && selected < shot.keys.size() ? shot.keys.get(selected) : null;
    }

    /** Moves the selected key to a new time, keeping it between its neighbours. */
    static void moveSelected(double t) {
        Shot.Key k = selectedKey();
        if (k == null) return;
        double lo = selected > 0 ? shot.keys.get(selected - 1).t + 0.05 : 0;
        double hi = selected < shot.keys.size() - 1 ? shot.keys.get(selected + 1).t - 0.05 : 600;
        if (selected == 0) { k.t = 0; return; } // the first key always starts the shot
        k.t = Math.max(lo, Math.min(hi, t));
    }

    /** Scales all key times so the shot lasts the given number of seconds. */
    static void setLength(double seconds) {
        double d = shot.duration();
        if (shot.keys.size() < 2) return;
        if (d <= 0) { shot.retime(seconds); return; }
        double f = seconds / d;
        for (Shot.Key k : shot.keys) k.t *= f;
        playhead = Math.min(playhead * f, seconds);
    }

    static void cycleEase() {
        Shot.Key k = selectedKey();
        if (k == null) return;
        k.ease = switch (k.ease == null ? "linear" : k.ease) {
            case "linear" -> "smooth";
            case "smooth" -> "in";
            case "in" -> "out";
            default -> "linear";
        };
    }

    static String easeLabel(String e) {
        return switch (e == null ? "linear" : e) {
            case "smooth" -> "smooth";
            case "in" -> "speed up";
            case "out" -> "slow down";
            default -> "steady";
        };
    }

    static void loadTemplate(String name, double[] subject, double[] from, double secs, double scale) {
        String keep = shot.name;
        shot = Templates.make(name, subject, from, secs, scale);
        shot.name = keep;
        playhead = shot.duration() + SPACING; // K adds after the template, not over its first key
        Studio.keepAboveGround(net.minecraft.client.Minecraft.getInstance(), shot);
        selected = -1;
    }

    /** Loads a saved shot; K then appends after it. */
    static void load(String file) throws Exception {
        shot = Shot.load(file);
        loadedFile = file;
        selected = -1;
        playhead = shot.duration() + SPACING;
    }

    // ---- playback

    /** Plays the shot from the playhead (or the start). Returns an error message or null. */
    /** Where the current playback started, in seconds (for the timeline's moving playhead). */
    static double playStart = 0;
    /** The saved shot file last loaded or saved, for "Load next". */
    static String loadedFile = null;

    static String play(boolean record, boolean fromPlayhead) {
        if (shot.keys.size() < 2) return "Add at least two keys first.";
        shot.normalize();
        double d = shot.duration();
        // from the playhead, unless it sits at (or past) the end: then play the whole shot
        double start = fromPlayhead && playhead < d - 0.05 ? playhead : 0;
        if (record) {
            String r = Studio.startRecording("shot-" + System.currentTimeMillis());
            if (r != null) return r;
        }
        Studio.beforeShot();
        playStart = start;
        Director.playShot(shot, start);
        Studio.shotActive = true;
        return null;
    }

    /** Shows the camera at the playhead without playing (timeline scrubbing). */
    static void previewAt(double t) {
        if (Studio.shotActive) return; // a shot is playing or recording: don't freeze it
        playhead = Math.max(0, Math.min(t, shot.duration() + SPACING));
        if (shot.keys.isEmpty()) return;
        Director.scrubShot(shot, Math.min(playhead, shot.duration()));
    }

    static void stopPreview() {
        if (Director.scrubbing()) Director.mode = Director.Mode.NONE;
        Director.scrubTime = -1;
    }

    static String summary() {
        int n = shot.keys.size();
        if (n == 0) return "No keys yet. Fly to where the shot starts and add a key.";
        if (n == 1) return "1 key. Fly somewhere else and add another.";
        return String.format(Locale.ROOT, "%d keys, %.1f s", n, shot.duration());
    }

    private Editor() { }
}
