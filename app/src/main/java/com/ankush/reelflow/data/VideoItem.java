package com.ankush.reelflow.data;

import android.net.Uri;

public class VideoItem {
    public final long id;
    public Uri uri;
    public String name;
    public String filePath;
    public String folderName;
    public String folderPath;
    public long sizeBytes;
    public final long durationMs;
    public final long dateAddedSec;
    public long lastPositionMs = 0L;

    public VideoItem(long id, Uri uri, String name, String filePath,
                     String folderName, String folderPath, long sizeBytes, long durationMs, long dateAddedSec) {
        this.id = id;
        this.uri = uri;
        this.name = name;
        this.filePath = filePath;
        this.folderName = folderName;
        this.folderPath = folderPath;
        this.sizeBytes = sizeBytes;
        this.durationMs = durationMs;
        this.dateAddedSec = dateAddedSec;
    }
}
