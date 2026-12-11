package com.ankush.reelflow.ui.organizer;

import android.content.ContentValues;
import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.View;
import android.widget.Toast;

import com.ankush.reelflow.data.VaultDatabaseHelper;
import com.ankush.reelflow.data.VideoItem;
import com.google.android.material.snackbar.Snackbar;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;

public class FileTransferManager {

    public interface TransferResult {
        void onMoveSuccess(File destFile, String oldFolderPath);
        void onCopySuccess(String destFolderName);
        void onOneClickDeleted(VideoItem video, int removedPos, File stagedTrashFile);
        void onRestored(VideoItem video, int restorePos);
    }

    public interface MediaOpCallback {
        void onResult(boolean ok, String message, File createdFile);
    }

    private final Context context;
    private final ExecutorService ioExecutor;
    private final VaultDatabaseHelper dbHelper;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public FileTransferManager(Context context, ExecutorService ioExecutor, VaultDatabaseHelper dbHelper) {
        this.context = context;
        this.ioExecutor = ioExecutor;
        this.dbHelper = dbHelper;
    }

    /**
     * Performs a real filesystem Move (copy + verify + delete source) so Android's
     * MediaStore and file explorer reflect the new folder immediately.
     */
    public void moveOrCopyVideo(VideoItem video, File destDir, boolean isMove, TransferResult callback) {
        ioExecutor.execute(() -> {
            File srcFile = new File(video.filePath);
            if (!srcFile.exists()) {
                mainHandler.post(() -> Toast.makeText(context, "Source file not found on storage", Toast.LENGTH_SHORT).show());
                return;
            }
            if (!destDir.exists()) destDir.mkdirs();

            File destFile = new File(destDir, srcFile.getName());
            if (destFile.exists()) {
                destFile = new File(destDir, "moved_" + System.currentTimeMillis() + "_" + srcFile.getName());
            }

            boolean copiedOk = false;
            try (InputStream in = new FileInputStream(srcFile);
                 OutputStream out = new FileOutputStream(destFile)) {
                byte[] buf = new byte[65536];
                int len;
                while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
                out.flush();
                copiedOk = destFile.exists() && destFile.length() == srcFile.length();
            } catch (Exception ignored) {
                copiedOk = false;
            }

            if (!copiedOk) {
                if (destFile.exists()) destFile.delete();
                mainHandler.post(() -> Toast.makeText(context, "Move/Copy failed—check 'All files access' in Settings", Toast.LENGTH_LONG).show());
                return;
            }

            boolean sourceRemoved = true;
            if (isMove) {
                sourceRemoved = srcFile.delete();
                if (!sourceRemoved) {
                    try {
                        context.getContentResolver().delete(video.uri, null, null);
                        sourceRemoved = !srcFile.exists();
                    } catch (Exception ignored) {
                        sourceRemoved = false;
                    }
                }
            }

            if (isMove && !sourceRemoved) {
                // Rollback duplicate if original could not be deleted
                destFile.delete();
                mainHandler.post(() -> Toast.makeText(context, "Allow 'All files access' so original file is removed on Move", Toast.LENGTH_LONG).show());
                return;
            }

            if (isMove) {
                try {
                    context.getContentResolver().delete(video.uri, null, null);
                } catch (Exception ignored) {}
            }

            MediaScannerConnection.scanFile(context, new String[]{
                    srcFile.getAbsolutePath(), destFile.getAbsolutePath()
            }, new String[]{"video/*", "video/*"}, null);

            File finalDest = destFile;
            mainHandler.post(() -> {
                if (isMove) {
                    String oldPath = video.folderPath;
                    video.filePath = finalDest.getAbsolutePath();
                    video.folderPath = destDir.getAbsolutePath();
                    video.folderName = destDir.getName();
                    callback.onMoveSuccess(finalDest, oldPath);
                } else {
                    callback.onCopySuccess(destDir.getName());
                }
            });
        });
    }

