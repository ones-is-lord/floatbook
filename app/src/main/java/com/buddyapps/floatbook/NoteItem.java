package com.buddyapps.floatbook;

public class NoteItem {
    public long id;
    public String title;
    public String content;
    public String folder;
    public boolean pinned;
    public long createdAt;
    public long updatedAt;

    public NoteItem() {}

    public NoteItem(long id, String title, String content, String folder, boolean pinned, long createdAt, long updatedAt) {
        this.id = id;
        this.title = title;
        this.content = content;
        this.folder = folder;
        this.pinned = pinned;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }
}
