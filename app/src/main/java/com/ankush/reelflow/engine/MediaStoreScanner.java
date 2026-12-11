package com.ankush.reelflow.engine;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import com.ankush.reelflow.data.FolderItem;
import com.ankush.reelflow.data.VideoItem;
import com.ankush.reelflow.theme.AppConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MediaStoreScanner {

    public static class ScanResult {
        public final List<VideoItem> videos;
        public final List<FolderItem> folders;

        public ScanResult(List<VideoItem> videos, List<FolderItem> folders) {
            this.videos = videos;
            this.folders = folders;
        }
    }

    public static ScanResult scanAll(ContentResolver resolver, boolean showHidden, int folderSortMode) {
        List<VideoItem> videos = new ArrayList<>(16384);
        Map<String, FolderItem> folderMap = new LinkedHashMap<>();

        String[] projection = {
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DATA,
                MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.DATE_ADDED
        };

        try (Cursor cursor = resolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                MediaStore.Video.Media.DATE_ADDED + " DESC"
        )) {
            if (cursor != null) {
                int idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID);
                int nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME);
                int dataCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATA);
                int bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME);
                int sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE);
                int durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION);
                int dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED);

                while (cursor.moveToNext()) {
                    long id = cursor.getLong(idCol);
                    String path = cursor.getString(dataCol);
                    if (path == null) continue;

                    int lastSlash = path.lastIndexOf('/');
                    String folderPath = lastSlash > 0 ? path.substring(0, lastSlash) : "/storage/emulated/0";
                    String folderName = cursor.getString(bucketCol);
                    if (folderName == null || folderName.isEmpty()) {
                        int prevSlash = folderPath.lastIndexOf('/');
                        folderName = prevSlash >= 0 ? folderPath.substring(prevSlash + 1) : "Internal";
                    }

                    if (!showHidden && (folderName.startsWith(".") || folderPath.contains("/."))) {
                        continue;
                    }

                    String name = cursor.getString(nameCol);
                    long size = cursor.getLong(sizeCol);
                    long dur = cursor.getLong(durCol);
                    long dateSec = cursor.getLong(dateCol);
                    Uri uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id);

                    videos.add(new VideoItem(id, uri, name != null ? name : "Video", path, folderName, folderPath, size, dur, dateSec));

                    FolderItem f = folderMap.get(folderPath);
                    if (f == null) {
                        folderMap.put(folderPath, new FolderItem(folderName, folderPath, 1, size, dateSec));
                    } else {
                        f.count++;
                        f.totalBytes += size;
                        if (dateSec > f.latestDateSec) f.latestDateSec = dateSec;
                    }
                }
            }
        }

        List<FolderItem> folders = new ArrayList<>(folderMap.values());
        sortFolders(folders, folderSortMode);
        return new ScanResult(videos, folders);
    }

    public static void sortFolders(List<FolderItem> folders, int sortMode) {
        if (sortMode == AppConfig.SORT_DATE_DESC) {
            Collections.sort(folders, (a, b) -> Long.compare(b.latestDateSec, a.latestDateSec));
        } else if (sortMode == AppConfig.SORT_SIZE_DESC) {
            Collections.sort(folders, (a, b) -> Long.compare(b.totalBytes, a.totalBytes));
        } else if (sortMode == AppConfig.SORT_COUNT_DESC) {
            Collections.sort(folders, (a, b) -> Integer.compare(b.count, a.count));
        } else {
            Collections.sort(folders, (a, b) -> a.name.toLowerCase(Locale.US).compareTo(b.name.toLowerCase(Locale.US)));
        }
    }
}
