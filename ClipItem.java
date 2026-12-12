package com.buddyapps.floatbook;

public class ClipItem {
    public long id;
    public String content;
    public String sourceHint;
    public boolean pinned;
    public int useCount;
    public long createdAt;
    public long lastUsedAt;

    public ClipItem() {}

    public ClipItem(long id, String content, String sourceHint, boolean pinned, int useCount, long createdAt, long lastUsedAt) {
        this.id = id;
        this.content = content;
        this.sourceHint = sourceHint;
        this.pinned = pinned;
        this.useCount = useCount;
        this.createdAt = createdAt;
        this.lastUsedAt = lastUsedAt;
    }
}
