package com.buddyapps.floatbook;

import android.content.ContentResolver;
import android.content.Context;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.text.TextUtils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Handles both Internal storage backup (filesDir/floatbook_backup.json + .md files)
 * and External SAF (Storage Access Framework) folder sync using DocumentsContract directly.
 */
public final class SafStorageManager {
    private static final ExecutorService IO_EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Runnable pendingInternalBackup;

    private SafStorageManager() {}

    public static void scheduleBackup(Context ctx, boolean syncSaf) {
        final Context app = ctx.getApplicationContext();
        IO_EXEC.execute(() -> {
            writeInternalBackup(app);
            if (syncSaf && Prefs.isAutoSyncSaf(app) && hasValidSafFolder(app)) {
                try {
                    writeAutoSyncTree(app);
                } catch (Exception ignored) {
                }
            }
        });
    }

    /** Light auto-sync: JSON backup + markdown/text pages, no PDF rendering. */
    public static void writeAutoSyncTree(Context ctx) throws Exception {
        String raw = Prefs.getSafTreeUri(ctx);
        if (TextUtils.isEmpty(raw)) return;
        ContentResolver cr = ctx.getContentResolver();
        Uri treeUri = Uri.parse(raw);
        Uri rootDoc = DocumentsContract.buildDocumentUriUsingTree(
                treeUri, DocumentsContract.getTreeDocumentId(treeUri));
        Uri fb = findOrCreateDir(cr, treeUri, rootDoc, "FloatBook");
        if (fb == null) return;
        Uri notesDir = findOrCreateDir(cr, treeUri, fb, "notes");
        if (notesDir == null) return;

        writeOrReplaceSafFile(cr, treeUri, fb, "application/json",
                "floatbook_backup.json", FloatBookDb.getInstance(ctx).exportJsonString());
        for (NoteItem n : FloatBookDb.getInstance(ctx).getNotes(null, null)) {
            writeOrReplaceSafFile(cr, treeUri, notesDir, "text/markdown",
                    ExportManager.fileBase(n) + ".md", ExportManager.formatMd(n));
            writeOrReplaceSafFile(cr, treeUri, notesDir, "text/plain",
                    ExportManager.fileBase(n) + ".txt", ExportManager.formatTxt(n));
        }
    }

    public static void scheduleInternalOnlyBackup(Context ctx) {
        final Context app = ctx.getApplicationContext();
        if (pendingInternalBackup != null) {
            MAIN.removeCallbacks(pendingInternalBackup);
        }
        pendingInternalBackup = () -> IO_EXEC.execute(() -> writeInternalBackup(app));
        MAIN.postDelayed(pendingInternalBackup, 2500);
    }

