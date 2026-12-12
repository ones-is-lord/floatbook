package com.buddyapps.floatbook;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class FloatBookDb extends SQLiteOpenHelper {
    private static final String DB_NAME = "floatbook.db";
    private static final int DB_VERSION = 2;
    private static final int MAX_UNPINNED_CLIPS = 200;
    public static final int MAX_OPEN_PAGES = 30;

    public interface DataListener {
        void onDataChanged();
    }

    private static volatile FloatBookDb instance;
    private final Context appCtx;
    private final CopyOnWriteArrayList<DataListener> listeners = new CopyOnWriteArrayList<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private FloatBookDb(Context ctx) {
        super(ctx.getApplicationContext(), DB_NAME, null, DB_VERSION);
        this.appCtx = ctx.getApplicationContext();
    }

    public static FloatBookDb getInstance(Context ctx) {
        if (instance == null) {
            synchronized (FloatBookDb.class) {
                if (instance == null) {
                    instance = new FloatBookDb(ctx);
                }
            }
        }
        return instance;
    }

    public void addListener(DataListener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public void removeListener(DataListener l) {
        listeners.remove(l);
    }

    private void notifyChanged(boolean syncExternal) {
        mainHandler.post(() -> {
            for (DataListener l : listeners) {
                l.onDataChanged();
            }
        });
        SafStorageManager.scheduleBackup(appCtx, syncExternal);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS notes (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "title TEXT NOT NULL," +
                "content TEXT NOT NULL," +
                "folder TEXT NOT NULL DEFAULT 'Notes'," +
                "pinned INTEGER NOT NULL DEFAULT 0," +
                "created_at INTEGER NOT NULL," +
                "updated_at INTEGER NOT NULL)");

        db.execSQL("CREATE TABLE IF NOT EXISTS clips (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "content TEXT NOT NULL," +
                "source_hint TEXT NOT NULL DEFAULT ''," +
                "pinned INTEGER NOT NULL DEFAULT 0," +
                "use_count INTEGER NOT NULL DEFAULT 1," +
                "created_at INTEGER NOT NULL," +
                "last_used_at INTEGER NOT NULL)");

        createOpenPagesTable(db);
        seedInitialData(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            createOpenPagesTable(db);
        }
    }

    private void createOpenPagesTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS open_pages (" +
                "tab_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "note_id INTEGER NOT NULL DEFAULT -1," +
                "title TEXT NOT NULL DEFAULT ''," +
                "content TEXT NOT NULL DEFAULT ''," +
                "folder TEXT NOT NULL DEFAULT 'Notes'," +
                "pinned INTEGER NOT NULL DEFAULT 0," +
                "dirty INTEGER NOT NULL DEFAULT 0," +
                "tab_order INTEGER NOT NULL DEFAULT 0," +
                "updated_at INTEGER NOT NULL)");
    }

    private void seedInitialData(SQLiteDatabase db) {
        long now = System.currentTimeMillis();
        ContentValues n1 = new ContentValues();
        n1.put("title", "FloatBook Quick Guide");
        n1.put("content",
                "Welcome to FloatBook (Inverted OLED Notepad + Clipboard).\n\n" +
                "• Multi-Page Tabs: Open multiple notes & unsaved drafts at once; they persist even across reboots.\n" +
                "• Edge Tab / Floating Bubble: Tap to open over any app.\n" +
                "• Keyboard Mode: Switch keyboards to FloatBook Pad to paste directly.\n" +
                "• Accessibility / Shizuku: Enables 1-tap PASTE into other apps & background clipboard sync.\n" +
                "• Storage: Saved locally in SQLite + auto/manual export to your SAF folder.");
        n1.put("folder", "Notes");
        n1.put("pinned", 1);
        n1.put("created_at", now);
        n1.put("updated_at", now);
        long id1 = db.insert("notes", null, n1);

        ContentValues n2 = new ContentValues();
        n2.put("title", "Dev / Debug Snippets");
        n2.put("content",
                "adb logcat -d -t 100\n" +
                "dumpsys activity top | head -n 40\n" +
                "cmd appops get com.buddyapps.floatbook\n");
        n2.put("folder", "Debug");
        n2.put("pinned", 0);
        n2.put("created_at", now - 1000);
        n2.put("updated_at", now - 1000);
        db.insert("notes", null, n2);

        // Start with the welcome guide open in tab 1
        ContentValues tab = new ContentValues();
        tab.put("note_id", id1);
        tab.put("title", "FloatBook Quick Guide");
        tab.put("content", n1.getAsString("content"));
        tab.put("folder", "Notes");
        tab.put("pinned", 1);
        tab.put("dirty", 0);
        tab.put("tab_order", 0);
        tab.put("updated_at", now);
        db.insert("open_pages", null, tab);
    }

    // --- OPEN PAGES (PERSISTENT TABS) ---

    public synchronized List<OpenPage> getOpenPages() {
        List<OpenPage> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT tab_id,note_id,title,content,folder,pinned,dirty,tab_order,updated_at " +
                "FROM open_pages ORDER BY tab_order ASC, tab_id ASC", null)) {
            while (c.moveToNext()) {
                out.add(readOpenPage(c));
            }
        }
        return out;
    }

    public synchronized OpenPage getOpenPage(long tabId) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT tab_id,note_id,title,content,folder,pinned,dirty,tab_order,updated_at " +
                "FROM open_pages WHERE tab_id=?", new String[]{String.valueOf(tabId)})) {
            if (c.moveToFirst()) return readOpenPage(c);
        }
        return null;
    }

    public synchronized OpenPage openNoteInTab(NoteItem note) {
        SQLiteDatabase db = getWritableDatabase();
        if (note != null && note.id > 0) {
            try (Cursor c = db.rawQuery(
                    "SELECT tab_id,note_id,title,content,folder,pinned,dirty,tab_order,updated_at " +
                    "FROM open_pages WHERE note_id=? LIMIT 1",
                    new String[]{String.valueOf(note.id)})) {
                if (c.moveToFirst()) {
                    OpenPage existing = readOpenPage(c);
                    Prefs.setActiveTabId(appCtx, existing.tabId);
                    return existing;
                }
            }
        }

        int count = getOpenPagesCount(db);
        if (count >= MAX_OPEN_PAGES) {
            // Keep clean limit without losing dirty drafts if possible: close oldest non-dirty tab
            db.execSQL("DELETE FROM open_pages WHERE tab_id IN (" +
                    "SELECT tab_id FROM open_pages ORDER BY dirty ASC, updated_at ASC LIMIT 1)");
        }

        int maxOrder = getMaxTabOrder(db) + 1;
        long now = System.currentTimeMillis();
        ContentValues cv = new ContentValues();
        cv.put("note_id", note != null ? note.id : -1L);
        cv.put("title", note != null && note.title != null ? note.title : "");
        cv.put("content", note != null && note.content != null ? note.content : "");
        cv.put("folder", note != null && !TextUtils.isEmpty(note.folder) ? note.folder : "Notes");
        cv.put("pinned", note != null && note.pinned ? 1 : 0);
        cv.put("dirty", 0);
        cv.put("tab_order", maxOrder);
        cv.put("updated_at", now);
        long tabId = db.insert("open_pages", null, cv);

        OpenPage p = new OpenPage(
                tabId,
                cv.getAsLong("note_id"),
                cv.getAsString("title"),
                cv.getAsString("content"),
                cv.getAsString("folder"),
                cv.getAsInteger("pinned") == 1,
                false,
                maxOrder,
                now);
        Prefs.setActiveTabId(appCtx, tabId);
        return p;
    }

    public synchronized OpenPage ensureAtLeastOneOpenPage() {
        List<OpenPage> pages = getOpenPages();
        if (!pages.isEmpty()) {
            long activeId = Prefs.getActiveTabId(appCtx);
            for (OpenPage p : pages) {
                if (p.tabId == activeId) return p;
            }
            Prefs.setActiveTabId(appCtx, pages.get(0).tabId);
            return pages.get(0);
        }
        return openNoteInTab(null);
    }

    public synchronized void updateOpenPageDraft(OpenPage page) {
        if (page == null || page.tabId <= 0) return;
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        page.updatedAt = now;
        ContentValues cv = new ContentValues();
        cv.put("note_id", page.noteId);
        cv.put("title", page.title == null ? "" : page.title);
        cv.put("content", page.content == null ? "" : page.content);
        cv.put("folder", TextUtils.isEmpty(page.folder) ? "Notes" : page.folder);
        cv.put("pinned", page.pinned ? 1 : 0);
        cv.put("dirty", page.dirty ? 1 : 0);
        cv.put("updated_at", now);
        db.update("open_pages", cv, "tab_id=?", new String[]{String.valueOf(page.tabId)});
        // Mirror lightweight internal backup without heavy external SAF churn per keystroke
        SafStorageManager.scheduleInternalOnlyBackup(appCtx);
    }

    public synchronized long saveOpenPageToNotes(OpenPage page) {
        if (page == null) return -1;
        NoteItem n = new NoteItem();
        n.id = page.noteId;
        n.title = page.title;
        n.content = page.content;
        n.folder = page.folder;
        n.pinned = page.pinned;
        long savedId = saveNote(n);
        page.noteId = savedId;
        page.title = n.title;
        page.dirty = false;
        updateOpenPageDraft(page);
        return savedId;
    }

    public synchronized void closeOpenPage(long tabId) {
        getWritableDatabase().delete("open_pages", "tab_id=?", new String[]{String.valueOf(tabId)});
        SafStorageManager.scheduleInternalOnlyBackup(appCtx);
    }

    private int getOpenPagesCount(SQLiteDatabase db) {
        try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM open_pages", null)) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    private int getMaxTabOrder(SQLiteDatabase db) {
        try (Cursor c = db.rawQuery("SELECT COALESCE(MAX(tab_order), 0) FROM open_pages", null)) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    private OpenPage readOpenPage(Cursor c) {
        return new OpenPage(
                c.getLong(0),
                c.getLong(1),
                c.getString(2),
                c.getString(3),
                c.getString(4),
                c.getInt(5) == 1,
                c.getInt(6) == 1,
                c.getInt(7),
                c.getLong(8)
        );
    }

    // --- NOTES ---

    public synchronized long saveNote(NoteItem note) {
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        ContentValues cv = new ContentValues();
        String title = note.title == null ? "" : note.title.trim();
        String content = note.content == null ? "" : note.content;
        if (title.isEmpty()) {
            String firstLine = content.trim().split("\\r?\\n")[0];
            if (firstLine.length() > 36) firstLine = firstLine.substring(0, 36) + "…";
            title = firstLine.isEmpty() ? "Untitled Page" : firstLine;
        }
        cv.put("title", title);
        cv.put("content", content);
        cv.put("folder", TextUtils.isEmpty(note.folder) ? "Notes" : note.folder);
        cv.put("pinned", note.pinned ? 1 : 0);
        cv.put("updated_at", now);

        long id = note.id;
        if (id > 0) {
            db.update("notes", cv, "id=?", new String[]{String.valueOf(id)});
        } else {
            cv.put("created_at", now);
            id = db.insert("notes", null, cv);
            note.id = id;
            note.createdAt = now;
        }
        note.title = title;
        note.updatedAt = now;
        notifyChanged(true);
        return id;
    }

    public synchronized void deleteNote(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("notes", "id=?", new String[]{String.valueOf(id)});
        // If an open page pointed to this deleted note, detach note_id or mark draft
        db.execSQL("UPDATE open_pages SET note_id=-1 WHERE note_id=?", new Object[]{id});
        notifyChanged(true);
    }

    public synchronized void toggleNotePin(long id) {
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        db.execSQL("UPDATE notes SET pinned = CASE WHEN pinned=1 THEN 0 ELSE 1 END, updated_at=? WHERE id=?",
                new Object[]{now, id});
        db.execSQL("UPDATE open_pages SET pinned = CASE WHEN pinned=1 THEN 0 ELSE 1 END WHERE note_id=?",
                new Object[]{id});
        notifyChanged(true);
    }

    public synchronized NoteItem getNote(long id) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,title,content,folder,pinned,created_at,updated_at FROM notes WHERE id=?",
                new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) return readNote(c);
        }
        return null;
    }

    public synchronized List<NoteItem> getNotes(String query, String folderFilter) {
        List<NoteItem> out = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                "SELECT id,title,content,folder,pinned,created_at,updated_at FROM notes WHERE 1=1");
        List<String> args = new ArrayList<>();
        if (!TextUtils.isEmpty(folderFilter) && !"All".equals(folderFilter)) {
            sql.append(" AND folder=?");
            args.add(folderFilter);
        }
        if (!TextUtils.isEmpty(query)) {
            sql.append(" AND (title LIKE ? OR content LIKE ? OR folder LIKE ?)");
            String q = "%" + query.trim() + "%";
            args.add(q);
            args.add(q);
            args.add(q);
        }
        sql.append(" ORDER BY pinned DESC, updated_at DESC");
        try (Cursor c = getReadableDatabase().rawQuery(sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) out.add(readNote(c));
        }
        return out;
    }

    private NoteItem readNote(Cursor c) {
        return new NoteItem(
                c.getLong(0),
                c.getString(1),
                c.getString(2),
                c.getString(3),
                c.getInt(4) == 1,
                c.getLong(5),
                c.getLong(6)
        );
    }

    // --- CLIPS ---

    public synchronized long recordClip(String content, String sourceHint) {
        if (content == null || content.trim().isEmpty()) return -1;
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();

        try (Cursor c = db.rawQuery("SELECT id, use_count, pinned FROM clips WHERE content=? LIMIT 1",
                new String[]{content})) {
            if (c.moveToFirst()) {
                long existingId = c.getLong(0);
                int count = c.getInt(1);
                ContentValues cv = new ContentValues();
                cv.put("last_used_at", now);
                cv.put("use_count", count + 1);
                if (!TextUtils.isEmpty(sourceHint)) {
                    cv.put("source_hint", sourceHint);
                }
                db.update("clips", cv, "id=?", new String[]{String.valueOf(existingId)});
                notifyChanged(false);
                return existingId;
            }
        }

        ContentValues cv = new ContentValues();
        cv.put("content", content);
        cv.put("source_hint", sourceHint == null ? "" : sourceHint);
        cv.put("pinned", 0);
        cv.put("use_count", 1);
        cv.put("created_at", now);
        cv.put("last_used_at", now);
        long id = db.insert("clips", null, cv);

        db.execSQL("DELETE FROM clips WHERE pinned=0 AND id NOT IN (" +
                "SELECT id FROM clips WHERE pinned=0 ORDER BY last_used_at DESC LIMIT ?)",
                new Object[]{MAX_UNPINNED_CLIPS});

        notifyChanged(false);
        return id;
    }

    public synchronized void bumpClipUsed(long id) {
        getWritableDatabase().execSQL(
                "UPDATE clips SET use_count = use_count + 1, last_used_at=? WHERE id=?",
                new Object[]{System.currentTimeMillis(), id});
        notifyChanged(false);
    }

    public synchronized void toggleClipPin(long id) {
        getWritableDatabase().execSQL(
                "UPDATE clips SET pinned = CASE WHEN pinned=1 THEN 0 ELSE 1 END WHERE id=?",
                new Object[]{id});
        notifyChanged(true);
    }

    public synchronized void deleteClip(long id) {
        getWritableDatabase().delete("clips", "id=?", new String[]{String.valueOf(id)});
        notifyChanged(false);
    }

    public synchronized void clearUnpinnedClips() {
        getWritableDatabase().delete("clips", "pinned=0", null);
        notifyChanged(false);
    }

    public synchronized List<ClipItem> getClips(String query, boolean pinnedOnly) {
        List<ClipItem> out = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                "SELECT id,content,source_hint,pinned,use_count,created_at,last_used_at FROM clips WHERE 1=1");
        List<String> args = new ArrayList<>();
        if (pinnedOnly) {
            sql.append(" AND pinned=1");
        }
        if (!TextUtils.isEmpty(query)) {
            sql.append(" AND (content LIKE ? OR source_hint LIKE ?)");
            String q = "%" + query.trim() + "%";
            args.add(q);
            args.add(q);
        }
        sql.append(" ORDER BY pinned DESC, last_used_at DESC");
        try (Cursor c = getReadableDatabase().rawQuery(sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) {
                out.add(new ClipItem(
                        c.getLong(0),
                        c.getString(1),
                        c.getString(2),
                        c.getInt(3) == 1,
                        c.getInt(4),
                        c.getLong(5),
                        c.getLong(6)
                ));
            }
        }
        return out;
    }

    public synchronized String exportJsonString() {
        try {
            JSONObject root = new JSONObject();
            root.put("app", "FloatBook");
            root.put("exportedAt", System.currentTimeMillis());

            JSONArray notesArr = new JSONArray();
            for (NoteItem n : getNotes(null, null)) {
                JSONObject o = new JSONObject();
                o.put("id", n.id);
                o.put("title", n.title);
                o.put("content", n.content);
                o.put("folder", n.folder);
                o.put("pinned", n.pinned);
                o.put("createdAt", n.createdAt);
                o.put("updatedAt", n.updatedAt);
                notesArr.put(o);
            }
            root.put("notes", notesArr);

            JSONArray openArr = new JSONArray();
            for (OpenPage p : getOpenPages()) {
                JSONObject o = new JSONObject();
                o.put("noteId", p.noteId);
                o.put("title", p.title);
                o.put("content", p.content);
                o.put("folder", p.folder);
                o.put("pinned", p.pinned);
                o.put("dirty", p.dirty);
                o.put("tabOrder", p.tabOrder);
                o.put("updatedAt", p.updatedAt);
                openArr.put(o);
            }
            root.put("openPages", openArr);

            JSONArray clipsArr = new JSONArray();
            for (ClipItem c : getClips(null, false)) {
                JSONObject o = new JSONObject();
                o.put("id", c.id);
                o.put("content", c.content);
                o.put("sourceHint", c.sourceHint);
                o.put("pinned", c.pinned);
                o.put("useCount", c.useCount);
                o.put("createdAt", c.createdAt);
                o.put("lastUsedAt", c.lastUsedAt);
                clipsArr.put(o);
            }
            root.put("clips", clipsArr);
            return root.toString(2);
        } catch (Exception e) {
            return "{}";
        }
    }

    public synchronized int importJsonString(String jsonStr) {
        int imported = 0;
        try {
            JSONObject root = new JSONObject(jsonStr);
            SQLiteDatabase db = getWritableDatabase();
            JSONArray notesArr = root.optJSONArray("notes");
            if (notesArr != null) {
                for (int i = 0; i < notesArr.length(); i++) {
                    JSONObject o = notesArr.getJSONObject(i);
                    String title = o.optString("title", "Imported Note");
                    String content = o.optString("content", "");
                    String folder = o.optString("folder", "Notes");
                    boolean pinned = o.optBoolean("pinned", false);
                    long created = o.optLong("createdAt", System.currentTimeMillis());
                    long updated = o.optLong("updatedAt", System.currentTimeMillis());

                    try (Cursor cur = db.rawQuery(
                            "SELECT id FROM notes WHERE title=? AND content=? LIMIT 1",
                            new String[]{title, content})) {
                        if (cur.moveToFirst()) continue;
                    }
                    ContentValues cv = new ContentValues();
                    cv.put("title", title);
                    cv.put("content", content);
                    cv.put("folder", folder);
                    cv.put("pinned", pinned ? 1 : 0);
                    cv.put("created_at", created);
                    cv.put("updated_at", updated);
                    db.insert("notes", null, cv);
                    imported++;
                }
            }
            JSONArray clipsArr = root.optJSONArray("clips");
            if (clipsArr != null) {
                for (int i = 0; i < clipsArr.length(); i++) {
                    JSONObject o = clipsArr.getJSONObject(i);
                    String content = o.optString("content", "");
                    if (content.trim().isEmpty()) continue;
                    try (Cursor cur = db.rawQuery(
                            "SELECT id FROM clips WHERE content=? LIMIT 1",
                            new String[]{content})) {
                        if (cur.moveToFirst()) continue;
                    }
                    ContentValues cv = new ContentValues();
                    cv.put("content", content);
                    cv.put("source_hint", o.optString("sourceHint", "import"));
                    cv.put("pinned", o.optBoolean("pinned", false) ? 1 : 0);
                    cv.put("use_count", o.optInt("useCount", 1));
                    cv.put("created_at", o.optLong("createdAt", System.currentTimeMillis()));
                    cv.put("last_used_at", o.optLong("lastUsedAt", System.currentTimeMillis()));
                    db.insert("clips", null, cv);
                    imported++;
                }
            }
            notifyChanged(false);
        } catch (Exception ignored) {
        }
        return imported;
    }
}
