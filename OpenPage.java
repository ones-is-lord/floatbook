package com.buddyapps.floatbook;

public class OpenPage {
    public long tabId;
    public long noteId;
    public String title;
    public String content;
    public String folder;
    public boolean pinned;
    public boolean dirty;
    public int tabOrder;
    public long updatedAt;

    public OpenPage() {}

    public OpenPage(long tabId, long noteId, String title, String content, String folder,
                    boolean pinned, boolean dirty, int tabOrder, long updatedAt) {
        this.tabId = tabId;
        this.noteId = noteId;
        this.title = title;
        this.content = content;
        this.folder = folder;
        this.pinned = pinned;
        this.dirty = dirty;
        this.tabOrder = tabOrder;
        this.updatedAt = updatedAt;
    }

    public String displayLabel(int fallbackIndex) {
        String t = title == null ? "" : title.trim();
        if (t.isEmpty() && content != null) {
            String first = content.trim().split("\\r?\\n")[0];
            if (!first.isEmpty()) t = first;
        }
        if (t.isEmpty()) t = "Page " + fallbackIndex;
        if (t.length() > 14) t = t.substring(0, 13) + "…";
        return dirty ? "• " + t : t;
    }
}