    public static void writeInternalBackup(Context ctx) {
        try {
            FloatBookDb db = FloatBookDb.getInstance(ctx);
            File dir = new File(ctx.getFilesDir(), "floatbook_internal");
            if (!dir.exists()) dir.mkdirs();

            File jsonFile = new File(dir, "floatbook_backup.json");
            try (FileOutputStream fos = new FileOutputStream(jsonFile)) {
                fos.write(db.exportJsonString().getBytes(StandardCharsets.UTF_8));
            }

            File notesDir = new File(dir, "notes");
            if (!notesDir.exists()) notesDir.mkdirs();
            for (NoteItem n : db.getNotes(null, null)) {
                String fname = sanitizeFileName(n.id + "_" + n.title) + ".md";
                File nf = new File(notesDir, fname);
                try (FileOutputStream fos = new FileOutputStream(nf)) {
                    fos.write(formatMarkdown(n).getBytes(StandardCharsets.UTF_8));
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static boolean hasValidSafFolder(Context ctx) {
        String raw = Prefs.getSafTreeUri(ctx);
        if (TextUtils.isEmpty(raw)) return false;
        Uri treeUri = Uri.parse(raw);
        for (UriPermission p : ctx.getContentResolver().getPersistedUriPermissions()) {
            if (p.getUri().equals(treeUri) && p.isWritePermission()) {
                return true;
            }
        }
        return false;
    }

    public static String getSafSummary(Context ctx) {
        String raw = Prefs.getSafTreeUri(ctx);
        if (TextUtils.isEmpty(raw) || !hasValidSafFolder(ctx)) {
            return "Not connected (tap Choose Folder)";
        }
        Uri u = Uri.parse(raw);
        String last = u.getLastPathSegment();
        return last != null ? last : raw;
    }

    public static String getSummaryLong(Context ctx) {
        if (!hasValidSafFolder(ctx)) return "Not linked — exports go to Downloads/FloatBook";
        return getSafSummary(ctx) + " → FloatBook/";
    }

    public static String exportToSaf(Context ctx) {
        String raw = Prefs.getSafTreeUri(ctx);
        if (TextUtils.isEmpty(raw) || !hasValidSafFolder(ctx)) {
            return "No SAF folder selected";
        }
        try {
            ContentResolver cr = ctx.getContentResolver();
            Uri treeUri = Uri.parse(raw);
            Uri rootDoc = DocumentsContract.buildDocumentUriUsingTree(
                    treeUri, DocumentsContract.getTreeDocumentId(treeUri));

            FloatBookDb db = FloatBookDb.getInstance(ctx);

            // 1. Write floatbook_backup.json
            writeOrReplaceSafFile(cr, treeUri, rootDoc, "application/json",
                    "floatbook_backup.json", db.exportJsonString());

            // 2. Write Clipboard_History.md
            StringBuilder clipsMd = new StringBuilder("# FloatBook Clipboard History\n\n");
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
            for (ClipItem c : db.getClips(null, false)) {
                clipsMd.append(c.pinned ? "- **[PINNED]** " : "- ");
                clipsMd.append("(").append(sdf.format(new Date(c.lastUsedAt))).append(") ");
                clipsMd.append(c.content.replace("\n", " ⏎ ")).append("\n");
            }
            writeOrReplaceSafFile(cr, treeUri, rootDoc, "text/markdown",
                    "Clipboard_History.md", clipsMd.toString());

            // 3. Create Notes subfolder and write .md files
            Uri notesDir = findOrCreateDir(cr, treeUri, rootDoc, "Notes");
            List<NoteItem> notes = db.getNotes(null, null);
            if (notesDir != null) {
                for (NoteItem n : notes) {
                    String name = sanitizeFileName(n.id + "_" + n.title) + ".md";
                    writeOrReplaceSafFile(cr, treeUri, notesDir, "text/markdown",
                            name, formatMarkdown(n));
                }
            }
            return "Exported " + notes.size() + " notes + clips to external folder";
        } catch (Exception e) {
            return "SAF export error: " + e.getMessage();
        }
    }

    /** Creates (if needed) the FloatBook folder inside the chosen tree and returns its doc uri. */
    public static Uri ensureFloatBookFolder(Context ctx) {
        String raw = Prefs.getSafTreeUri(ctx);
        if (TextUtils.isEmpty(raw)) return null;
        try {
            ContentResolver cr = ctx.getContentResolver();
            Uri treeUri = Uri.parse(raw);
            Uri rootDoc = DocumentsContract.buildDocumentUriUsingTree(
                    treeUri, DocumentsContract.getTreeDocumentId(treeUri));
            return findOrCreateDir(cr, treeUri, rootDoc, "FloatBook");
        } catch (Exception e) {
            return null;
        }
    }

    /** Writes the enabled formats into the chosen tree under FloatBook/. */
    public static void writeExportTree(Context ctx, List<NoteItem> notes) throws Exception {
        String raw = Prefs.getSafTreeUri(ctx);
        if (TextUtils.isEmpty(raw)) return;
        ContentResolver cr = ctx.getContentResolver();
        Uri treeUri = Uri.parse(raw);
        Uri rootDoc = DocumentsContract.buildDocumentUriUsingTree(
                treeUri, DocumentsContract.getTreeDocumentId(treeUri));

        Uri fb = findOrCreateDir(cr, treeUri, rootDoc, "FloatBook");
        if (fb == null) return;
        Uri notesDir = findOrCreateDir(cr, treeUri, fb, "notes");

        if (ExportManager.isFormatEnabled(ctx, ExportManager.FMT_TXT)) {
            for (NoteItem n : notes) {
                writeOrReplaceSafFile(cr, treeUri, notesDir, "text/plain",
                        ExportManager.fileBase(n) + ".txt", ExportManager.formatTxt(n));
            }
            writeOrReplaceSafFile(cr, treeUri, fb, "text/plain",
                    "Clipboard_History.txt", ExportManager.clipsTxt(ctx));
        }
        if (ExportManager.isFormatEnabled(ctx, ExportManager.FMT_MD)) {
            for (NoteItem n : notes) {
                writeOrReplaceSafFile(cr, treeUri, notesDir, "text/markdown",
                        ExportManager.fileBase(n) + ".md", ExportManager.formatMd(n));
            }
            writeOrReplaceSafFile(cr, treeUri, fb, "text/markdown",
                    "Clipboard_History.md", ExportManager.clipsMd(ctx));
        }
        if (ExportManager.isFormatEnabled(ctx, ExportManager.FMT_JSON)) {
            writeOrReplaceSafFile(cr, treeUri, fb, "application/json",
                    "floatbook_backup.json", FloatBookDb.getInstance(ctx).exportJsonString());
        }
        if (ExportManager.isFormatEnabled(ctx, ExportManager.FMT_PDF)) {
            byte[] pdf = ExportManager.buildPdf(ctx);
            if (pdf.length > 0) {
                writeOrReplaceSafBytes(cr, treeUri, fb, "application/pdf", "FloatBook.pdf", pdf);
            }
        }
    }

    private static void writeOrReplaceSafBytes(ContentResolver cr, Uri treeUri, Uri parentDoc,
                                               String mime, String name, byte[] data) throws Exception {
        Uri doc = findChild(cr, treeUri, parentDoc, name);
        if (doc == null) {
            doc = DocumentsContract.createDocument(cr, parentDoc, mime, name);
        }
        if (doc == null) return;
        try (OutputStream os = cr.openOutputStream(doc, "wt")) {
            if (os != null) {
                os.write(data);
                os.flush();
            }
        }
    }

    public static String importFromSaf(Context ctx) {
        String raw = Prefs.getSafTreeUri(ctx);
        if (TextUtils.isEmpty(raw) || !hasValidSafFolder(ctx)) {
            return "No SAF folder selected";
        }
        try {
            ContentResolver cr = ctx.getContentResolver();
            Uri treeUri = Uri.parse(raw);
            Uri rootDoc = DocumentsContract.buildDocumentUriUsingTree(
                    treeUri, DocumentsContract.getTreeDocumentId(treeUri));
            Uri backupDoc = findChild(cr, treeUri, rootDoc, "floatbook_backup.json");
            if (backupDoc == null) {
                return "floatbook_backup.json not found in folder";
            }
            String json = readText(cr, backupDoc);
            int count = FloatBookDb.getInstance(ctx).importJsonString(json);
            return "Imported " + count + " new items from external folder";
        } catch (Exception e) {
            return "SAF import error: " + e.getMessage();
        }
    }

    private static String formatMarkdown(NoteItem n) {
        return "# " + n.title + "\n" +
                "_Folder: " + n.folder + (n.pinned ? " | Pinned" : "") + "_\n\n" +
                n.content + "\n";
    }

    private static String sanitizeFileName(String s) {
        String clean = s.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (clean.length() > 48) clean = clean.substring(0, 48);
        return clean;
    }

    private static Uri findChild(ContentResolver cr, Uri treeUri, Uri parentDoc, String displayName) {
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri, DocumentsContract.getDocumentId(parentDoc));
        try (Cursor c = cr.query(childrenUri,
                new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                null, null, null)) {
            if (c != null) {
                while (c.moveToNext()) {
                    String name = c.getString(1);
                    if (displayName.equals(name)) {
                        return DocumentsContract.buildDocumentUriUsingTree(treeUri, c.getString(0));
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static Uri findOrCreateDir(ContentResolver cr, Uri treeUri, Uri parentDoc, String dirName) {
        Uri existing = findChild(cr, treeUri, parentDoc, dirName);
        if (existing != null) return existing;
        try {
            return DocumentsContract.createDocument(cr, parentDoc,
                    DocumentsContract.Document.MIME_TYPE_DIR, dirName);
        } catch (Exception e) {
            return null;
        }
    }

    private static void writeOrReplaceSafFile(ContentResolver cr, Uri treeUri, Uri parentDoc,
                                              String mime, String name, String text) throws Exception {
        Uri doc = findChild(cr, treeUri, parentDoc, name);
        if (doc == null) {
            doc = DocumentsContract.createDocument(cr, parentDoc, mime, name);
        }
        if (doc == null) return;
        try (OutputStream os = cr.openOutputStream(doc, "wt")) {
            if (os != null) {
                os.write(text.getBytes(StandardCharsets.UTF_8));
                os.flush();
            }
        }
    }

    private static String readText(ContentResolver cr, Uri doc) throws Exception {
        try (InputStream is = cr.openInputStream(doc);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            if (is == null) return "";
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return bos.toString("UTF-8");
        }
    }
}