    /**
     * Real Delete: removes the file from phone storage & MediaStore right away,
     * with a 4-second Undo restore if needed.
     */
    public void oneClickDeleteWithUndo(View anchorView, VideoItem video, int pos, TransferResult callback) {
        File srcFile = new File(video.filePath);
        File trashDir = new File(context.getCacheDir(), "reelflow_trash");
        if (!trashDir.exists()) trashDir.mkdirs();
        File stagedFile = new File(trashDir, System.currentTimeMillis() + "_" + srcFile.getName());

        ioExecutor.execute(() -> {
            boolean staged = false;
            boolean deletedReal = false;

            if (srcFile.exists()) {
                try (InputStream in = new FileInputStream(srcFile);
                     OutputStream out = new FileOutputStream(stagedFile)) {
                    byte[] buf = new byte[65536];
                    int len;
                    while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
                    staged = stagedFile.exists() && stagedFile.length() == srcFile.length();
                } catch (Exception ignored) {}

                deletedReal = srcFile.delete();
            } else {
                deletedReal = true;
            }

            try {
                context.getContentResolver().delete(video.uri, null, null);
            } catch (Exception ignored) {}

            MediaScannerConnection.scanFile(context, new String[]{srcFile.getAbsolutePath()}, new String[]{"video/*"}, null);

            boolean finalOk = deletedReal || !srcFile.exists();
            boolean canUndo = staged && finalOk;

            mainHandler.post(() -> {
                if (!finalOk) {
                    Toast.makeText(context, "Could not delete file—grant 'All files access'", Toast.LENGTH_LONG).show();
                    return;
                }
                dbHelper.logDeletion(video.name, video.filePath);
                callback.onOneClickDeleted(video, pos, canUndo ? stagedFile : null);

                Snackbar sb = Snackbar.make(anchorView, "Deleted from phone: " + video.name, 4000);
                if (canUndo) {
                    sb.setAction("UNDO", v -> {
                        ioExecutor.execute(() -> {
                            File origTarget = new File(video.filePath);
                            if (origTarget.getParentFile() != null) origTarget.getParentFile().mkdirs();
                            try (InputStream in = new FileInputStream(stagedFile);
                                 OutputStream out = new FileOutputStream(origTarget)) {
                                byte[] buf = new byte[65536];
                                int len;
                                while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
                                stagedFile.delete();
                                MediaScannerConnection.scanFile(context, new String[]{origTarget.getAbsolutePath()}, new String[]{"video/*"}, null);
                                mainHandler.post(() -> callback.onRestored(video, pos));
                            } catch (Exception ignored) {}
                        });
                    });
                }
                sb.addCallback(new Snackbar.Callback() {
                    @Override
                    public void onDismissed(Snackbar transientBottomBar, int event) {
                        if (event != DISMISS_EVENT_ACTION && stagedFile.exists()) {
                            ioExecutor.execute(stagedFile::delete);
                        }
                    }
                });
                sb.show();
            });
        });
    }

