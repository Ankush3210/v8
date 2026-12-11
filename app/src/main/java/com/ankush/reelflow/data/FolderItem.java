package com.ankush.reelflow.data;

public class FolderItem {
    public final String name;
    public final String path;
    public int count;
    public long totalBytes;
    public long latestDateSec;

    public FolderItem(String name, String path, int count, long totalBytes, long latestDateSec) {
        this.name = name;
        this.path = path;
        this.count = count;
        this.totalBytes = totalBytes;
        this.latestDateSec = latestDateSec;
    }
}
