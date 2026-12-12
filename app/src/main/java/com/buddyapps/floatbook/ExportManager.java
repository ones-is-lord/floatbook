package com.buddyapps.floatbook;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.TextUtils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Exports the notebook as .txt, .md, .json and .pdf into
 *   - a user-picked SAF folder (FloatBook/…), and
 *   - the public Downloads/FloatBook folder via MediaStore,
 * plus an internal mirror in filesDir.
 */
public final class ExportManager {

    public static final String FMT_TXT = "txt";
    public static final String FMT_MD = "md";
    public static final String FMT_JSON = "json";
    public static final String FMT_PDF = "pdf";

    public static final String[] ALL_FORMATS = {FMT_TXT, FMT_MD, FMT_JSON, FMT_PDF};

    private ExportManager() {}

    // ------------------------------------------------------------------ formats

    public static boolean isFormatEnabled(Context ctx, String fmt) {
        return Prefs.get(ctx).getBoolean("export_fmt_" + fmt, true);
    }

    public static void setFormatEnabled(Context ctx, String fmt, boolean on) {
        Prefs.get(ctx).edit().putBoolean("export_fmt_" + fmt, on).apply();
    }

    public static String label(String fmt) {
        switch (fmt) {
            case FMT_TXT: return "TXT";
            case FMT_MD: return "MD";
            case FMT_JSON: return "JSON";
            case FMT_PDF: return "PDF";
            default: return fmt.toUpperCase(Locale.US);
        }
    }

    // ------------------------------------------------------------------ text

    public static String formatTxt(NoteItem n) {
        return (TextUtils.isEmpty(n.title) ? "Untitled" : n.title) + "\n" +
                repeat('=', Math.min(60, titleLen(n))) + "\n" +
                "Folder: " + n.folder + (n.pinned ? "  [PINNED]" : "") + "\n" +
                "Updated: " + timestamp(n.updatedAt) + "\n\n" +
                n.content + "\n";
    }

    public static String formatMd(NoteItem n) {
        return "# " + (TextUtils.isEmpty(n.title) ? "Untitled" : n.title) + "\n\n" +
                "> Folder: `" + n.folder + "`" + (n.pinned ? " · **pinned**" : "") +
                " · updated " + timestamp(n.updatedAt) + "\n\n" +
                n.content + "\n";
    }

    public static String clipsTxt(Context ctx) {
        StringBuilder sb = new StringBuilder("FLOATBOOK CLIPBOARD HISTORY\n\n");
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        for (ClipItem c : FloatBookDb.getInstance(ctx).getClips(null, false)) {
            sb.append("[").append(sdf.format(new Date(c.lastUsedAt))).append("] ")
                    .append(c.pinned ? "* " : "")
                    .append(c.content.replace("\n", " ⏎ ")).append("\n");
        }
        return sb.toString();
    }

    public static String clipsMd(Context ctx) {
        StringBuilder sb = new StringBuilder("# FloatBook Clipboard History\n\n");
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        for (ClipItem c : FloatBookDb.getInstance(ctx).getClips(null, false)) {
            sb.append("- ").append(c.pinned ? "**[PIN]** " : "")
                    .append("`").append(sdf.format(new Date(c.lastUsedAt))).append("` ")
                    .append(c.content.replace("\n", " ⏎ ")).append("\n");
        }
        return sb.toString();
    }

    private static int titleLen(NoteItem n) {
        return n.title == null ? 1 : Math.max(1, n.title.length());
    }

