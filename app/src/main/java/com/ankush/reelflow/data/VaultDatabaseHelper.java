package com.ankush.reelflow.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class VaultDatabaseHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "reelflow_v7.db";
    private static final int DB_VERSION = 1;

    public static class WatchProgressRecord {
        public final String filePath;
        public final String fileName;
        public final String folderPath;
        public final String folderName;
        public final long positionMs;
        public final long durationMs;
        public final long lastPlayedAt;

        public WatchProgressRecord(String filePath, String fileName, String folderPath, String folderName,
                                   long positionMs, long durationMs, long lastPlayedAt) {
            this.filePath = filePath;
            this.fileName = fileName;
            this.folderPath = folderPath;
            this.folderName = folderName;
            this.positionMs = positionMs;
            this.durationMs = durationMs;
            this.lastPlayedAt = lastPlayedAt;
        }
    }

    public static class BookmarkRecord {
        public final long id;
        public final String filePath;
        public final String fileName;
        public final long positionMs;
        public final String label;

        public BookmarkRecord(long id, String filePath, String fileName, long positionMs, String label) {
            this.id = id;
            this.filePath = filePath;
            this.fileName = fileName;
            this.positionMs = positionMs;
            this.label = label;
        }
    }

    public VaultDatabaseHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE pinned_folders (" +
                "folder_path TEXT PRIMARY KEY," +
                "folder_name TEXT," +
                "pin_order INTEGER)");

        db.execSQL("CREATE TABLE video_favorites (" +
                "file_path TEXT PRIMARY KEY," +
                "added_at INTEGER)");

        db.execSQL("CREATE TABLE delete_audit_log (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "file_name TEXT," +
                "old_path TEXT," +
                "deleted_at INTEGER)");

        db.execSQL("CREATE TABLE watch_progress (" +
                "file_path TEXT PRIMARY KEY," +
                "file_name TEXT," +
                "folder_path TEXT," +
                "folder_name TEXT," +
                "position_ms INTEGER," +
                "duration_ms INTEGER," +
                "last_played_at INTEGER)");

        db.execSQL("CREATE TABLE scene_bookmarks (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "file_path TEXT," +
                "file_name TEXT," +
                "position_ms INTEGER," +
                "label TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS pinned_folders");
        db.execSQL("DROP TABLE IF EXISTS video_favorites");
        db.execSQL("DROP TABLE IF EXISTS delete_audit_log");
        db.execSQL("DROP TABLE IF EXISTS watch_progress");
        db.execSQL("DROP TABLE IF EXISTS scene_bookmarks");
        onCreate(db);
    }

    public void saveWatchProgress(VideoItem video, long positionMs) {
        if (video == null || video.filePath == null) return;
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("file_path", video.filePath);
        cv.put("file_name", video.name);
        cv.put("folder_path", video.folderPath);
        cv.put("folder_name", video.folderName);
        cv.put("position_ms", Math.max(0L, positionMs));
        cv.put("duration_ms", Math.max(0L, video.durationMs));
        cv.put("last_played_at", System.currentTimeMillis());
        db.insertWithOnConflict("watch_progress", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public long getSavedPositionMs(String filePath) {
        try (Cursor c = getReadableDatabase().query("watch_progress", new String[]{"position_ms"},
                "file_path=?", new String[]{filePath}, null, null, null)) {
            if (c.moveToFirst()) return c.getLong(0);
        } catch (Exception ignored) {}
        return 0L;
    }

    public WatchProgressRecord getGlobalLastPlayed() {
        try (Cursor c = getReadableDatabase().query("watch_progress", null, null, null, null, null, "last_played_at DESC", "1")) {
            if (c.moveToFirst()) {
                return fromWatchCursor(c);
            }
        } catch (Exception ignored) {}
        return null;
    }

    public WatchProgressRecord getLastPlayedInFolder(String folderPath) {
        if ("ALL".equals(folderPath)) return getGlobalLastPlayed();
        try (Cursor c = getReadableDatabase().query("watch_progress", null, "folder_path=?",
                new String[]{folderPath}, null, null, "last_played_at DESC", "1")) {
            if (c.moveToFirst()) {
                return fromWatchCursor(c);
            }
        } catch (Exception ignored) {}
        return null;
    }

    public List<WatchProgressRecord> getLastTenWatched() {
        List<WatchProgressRecord> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("watch_progress", null, null, null, null, null, "last_played_at DESC", "10")) {
            while (c.moveToNext()) {
                list.add(fromWatchCursor(c));
            }
        } catch (Exception ignored) {}
        return list;
    }

    private WatchProgressRecord fromWatchCursor(Cursor c) {
        return new WatchProgressRecord(
                c.getString(c.getColumnIndexOrThrow("file_path")),
                c.getString(c.getColumnIndexOrThrow("file_name")),
                c.getString(c.getColumnIndexOrThrow("folder_path")),
                c.getString(c.getColumnIndexOrThrow("folder_name")),
                c.getLong(c.getColumnIndexOrThrow("position_ms")),
                c.getLong(c.getColumnIndexOrThrow("duration_ms")),
                c.getLong(c.getColumnIndexOrThrow("last_played_at"))
        );
    }

    public void addBookmark(VideoItem video, long posMs, String label) {
        ContentValues cv = new ContentValues();
        cv.put("file_path", video.filePath);
        cv.put("file_name", video.name);
        cv.put("position_ms", Math.max(0L, posMs));
        cv.put("label", label);
        getWritableDatabase().insert("scene_bookmarks", null, cv);
    }

    public List<BookmarkRecord> getAllBookmarks() {
        List<BookmarkRecord> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("scene_bookmarks", null, null, null, null, null, "id DESC", "50")) {
            while (c.moveToNext()) {
                list.add(new BookmarkRecord(
                        c.getLong(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("file_path")),
                        c.getString(c.getColumnIndexOrThrow("file_name")),
                        c.getLong(c.getColumnIndexOrThrow("position_ms")),
                        c.getString(c.getColumnIndexOrThrow("label"))
                ));
            }
        } catch (Exception ignored) {}
        return list;
    }

    public boolean isFolderPinned(String folderPath) {
        try (Cursor c = getReadableDatabase().query("pinned_folders", new String[]{"folder_path"},
                "folder_path=?", new String[]{folderPath}, null, null, null)) {
            return c.moveToFirst();
        }
    }

    public void togglePinFolder(String folderPath, String folderName) {
        SQLiteDatabase db = getWritableDatabase();
        if (isFolderPinned(folderPath)) {
            db.delete("pinned_folders", "folder_path=?", new String[]{folderPath});
        } else {
            ContentValues cv = new ContentValues();
            cv.put("folder_path", folderPath);
            cv.put("folder_name", folderName);
            cv.put("pin_order", System.currentTimeMillis());
            db.insertWithOnConflict("pinned_folders", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
        }
    }

    public List<FolderItem> getPinnedFolders() {
        List<FolderItem> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("pinned_folders", null, null, null, null, null, "pin_order ASC", "6")) {
            while (c.moveToNext()) {
                list.add(new FolderItem(
                        c.getString(c.getColumnIndexOrThrow("folder_name")),
                        c.getString(c.getColumnIndexOrThrow("folder_path")),
                        0, 0, 0
                ));
            }
        }
        return list;
    }

    public Set<String> getFavoritePaths() {
        Set<String> set = new HashSet<>();
        try (Cursor c = getReadableDatabase().query("video_favorites", new String[]{"file_path"}, null, null, null, null, null)) {
            while (c.moveToNext()) {
                set.add(c.getString(0));
            }
        }
        return set;
    }

    public boolean toggleFavorite(String filePath) {
        SQLiteDatabase db = getWritableDatabase();
        boolean exists;
        try (Cursor c = db.query("video_favorites", new String[]{"file_path"}, "file_path=?", new String[]{filePath}, null, null, null)) {
            exists = c.moveToFirst();
        }
        if (exists) {
            db.delete("video_favorites", "file_path=?", new String[]{filePath});
            return false;
        } else {
            ContentValues cv = new ContentValues();
            cv.put("file_path", filePath);
            cv.put("added_at", System.currentTimeMillis());
            db.insert("video_favorites", null, cv);
            return true;
        }
    }

    public void logDeletion(String fileName, String oldPath) {
        ContentValues cv = new ContentValues();
        cv.put("file_name", fileName);
        cv.put("old_path", oldPath);
        cv.put("deleted_at", System.currentTimeMillis());
        getWritableDatabase().insert("delete_audit_log", null, cv);
    }
}
