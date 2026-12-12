package com.buddyapps.floatbook;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Font catalog: built-in Android families plus user fonts imported from storage
 * (kept in filesDir/fonts, cached as Typefaces).
 */
public final class Fonts {
    public static final String CUSTOM_PREFIX = "file:";

    public static final class Option {
        public final String key;
        public final String label;
        public final String family;
        public final String asset;

        Option(String key, String label, String family) {
            this(key, label, family, null);
        }

        Option(String key, String label, String family, String asset) {
            this.key = key;
            this.label = label;
            this.family = family;
            this.asset = asset;
        }
    }

    /** Bundled pen fonts (OFL): handwriting, script, and two blackletter faces. */
    public static final String HANDWRITING_ASSET = "fonts/caveat_bold.ttf";

    private static final Option[] BUILTIN = new Option[]{
            new Option("sans", "Sans", "sans-serif"),
            new Option("serif", "Serif", "serif"),
            new Option("hand", "Handwriting", null, HANDWRITING_ASSET),
            new Option("script", "Script", null, "fonts/dancing_script_bold.ttf"),
            new Option("mono", "Mono", "monospace"),
            new Option("cond", "Condensed", "sans-serif-condensed"),
            new Option("light", "Light", "sans-serif-light"),
            new Option("medium", "Medium", "sans-serif-medium"),
            new Option("black", "Black", "sans-serif-black"),
            new Option("serifmono", "Serif Mono", "serif-monospace"),
            new Option("casual", "Casual", "casual"),
            new Option("cursive", "Cursive", "cursive"),
            new Option("smallcaps", "Small Caps", "sans-serif-smallcaps"),
            new Option("elegant", "Elegant", "serif"),
            new Option("oldenglish", "Old English", null, "fonts/oldenglish.ttf"),
            new Option("gothic", "Gothic", null, "fonts/gothic_bold.ttf"),
    };

    private static final Map<String, Typeface> CACHE = new HashMap<>();

    private Fonts() {}

    public static List<Option> builtins() {
        List<Option> list = new ArrayList<>();
        for (Option o : BUILTIN) list.add(o);
        return list;
    }

    public static String labelFor(String key) {
        if (key == null) return "Sans";
        if (key.startsWith(CUSTOM_PREFIX)) return key.substring(CUSTOM_PREFIX.length());
        for (Option o : BUILTIN) {
            if (o.key.equals(key)) return o.label;
        }
        return "Sans";
    }

    public static Typeface typefaceFor(Context ctx) {
        String key = Prefs.getFontKey(ctx);
        return resolve(ctx, key);
    }

    private static Typeface resolve(Context ctx, String key) {
        if (key == null) key = "sans";
        Typeface cached = CACHE.get(key);
        if (cached != null) return cached;

        Typeface tf = null;
        if (key.startsWith(CUSTOM_PREFIX)) {
            File f = new File(fontDir(ctx), key.substring(CUSTOM_PREFIX.length()));
            if (f.exists()) {
                try {
                    tf = Typeface.createFromFile(f);
                } catch (Exception ignored) {
                    tf = null;
                }
            }
            if (tf == null) tf = Typeface.SANS_SERIF;
        } else {
            Option match = null;
            for (Option o : BUILTIN) {
                if (o.key.equals(key)) {
                    match = o;
                    break;
                }
            }
            if (match != null && match.asset != null) {
                try {
                    tf = Typeface.createFromAsset(ctx.getAssets(), match.asset);
                } catch (Exception ignored) {
                    tf = null;
                }
            }
            if (tf == null) {
                String family = match != null ? match.family : null;
                if (family == null) family = "sans-serif";
                try {
                    tf = Typeface.create(family, Typeface.NORMAL);
                } catch (Exception ignored) {
                    tf = Typeface.SANS_SERIF;
                }
            }
        }
        CACHE.put(key, tf);
        return tf;
    }

    /** Large handwritten wordmark face for the notebook's top margin. */
    public static Typeface handwriting(Context ctx) {
        Typeface cached = CACHE.get("__heading");
        if (cached != null) return cached;
        Typeface tf = null;
        try {
            tf = Typeface.createFromAsset(ctx.getAssets(), HANDWRITING_ASSET);
        } catch (Exception ignored) {
            tf = null;
        }
        if (tf == null) {
            try {
                tf = Typeface.create("cursive", Typeface.BOLD);
            } catch (Exception ignored) {
                tf = Typeface.SANS_SERIF;
            }
        }
        CACHE.put("__heading", tf);
        return tf;
    }

    /** A typeface for a specific key without touching preferences (chips preview). */
    public static Typeface preview(Context ctx, String key) {
        return resolve(ctx, key);
    }

    public static File fontDir(Context ctx) {
        File dir = new File(ctx.getFilesDir(), "fonts");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static List<String> customFonts(Context ctx) {
        List<String> names = new ArrayList<>();
        File[] files = fontDir(ctx).listFiles();
        if (files == null) return names;
        for (File f : files) {
            if (f.isFile()) names.add(f.getName());
        }
        return names;
    }

    /**
     * Copies a picked TTF/OTF into app storage and makes it the active body font.
     * Returns the stored file name, or null when it could not be read.
     */
    public static String importFont(Context ctx, Uri uri) {
        String display = "font.ttf";
        try (Cursor c = ctx.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) {
                display = c.getString(0);
            }
        } catch (Exception ignored) {
        }

        String safe = display.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (!safe.toLowerCase().endsWith(".ttf") && !safe.toLowerCase().endsWith(".otf")) {
            safe = safe + ".ttf";
        }
        if (safe.length() > 64) safe = safe.substring(safe.length() - 64);

        File target = new File(fontDir(ctx), safe);
        try (InputStream in = ctx.getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(target)) {
            if (in == null) return null;
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            out.flush();
        } catch (Exception e) {
            return null;
        }

        // Validate that Android can actually parse it.
        try {
            Typeface.createFromFile(target);
        } catch (Exception e) {
            target.delete();
            return null;
        }

        CACHE.remove(CUSTOM_PREFIX + safe);
        Prefs.setFontKey(ctx, CUSTOM_PREFIX + safe);
        return safe;
    }

    public static void deleteCustomFont(Context ctx, String storedName) {
        if (storedName == null) return;
        new File(fontDir(ctx), storedName).delete();
        CACHE.remove(CUSTOM_PREFIX + storedName);
        String current = Prefs.getFontKey(ctx);
        if (current != null && current.equals(CUSTOM_PREFIX + storedName)) {
            Prefs.setFontKey(ctx, "sans");
        }
    }
}