    private static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) sb.append(c);
        return sb.toString();
    }

    private static String timestamp(long millis) {
        if (millis <= 0) millis = System.currentTimeMillis();
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(millis));
    }

    // ------------------------------------------------------------------ pdf

    public static byte[] buildPdf(Context ctx) {
        FloatBookDb db = FloatBookDb.getInstance(ctx);
        List<NoteItem> notes = db.getNotes(null, null);

        PdfDocument doc = new PdfDocument();
        final int W = 595, H = 842, margin = 46;

        TextPaint bodyPaint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        bodyPaint.setColor(0xFF141414);
        bodyPaint.setTextSize(11.5f);
        bodyPaint.setTypeface(Typeface.SERIF);

        TextPaint headerPaint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        headerPaint.setColor(0xFF000000);
        headerPaint.setTextSize(8f);
        headerPaint.setTypeface(Typeface.MONOSPACE);

        TextPaint footPaint = new TextPaint(headerPaint);
        footPaint.setColor(0xFF666666);

        SpannableStringBuilder story = new SpannableStringBuilder();
        story.append("FLOATBOOK\n");
        story.setSpan(new StyleSpan(Typeface.BOLD), 0, 9, 0);
        story.setSpan(new RelativeSizeSpan(1.9f), 0, 9, 0);
        story.append("Inverted notebook archive · ")
                .append(timestamp(System.currentTimeMillis())).append("\n\n");

        if (notes.isEmpty()) {
            story.append("(No saved pages yet.)\n\n");
        }
        for (NoteItem n : notes) {
            int start = story.length();
            String title = TextUtils.isEmpty(n.title) ? "Untitled" : n.title;
            story.append(title).append("\n");
            story.setSpan(new StyleSpan(Typeface.BOLD), start, story.length() - 1, 0);
            story.setSpan(new RelativeSizeSpan(1.45f), start, story.length() - 1, 0);
            story.append("#").append(n.folder);
            if (n.pinned) story.append(" · pinned");
            story.append(" · ").append(timestamp(n.updatedAt)).append("\n\n");
            story.setSpan(new RelativeSizeSpan(0.8f), start + title.length(), story.length(), 0);
            story.append(n.content).append("\n\n");
        }

        List<ClipItem> clips = db.getClips(null, false);
        if (!clips.isEmpty()) {
            int start = story.length();
            story.append("Clipboard history\n");
            story.setSpan(new StyleSpan(Typeface.BOLD), start, story.length(), 0);
            story.setSpan(new RelativeSizeSpan(1.3f), start, story.length(), 0);
            story.append("\n");
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
            for (ClipItem c : clips) {
                story.append("• ").append(sdf.format(new Date(c.lastUsedAt))).append("  ")
                        .append(c.content.replace("\n", " ⏎ ")).append("\n");
            }
        }

        int width = W - margin * 2;
        StaticLayout layout = StaticLayout.Builder
                .obtain(story, 0, story.length(), bodyPaint, width)
                .setLineSpacing(0f, 1.12f)
                .setIncludePad(false)
                .build();

        int bodyTop = margin + 18;
        int bodyBottom = H - margin - 18;
        int linesPerPage;
        int line = 0;
        int pageNo = 1;

        while (line < layout.getLineCount()) {
            float used = 0f;
            int first = line;
            while (line < layout.getLineCount()
                    && used + (layout.getLineBottom(line) - layout.getLineTop(line)) <= bodyBottom - bodyTop) {
                used += layout.getLineBottom(line) - layout.getLineTop(line);
                line++;
            }
            if (line == first) line++; // always make progress

            PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(W, H, pageNo).create();
            PdfDocument.Page page = doc.startPage(info);
            Canvas canvas = page.getCanvas();
            canvas.drawColor(Color.WHITE);
            canvas.drawText("FLOATBOOK", margin, margin - 6, headerPaint);
            canvas.drawText("PAGE " + pageNo, W - margin - 44, margin - 6, headerPaint);
            canvas.drawLine(margin, margin, W - margin, margin, headerPaint);
            canvas.drawLine(margin, H - margin, W - margin, H - margin, headerPaint);

            canvas.save();
            canvas.translate(margin, bodyTop - layout.getLineTop(first));
            layout.draw(canvas);
            canvas.restore();

            canvas.drawText("floatbook · " + timestamp(System.currentTimeMillis()),
                    margin, H - margin + 14, footPaint);
            doc.finishPage(page);
            pageNo++;
        }

        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try {
            doc.writeTo(bos);
        } catch (Exception ignored) {
        } finally {
            doc.close();
        }
        return bos.toByteArray();
    }

    // ------------------------------------------------------------------ export

    /** Writes the enabled formats wherever storage is available. Returns a user-facing summary. */
    public static String exportAll(Context ctx) {
        List<String> done = new ArrayList<>();
        FloatBookDb db = FloatBookDb.getInstance(ctx);
        List<NoteItem> notes = db.getNotes(null, null);
        boolean any = isFormatEnabled(ctx, FMT_TXT) || isFormatEnabled(ctx, FMT_MD)
                || isFormatEnabled(ctx, FMT_JSON) || isFormatEnabled(ctx, FMT_PDF);
        if (!any) return "Pick at least one format first";

        // 1. Internal mirror (always current, used for restore)
        SafStorageManager.writeInternalBackup(ctx);
        done.add("internal");

        // 2. SAF folder chosen by the user
        if (SafStorageManager.hasValidSafFolder(ctx)) {
            try {
                SafStorageManager.writeExportTree(ctx, notes);
                done.add("chosen folder");
            } catch (Exception ignored) {
            }
        }

        // 3. Public Downloads/FloatBook
        try {
            if (writeDownloads(ctx, notes)) done.add("Downloads/FloatBook");
        } catch (Exception ignored) {
        }

        if (notes.isEmpty()) return "Exported empty notebook to " + TextUtils.join(" + ", done);
        return "Exported " + notes.size() + " pages (" + enabledList(ctx) + ") to "
                + TextUtils.join(" + ", done);
    }

    public static String enabledList(Context ctx) {
        List<String> parts = new ArrayList<>();
        for (String f : ALL_FORMATS) {
            if (isFormatEnabled(ctx, f)) parts.add(label(f));
        }
        return TextUtils.join("/", parts);
    }

    private static boolean writeDownloads(Context ctx, List<NoteItem> notes) throws Exception {
        if (Build.VERSION.SDK_INT < 29) return writeLegacyDownloads(ctx, notes);

        ContentResolver cr = ctx.getContentResolver();
        int written = 0;

        if (isFormatEnabled(ctx, FMT_TXT)) {
            for (NoteItem n : notes) {
                written += putDownload(cr, "Download/FloatBook/notes",
                        fileBase(n) + ".txt", "text/plain", formatTxt(n).getBytes(StandardCharsets.UTF_8));
            }
            putDownload(cr, "Download/FloatBook",
                    "Clipboard_History.txt", "text/plain", clipsTxt(ctx).getBytes(StandardCharsets.UTF_8));
        }
        if (isFormatEnabled(ctx, FMT_MD)) {
            for (NoteItem n : notes) {
                written += putDownload(cr, "Download/FloatBook/notes",
                        fileBase(n) + ".md", "text/markdown", formatMd(n).getBytes(StandardCharsets.UTF_8));
            }
            putDownload(cr, "Download/FloatBook",
                    "Clipboard_History.md", "text/markdown", clipsMd(ctx).getBytes(StandardCharsets.UTF_8));
        }
        if (isFormatEnabled(ctx, FMT_JSON)) {
            putDownload(cr, "Download/FloatBook", "floatbook_backup.json",
                    "application/json",
                    FloatBookDb.getInstance(ctx).exportJsonString().getBytes(StandardCharsets.UTF_8));
        }
        if (isFormatEnabled(ctx, FMT_PDF)) {
            byte[] pdf = buildPdf(ctx);
            if (pdf.length > 0) {
                putDownload(cr, "Download/FloatBook", "FloatBook.pdf",
                        "application/pdf", pdf);
            }
        }
        return written > 0;
    }

    private static int putDownload(ContentResolver cr, String relativePath, String name,
                                   String mime, byte[] data) throws Exception {
        Uri existing = findDownload(cr, relativePath, name);
        if (existing != null) {
            try (OutputStream os = cr.openOutputStream(existing, "wt")) {
                if (os == null) return 0;
                os.write(data);
                os.flush();
            }
            return 1;
        }

        ContentValues cv = new ContentValues();
        cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        cv.put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath);
        cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
        if (uri == null) return 0;
        try (OutputStream os = cr.openOutputStream(uri, "wt")) {
            if (os == null) return 0;
            os.write(data);
            os.flush();
        }
        ContentValues done = new ContentValues();
        done.put(MediaStore.MediaColumns.IS_PENDING, 0);
        cr.update(uri, done, null, null);
        return 1;
    }

    private static Uri findDownload(ContentResolver cr, String relativePath, String name) {
        try (android.database.Cursor c = cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.MediaColumns._ID},
                MediaStore.MediaColumns.DISPLAY_NAME + "=? AND "
                        + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                new String[]{name, relativePath + "/"}, null)) {
            if (c != null && c.moveToFirst()) {
                return android.content.ContentUris.withAppendedId(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0));
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    @SuppressWarnings("deprecation")
    private static boolean writeLegacyDownloads(Context ctx, List<NoteItem> notes) throws Exception {
        File root = new File(android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_DOWNLOADS), "FloatBook");
        File notesDir = new File(root, "notes");
        if (!notesDir.exists() && !notesDir.mkdirs()) return false;

        for (NoteItem n : notes) {
            if (isFormatEnabled(ctx, FMT_TXT)) {
                writeFile(new File(notesDir, fileBase(n) + ".txt"),
                        formatTxt(n).getBytes(StandardCharsets.UTF_8));
            }
            if (isFormatEnabled(ctx, FMT_MD)) {
                writeFile(new File(notesDir, fileBase(n) + ".md"),
                        formatMd(n).getBytes(StandardCharsets.UTF_8));
            }
        }
        if (isFormatEnabled(ctx, FMT_JSON)) {
            writeFile(new File(root, "floatbook_backup.json"),
                    FloatBookDb.getInstance(ctx).exportJsonString().getBytes(StandardCharsets.UTF_8));
        }
        if (isFormatEnabled(ctx, FMT_PDF)) {
            writeFile(new File(root, "FloatBook.pdf"), buildPdf(ctx));
        }
        return true;
    }

    public static void writeFile(File f, byte[] data) throws Exception {
        File parent = f.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(data);
            fos.flush();
        }
    }

    public static String fileBase(NoteItem n) {
        String base = (n.id > 0 ? n.id + "_" : "") + (TextUtils.isEmpty(n.title) ? "untitled" : n.title);
        String clean = base.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (clean.length() > 48) clean = clean.substring(0, 48);
        return clean;
    }

    public static String exportToInternal(Context ctx) {
        File dir = new File(ctx.getFilesDir(), "floatbook_export");
        if (!dir.exists()) dir.mkdirs();
        File notesDir = new File(dir, "notes");
        if (!notesDir.exists()) notesDir.mkdirs();
        try {
            List<NoteItem> notes = FloatBookDb.getInstance(ctx).getNotes(null, null);
            for (NoteItem n : notes) {
                writeFile(new File(notesDir, fileBase(n) + ".txt"),
                        formatTxt(n).getBytes(StandardCharsets.UTF_8));
                writeFile(new File(notesDir, fileBase(n) + ".md"),
                        formatMd(n).getBytes(StandardCharsets.UTF_8));
            }
            writeFile(new File(dir, "floatbook_backup.json"),
                    FloatBookDb.getInstance(ctx).exportJsonString().getBytes(StandardCharsets.UTF_8));
            writeFile(new File(dir, "FloatBook.pdf"), buildPdf(ctx));
            return "Internal export ready";
        } catch (Exception e) {
            return "Internal export failed: " + e.getMessage();
        }
    }
}