    /**
     * Cuts / trims a video segment [startSec, endSec] into Movies/ReelFlowCut using MediaExtractor + MediaMuxer.
     */
    public void cutAndSaveVideo(VideoItem video, int startSec, int endSec, MediaOpCallback callback) {
        ioExecutor.execute(() -> {
            MediaExtractor extractor = new MediaExtractor();
            MediaMuxer muxer = null;
            try {
                extractor.setDataSource(video.filePath);
                File outDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "ReelFlowCut");
                if (!outDir.exists()) outDir.mkdirs();
                File outFile = new File(outDir, "cut_" + startSec + "s_" + endSec + "s_" + video.name);

                muxer = new MediaMuxer(outFile.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                int trackCount = extractor.getTrackCount();
                int[] trackMap = new int[trackCount];
                for (int i = 0; i < trackCount; i++) {
                    MediaFormat fmt = extractor.getTrackFormat(i);
                    trackMap[i] = muxer.addTrack(fmt);
                    extractor.selectTrack(i);
                }

                MediaMetadataRetriever mmr = new MediaMetadataRetriever();
                mmr.setDataSource(video.filePath);
                String rot = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
                mmr.release();
                if (rot != null) {
                    muxer.setOrientationHint(Integer.parseInt(rot));
                }

                muxer.start();
                long startUs = startSec * 1_000_000L;
                long endUs = endSec * 1_000_000L;
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);

                ByteBuffer buf = ByteBuffer.allocate(1024 * 1024);
                MediaCodecBufferInfoHolder info = new MediaCodecBufferInfoHolder();
                while (true) {
                    int sampleSize = extractor.readSampleData(buf, 0);
                    if (sampleSize < 0) break;
                    long pts = extractor.getSampleTime();
                    if (pts > endUs) break;
                    if (pts >= startUs) {
                        info.offset = 0;
                        info.size = sampleSize;
                        info.presentationTimeUs = pts - startUs;
                        info.flags = extractor.getSampleFlags();
                        int trackIdx = extractor.getSampleTrackIndex();
                        muxer.writeSampleData(trackMap[trackIdx], buf, info.toBufferInfo());
                    }
                    extractor.advance();
                }

                muxer.stop();
                MediaScannerConnection.scanFile(context, new String[]{outFile.getAbsolutePath()}, new String[]{"video/*"}, null);
                mainHandler.post(() -> callback.onResult(true, "Saved cut video to Movies/ReelFlowCut", outFile));
            } catch (Exception e) {
                mainHandler.post(() -> callback.onResult(false, "Cut failed: " + e.getMessage(), null));
            } finally {
                try { extractor.release(); } catch (Exception ignored) {}
                try { if (muxer != null) muxer.release(); } catch (Exception ignored) {}
            }
        });
    }

    /**
     * Extracts audio track into Music/ReelFlowAudio (.m4a / .aac) using MediaExtractor + MediaMuxer.
     */
    public void extractAudioTrack(VideoItem video, MediaOpCallback callback) {
        ioExecutor.execute(() -> {
            MediaExtractor extractor = new MediaExtractor();
            MediaMuxer muxer = null;
            try {
                extractor.setDataSource(video.filePath);
                int audioTrackIndex = -1;
                MediaFormat audioFormat = null;
                for (int i = 0; i < extractor.getTrackCount(); i++) {
                    MediaFormat fmt = extractor.getTrackFormat(i);
                    String mime = fmt.getString(MediaFormat.KEY_MIME);
                    if (mime != null && mime.startsWith("audio/")) {
                        audioTrackIndex = i;
                        audioFormat = fmt;
                        break;
                    }
                }
                if (audioTrackIndex < 0 || audioFormat == null) {
                    mainHandler.post(() -> callback.onResult(false, "No audio track found in video", null));
                    return;
                }

                File outDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "ReelFlowAudio");
                if (!outDir.exists()) outDir.mkdirs();
                String baseName = video.name.contains(".") ? video.name.substring(0, video.name.lastIndexOf('.')) : video.name;
                File outFile = new File(outDir, baseName + "_audio.m4a");

                muxer = new MediaMuxer(outFile.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                int muxTrack = muxer.addTrack(audioFormat);
                muxer.start();
                extractor.selectTrack(audioTrackIndex);

                ByteBuffer buf = ByteBuffer.allocate(512 * 1024);
                android.media.MediaCodec.BufferInfo bi = new android.media.MediaCodec.BufferInfo();
                while (true) {
                    int sz = extractor.readSampleData(buf, 0);
                    if (sz < 0) break;
                    bi.offset = 0;
                    bi.size = sz;
                    bi.presentationTimeUs = extractor.getSampleTime();
                    bi.flags = extractor.getSampleFlags();
                    muxer.writeSampleData(muxTrack, buf, bi);
                    extractor.advance();
                }

                muxer.stop();
                MediaScannerConnection.scanFile(context, new String[]{outFile.getAbsolutePath()}, new String[]{"audio/*"}, null);
                mainHandler.post(() -> callback.onResult(true, "Audio extracted to Music/ReelFlowAudio", outFile));
            } catch (Exception e) {
                mainHandler.post(() -> callback.onResult(false, "Extract audio failed: " + e.getMessage(), null));
            } finally {
                try { extractor.release(); } catch (Exception ignored) {}
                try { if (muxer != null) muxer.release(); } catch (Exception ignored) {}
            }
        });
    }

    private static class MediaCodecBufferInfoHolder {
        int offset;
        int size;
        long presentationTimeUs;
        int flags;

        android.media.MediaCodec.BufferInfo toBufferInfo() {
            android.media.MediaCodec.BufferInfo bi = new android.media.MediaCodec.BufferInfo();
            bi.set(offset, size, presentationTimeUs, flags);
            return bi;
        }
    }
}
