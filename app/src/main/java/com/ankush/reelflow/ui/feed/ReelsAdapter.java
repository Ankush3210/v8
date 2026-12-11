package com.ankush.reelflow.ui.feed;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.media.audiofx.LoudnessEnhancer;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowManager;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import androidx.recyclerview.widget.RecyclerView;

import com.ankush.reelflow.R;
import com.ankush.reelflow.data.FolderItem;
import com.ankush.reelflow.data.VaultDatabaseHelper;
import com.ankush.reelflow.data.VideoItem;
import com.ankush.reelflow.engine.EcoDecoderFactory;
import com.ankush.reelflow.engine.SmartAudioProcessor;
import com.ankush.reelflow.engine.SubtitleCueManager;
import com.ankush.reelflow.theme.AppConfig;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class ReelsAdapter extends RecyclerView.Adapter<ReelsAdapter.ReelVH> {

    public interface ReelCallback {
        void onSnapScreenshot(VideoItem video, Bitmap frame);
        void onAddBookmark(VideoItem video, long posMs);
        void onLockTouchToggled(boolean locked);
        void onOneClickMoveDialog(VideoItem video, int pos);
        void onQuickPinMove(VideoItem video, int pos, File destFolder);
        void onOneClickDelete(VideoItem video, int pos);
        void onToggleFavorite(VideoItem video, int pos);
        void onVideoFinishedAutoAdvance(int pos);
        void onOpenMoreTools(VideoItem video, int pos, ExoPlayer player, Bitmap currentFrame);
        void onUserInteractionWakeHud();
    }

    private final Context context;
    private final List<VideoItem> videos;
    private final AppConfig config;
    private final VaultDatabaseHelper dbHelper;
    private final ReelCallback callback;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private int activePosition = 0;
    private ReelVH activeHolder;
    private float currentSpeed = 1.0f;
    private int aspectIndex = 0;
    private int virtualVolumePercent = 100;
    private LoudnessEnhancer loudnessEnhancer;
    private final SmartAudioProcessor audioProcessor = new SmartAudioProcessor();
    private List<SubtitleCueManager.Cue> loadedCues = new java.util.ArrayList<>();
    private Long loopPointAMs = null;
    private Long loopPointBMs = null;
    private boolean touchLocked = false;

    private static final float[] SPEEDS = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f};
    private static final int[] ASPECT_MODES = {
            AspectRatioFrameLayout.RESIZE_MODE_FIT,
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            AspectRatioFrameLayout.RESIZE_MODE_FILL
    };
    private static final String[] ASPECT_NAMES = {"Fit", "Fill", "Stretch"};

    public ReelsAdapter(Context context, List<VideoItem> videos, AppConfig config,
                        VaultDatabaseHelper dbHelper, ReelCallback callback) {
        this.context = context;
        this.videos = videos;
        this.config = config;
        this.dbHelper = dbHelper;
        this.callback = callback;
    }

    public void setTouchLocked(boolean locked) {
        this.touchLocked = locked;
        if (activeHolder != null) {
            activeHolder.zoomContainer.setTouchLocked(locked);
            activeHolder.bottomOverlayContainer.setVisibility(locked ? View.GONE : View.VISIBLE);
        }
    }

    public void setHudDimmed(boolean dimmed) {
        if (activeHolder == null) return;
        float targetAlpha = dimmed ? 0.30f : 1.0f;
        activeHolder.bottomOverlayContainer.animate().alpha(targetAlpha).setDuration(250).start();
    }

    public void cycleAspectMode() {
        aspectIndex = (aspectIndex + 1) % ASPECT_MODES.length;
        if (activeHolder != null && activeHolder.playerView != null) {
            activeHolder.playerView.setResizeMode(ASPECT_MODES[aspectIndex]);
            activeHolder.tvAspectLabel.setText(ASPECT_NAMES[aspectIndex]);
            showHudMessage(activeHolder, "Screen: " + ASPECT_NAMES[aspectIndex]);
        }
    }

    public void reloadSubtitles() {
        loadedCues = SubtitleCueManager.loadFromUri(context, config.getSubtitleUri());
        notifyDataSetChanged();
    }

    public void applyLiveAudioConfig() {
        if (activeHolder != null && activeHolder.player != null) {
            audioProcessor.applyToSession(activeHolder.player.getAudioSessionId(), config);
        }
    }

    public ExoPlayer getActivePlayer() {
        return activeHolder != null ? activeHolder.player : null;
    }

    public void refreshHudVisibility() {
        notifyDataSetChanged();
    }

    public void setActivePosition(int pos, RecyclerView rv) {
        if (activeHolder != null && activeHolder.player != null) {
            int prevPos = activeHolder.getBindingAdapterPosition();
            if (prevPos >= 0 && prevPos < videos.size()) {
                videos.get(prevPos).lastPositionMs = Math.max(0L, activeHolder.player.getCurrentPosition());
            }
            activeHolder.player.pause();
        }
        activePosition = pos;
        RecyclerView.ViewHolder vh = rv.findViewHolderForAdapterPosition(pos);
        if (vh instanceof ReelVH) {
            activeHolder = (ReelVH) vh;
            startPlaybackForHolder(activeHolder, pos);
        }
    }

    public void pauseCurrent() {
        if (activeHolder != null && activeHolder.player != null) {
            int p = activeHolder.getBindingAdapterPosition();
            if (p >= 0 && p < videos.size()) {
                videos.get(p).lastPositionMs = Math.max(0L, activeHolder.player.getCurrentPosition());
            }
            activeHolder.player.pause();
        }
    }

    public void resumeCurrent() {
        if (activeHolder != null && activeHolder.player != null) {
            activeHolder.player.play();
            activeHolder.ivCenterPause.setVisibility(View.GONE);
        }
    }

    @NonNull
    @Override
    public ReelVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_reel, parent, false);
        return new ReelVH(v);
    }

    @OptIn(markerClass = UnstableApi.class)
    @Override
    public void onBindViewHolder(@NonNull ReelVH h, int position) {
        VideoItem video = videos.get(position);
        h.zoomContainer.resetZoom();
        h.ivCenterPause.setVisibility(View.GONE);
        h.tvGestureHud.setVisibility(View.GONE);

        h.tvVideoTitle.setText(video.name);
        double sizeMb = video.sizeBytes / (1024.0 * 1024.0);
        h.tvVideoMeta.setText(String.format(Locale.US, "%.1f MB", sizeMb));
        h.tvTotalTime.setText(formatMs(video.durationMs));
        if (video.lastPositionMs <= 0L) {
            video.lastPositionMs = dbHelper.getSavedPositionMs(video.filePath);
        }
        h.tvCurrentTime.setText(formatMs(video.lastPositionMs));
        if (video.durationMs > 0) {
            h.videoSeekBar.setProgress((int) ((video.lastPositionMs * 1000L) / video.durationMs));
        } else {
            h.videoSeekBar.setProgress(0);
        }

        Set<String> favs = dbHelper.getFavoritePaths();
        h.btnActionFavorite.setImageResource(favs.contains(video.filePath) ? R.drawable.ic_star_filled : R.drawable.ic_star);

        boolean loopSingle = config.isLoopSingle();
        h.tvLoopLabel.setText(loopSingle ? "Loop" : "Next");
        h.tvSpeedLabel.setText(currentSpeed + "x");
        h.tvAspectLabel.setText(ASPECT_NAMES[aspectIndex]);
        updateDecoderBadge(h);

        applyHudVisibility(h);
        populateQuickMovePins(h, video);
        bindInvisibleEdgeSwipes(h);
        bindSubtitleDrag(h);

        View.OnClickListener snapClick = v -> {
            callback.onUserInteractionWakeHud();
            int p = h.getBindingAdapterPosition();
            if (p >= 0 && p < videos.size()) {
                callback.onSnapScreenshot(videos.get(p), captureCurrentFrame(h));
            }
        };
        h.btnActionSnap.setOnClickListener(snapClick);
        h.actionSnap.setOnClickListener(snapClick);

        View.OnClickListener abClick = v -> {
            callback.onUserInteractionWakeHud();
            if (h.player == null) return;
            long cur = Math.max(0L, h.player.getCurrentPosition());
            if (loopPointAMs == null) {
                loopPointAMs = cur;
                loopPointBMs = null;
                h.tvAbLoopLabel.setText("Set B");
                showHudMessage(h, "Point A set: " + formatMs(cur));
            } else if (loopPointBMs == null) {
                if (cur <= loopPointAMs + 500L) {
                    loopPointBMs = loopPointAMs + 5000L;
                } else {
                    loopPointBMs = cur;
                }
                h.player.seekTo(loopPointAMs);
                h.tvAbLoopLabel.setText("A-B ON");
                showHudMessage(h, "A-B Loop Active (" + formatMs(loopPointAMs) + " - " + formatMs(loopPointBMs) + ")");
            } else {
                loopPointAMs = null;
                loopPointBMs = null;
                h.tvAbLoopLabel.setText("A-B Loop");
                showHudMessage(h, "A-B Loop Cleared");
            }
        };
        h.btnActionAbLoop.setOnClickListener(abClick);
        h.actionAbLoop.setOnClickListener(abClick);

        View.OnClickListener bmClick = v -> {
            callback.onUserInteractionWakeHud();
            int p = h.getBindingAdapterPosition();
            if (p >= 0 && p < videos.size() && h.player != null) {
                long cur = Math.max(0L, h.player.getCurrentPosition());
                callback.onAddBookmark(videos.get(p), cur);
                showHudMessage(h, "Bookmarked at " + formatMs(cur));
            }
        };
        h.btnActionBookmark.setOnClickListener(bmClick);
        h.actionBookmark.setOnClickListener(bmClick);

        View.OnClickListener lockClick = v -> {
            setTouchLocked(true);
            callback.onLockTouchToggled(true);
        };
        h.btnActionLock.setOnClickListener(lockClick);
        h.actionLock.setOnClickListener(lockClick);

        View.OnClickListener moveClick = v -> {
            callback.onUserInteractionWakeHud();
            int p = h.getBindingAdapterPosition();
            if (p >= 0 && p < videos.size()) callback.onOneClickMoveDialog(videos.get(p), p);
        };
        h.btnActionMove.setOnClickListener(moveClick);
        h.actionMove.setOnClickListener(moveClick);

        View.OnClickListener deleteClick = v -> {
            callback.onUserInteractionWakeHud();
            int p = h.getBindingAdapterPosition();
            if (p >= 0 && p < videos.size()) callback.onOneClickDelete(videos.get(p), p);
        };
        h.btnActionDelete.setOnClickListener(deleteClick);
        h.actionDelete.setOnClickListener(deleteClick);

        View.OnClickListener favClick = v -> {
            callback.onUserInteractionWakeHud();
            int p = h.getBindingAdapterPosition();
            if (p >= 0 && p < videos.size()) callback.onToggleFavorite(videos.get(p), p);
        };
        h.btnActionFavorite.setOnClickListener(favClick);
        h.actionFavorite.setOnClickListener(favClick);

        View.OnClickListener loopClick = v -> {
            callback.onUserInteractionWakeHud();
            boolean nextLoop = !config.isLoopSingle();
            config.setLoopSingle(nextLoop);
            h.tvLoopLabel.setText(nextLoop ? "Loop" : "Next");
            if (h.player != null) {
                h.player.setRepeatMode(nextLoop ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
            }
            showHudMessage(h, nextLoop ? "Loop Current Video" : "Auto-Advance Next Video");
        };
        h.btnActionLoop.setOnClickListener(loopClick);
        h.actionLoop.setOnClickListener(loopClick);

        View.OnClickListener speedClick = v -> {
            callback.onUserInteractionWakeHud();
            int idx = 2;
            for (int i = 0; i < SPEEDS.length; i++) {
                if (Math.abs(SPEEDS[i] - currentSpeed) < 0.05f) {
                    idx = (i + 1) % SPEEDS.length;
                    break;
                }
            }
            currentSpeed = SPEEDS[idx];
            h.tvSpeedLabel.setText(currentSpeed + "x");
            if (h.player != null) h.player.setPlaybackParameters(new PlaybackParameters(currentSpeed));
            showHudMessage(h, "Speed: " + currentSpeed + "x");
        };
        h.btnActionSpeed.setOnClickListener(speedClick);
        h.actionSpeed.setOnClickListener(speedClick);

        View.OnClickListener decoderClick = v -> {
            callback.onUserInteractionWakeHud();
            int nextMode = (config.getDecoderMode() + 1) % 3;
            config.setDecoderMode(nextMode);
            updateDecoderBadge(h);
            int p = h.getBindingAdapterPosition();
            if (p >= 0) {
                releasePlayer(h);
                startPlaybackForHolder(h, p);
            }
            String desc = nextMode == AppConfig.DECODER_HW ? "HW Decoder (Eco Battery)"
                    : (nextMode == AppConfig.DECODER_HW_PLUS ? "HW+ Decoder" : "SW Decoder");
            showHudMessage(h, desc);
        };
        h.btnActionDecoder.setOnClickListener(decoderClick);
        h.actionDecoder.setOnClickListener(decoderClick);

        View.OnClickListener aspectClick = v -> {
            callback.onUserInteractionWakeHud();
            aspectIndex = (aspectIndex + 1) % ASPECT_MODES.length;
            h.playerView.setResizeMode(ASPECT_MODES[aspectIndex]);
            h.tvAspectLabel.setText(ASPECT_NAMES[aspectIndex]);
            showHudMessage(h, "Screen: " + ASPECT_NAMES[aspectIndex]);
        };
        h.btnActionAspect.setOnClickListener(aspectClick);
        h.actionAspect.setOnClickListener(aspectClick);

        View.OnClickListener moreClick = v -> {
            callback.onUserInteractionWakeHud();
            int p = h.getBindingAdapterPosition();
            if (p >= 0 && p < videos.size()) {
                Bitmap frame = captureCurrentFrame(h);
                callback.onOpenMoreTools(videos.get(p), p, h.player, frame);
            }
        };
        h.btnActionMore.setOnClickListener(moreClick);
        h.actionMore.setOnClickListener(moreClick);

        h.videoSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && h.player != null && h.player.getDuration() > 0) {
                    long targetMs = (h.player.getDuration() * progress) / 1000L;
                    h.tvCurrentTime.setText(formatMs(targetMs));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                callback.onUserInteractionWakeHud();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (h.player != null && h.player.getDuration() > 0) {
                    long targetMs = (h.player.getDuration() * seekBar.getProgress()) / 1000L;
                    h.player.seekTo(targetMs);
                    int p = h.getBindingAdapterPosition();
                    if (p >= 0 && p < videos.size()) videos.get(p).lastPositionMs = targetMs;
                }
            }
        });

        h.zoomContainer.setGestureCallbacks(new ZoomablePlayerContainer.GestureCallbacks() {
            @Override
            public void onSingleTap() {
                callback.onUserInteractionWakeHud();
                if (h.player == null) return;
                if (h.player.isPlaying()) {
                    h.player.pause();
                    h.ivCenterPause.setVisibility(View.VISIBLE);
                } else {
                    h.player.play();
                    h.ivCenterPause.setVisibility(View.GONE);
                }
            }

            @Override
            public void onHorizontalScrubPreview(int deltaMs) {
                if (h.player == null) return;
                long target = Math.max(0L, Math.min(h.player.getDuration(), h.player.getCurrentPosition() + deltaMs));
                String sign = deltaMs >= 0 ? "+" : "";
                h.tvGestureHud.setText(sign + (deltaMs / 1000) + "s -> " + formatMs(target));
                h.tvGestureHud.setVisibility(View.VISIBLE);
            }

            @Override
            public void onHorizontalScrubCommit(int deltaMs) {
                if (h.player == null) return;
                long target = Math.max(0L, Math.min(h.player.getDuration(), h.player.getCurrentPosition() + deltaMs));
                h.player.seekTo(target);
                int p = h.getBindingAdapterPosition();
                if (p >= 0 && p < videos.size()) {
                    videos.get(p).lastPositionMs = target;
                    dbHelper.saveWatchProgress(videos.get(p), target);
                }
                h.tvGestureHud.setVisibility(View.GONE);
            }

            @Override
            public void onDoubleTapSeek(int deltaMs) {
                callback.onUserInteractionWakeHud();
                if (h.player == null) return;
                long next = Math.max(0, Math.min(h.player.getDuration(), h.player.getCurrentPosition() + deltaMs));
                h.player.seekTo(next);
                int p = h.getBindingAdapterPosition();
                if (p >= 0 && p < videos.size()) videos.get(p).lastPositionMs = next;
                showHudMessage(h, deltaMs > 0 ? "+10s >>" : "<< -10s");
            }

            @Override
            public void onHoldSpeedStart() {
                if (h.player != null) {
                    h.player.setPlaybackParameters(new PlaybackParameters(2.0f));
                    h.tvGestureHud.setText("2.0x Fast Forward >>");
                    h.tvGestureHud.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onHoldSpeedEnd() {
                if (h.player != null) {
                    h.player.setPlaybackParameters(new PlaybackParameters(currentSpeed));
                    h.tvGestureHud.setVisibility(View.GONE);
                }
            }
        });

        if (position == activePosition) {
            activeHolder = h;
            startPlaybackForHolder(h, position);
        }
    }

    /**
     * Invisible left/right side edge swipe zones: swipe up/down strictly along the outer edge
     * so vertical page-swiping across the video is never accidentally intercepted.
     */
    private void bindInvisibleEdgeSwipes(ReelVH h) {
        boolean edgeEnabled = config.isFeatureEnabled("edge_gestures", true);
        h.leftEdgeSwipeZone.setVisibility(edgeEnabled ? View.VISIBLE : View.GONE);
        h.rightEdgeSwipeZone.setVisibility(edgeEnabled ? View.VISIBLE : View.GONE);
        if (!edgeEnabled) return;

        h.leftEdgeSwipeZone.setOnTouchListener(new View.OnTouchListener() {
            private float lastY = 0f;
            private boolean activeSlide = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                ViewParent vp = h.zoomContainer.getParent();
                int act = event.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN) {
                    lastY = event.getY();
                    activeSlide = false;
                    return true;
                } else if (act == MotionEvent.ACTION_MOVE) {
                    float dy = event.getY() - lastY;
                    if (!activeSlide && Math.abs(dy) > 22f) {
                        activeSlide = true;
                        if (vp != null) vp.requestDisallowInterceptTouchEvent(true);
                    }
                    if (activeSlide && context instanceof Activity) {
                        callback.onUserInteractionWakeHud();
                        float delta = -dy / Math.max(1f, v.getHeight() * 0.45f);
                        WindowManager.LayoutParams lp = ((Activity) context).getWindow().getAttributes();
                        float cur = lp.screenBrightness < 0 ? 0.5f : lp.screenBrightness;
                        float next = Math.max(0.03f, Math.min(1.0f, cur + delta));
                        lp.screenBrightness = next;
                        ((Activity) context).getWindow().setAttributes(lp);
                        showHudMessage(h, "Brightness: " + Math.round(next * 100f) + "%");
                    }
                    lastY = event.getY();
                    return true;
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                    activeSlide = false;
                    if (vp != null) vp.requestDisallowInterceptTouchEvent(false);
                    return true;
                }
                return false;
            }
        });

        h.rightEdgeSwipeZone.setOnTouchListener(new View.OnTouchListener() {
            private float lastY = 0f;
            private boolean activeSlide = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                ViewParent vp = h.zoomContainer.getParent();
                int act = event.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN) {
                    lastY = event.getY();
                    activeSlide = false;
                    return true;
                } else if (act == MotionEvent.ACTION_MOVE) {
                    float dy = event.getY() - lastY;
                    if (!activeSlide && Math.abs(dy) > 22f) {
                        activeSlide = true;
                        if (vp != null) vp.requestDisallowInterceptTouchEvent(true);
                    }
                    if (activeSlide) {
                        callback.onUserInteractionWakeHud();
                        float delta = -dy / Math.max(1f, v.getHeight() * 0.45f);
                        virtualVolumePercent = Math.max(0, Math.min(200, virtualVolumePercent + Math.round(delta * 200f)));
                        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
                        int maxSys = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                        if (virtualVolumePercent <= 100) {
                            int targetSys = Math.round((virtualVolumePercent / 100f) * maxSys);
                            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetSys, 0);
                            applyLoudnessBoost(h.player, 0);
                        } else {
                            am.setStreamVolume(AudioManager.STREAM_MUSIC, maxSys, 0);
                            int boostMb = (virtualVolumePercent - 100) * 15;
                            applyLoudnessBoost(h.player, boostMb);
                        }
                        showHudMessage(h, "Volume: " + virtualVolumePercent + "%");
                    }
                    lastY = event.getY();
                    return true;
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                    activeSlide = false;
                    if (vp != null) vp.requestDisallowInterceptTouchEvent(false);
                    return true;
                }
                return false;
            }
        });
    }

    private void populateQuickMovePins(ReelVH h, VideoItem video) {
        h.quickPinsContainer.removeAllViews();
        if (!config.isFeatureEnabled("quick_pins", true)) {
            h.quickPinsScroll.setVisibility(View.GONE);
            return;
        }
        List<FolderItem> pins = dbHelper.getPinnedFolders();
        if (pins.isEmpty()) {
            h.quickPinsScroll.setVisibility(View.GONE);
            return;
        }
        h.quickPinsScroll.setVisibility(View.VISIBLE);
        for (FolderItem pin : pins) {
            if (pin.path.equals(video.folderPath)) continue;
            TextView chip = new TextView(context);
            chip.setText("Move -> " + pin.name);
            chip.setTextColor(android.graphics.Color.parseColor("#38BDF8"));
            chip.setTextSize(10f);
            chip.getPaint().setFakeBoldText(true);
            chip.setBackgroundResource(R.drawable.bg_pin_chip);
            chip.setPadding(20, 8, 20, 8);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(10);
            chip.setLayoutParams(lp);

            chip.setOnClickListener(v -> {
                callback.onUserInteractionWakeHud();
                int curPos = h.getBindingAdapterPosition();
                if (curPos >= 0 && curPos < videos.size()) {
                    callback.onQuickPinMove(videos.get(curPos), curPos, new File(pin.path));
                }
            });
            h.quickPinsContainer.addView(chip);
        }
    }

    private void applyHudVisibility(ReelVH h) {
        h.bottomOverlayContainer.setVisibility(View.VISIBLE);
        h.bottomOverlayContainer.setAlpha(1.0f);

        h.horizontalDockScroll.setVisibility(config.isFeatureEnabled("horizontal_dock", true) ? View.VISIBLE : View.GONE);
        h.playbackNavBarBox.setVisibility(config.isFeatureEnabled("playback_nav_bar", true) ? View.VISIBLE : View.GONE);

        h.actionSnap.setVisibility(config.isFeatureEnabled("snap", true) ? View.VISIBLE : View.GONE);
        h.actionMove.setVisibility(config.isFeatureEnabled("move", true) ? View.VISIBLE : View.GONE);
        h.actionAbLoop.setVisibility(config.isFeatureEnabled("ab_loop", true) ? View.VISIBLE : View.GONE);
        h.actionBookmark.setVisibility(config.isFeatureEnabled("bookmark", true) ? View.VISIBLE : View.GONE);
        h.actionLock.setVisibility(config.isFeatureEnabled("lock_btn", true) ? View.VISIBLE : View.GONE);
        h.actionDelete.setVisibility(config.isFeatureEnabled("delete", true) ? View.VISIBLE : View.GONE);
        h.actionFavorite.setVisibility(config.isFeatureEnabled("favorite", true) ? View.VISIBLE : View.GONE);
        h.actionLoop.setVisibility(config.isFeatureEnabled("loop", true) ? View.VISIBLE : View.GONE);
        h.actionSpeed.setVisibility(config.isFeatureEnabled("speed", true) ? View.VISIBLE : View.GONE);
        h.actionDecoder.setVisibility(config.isFeatureEnabled("decoder", true) ? View.VISIBLE : View.GONE);
        h.actionAspect.setVisibility(config.isFeatureEnabled("aspect", true) ? View.VISIBLE : View.GONE);
        h.actionMore.setVisibility(config.isFeatureEnabled("more", true) ? View.VISIBLE : View.GONE);

        h.videoInfoRow.setVisibility(config.isFeatureEnabled("info_overlay", true) ? View.VISIBLE : View.GONE);
        h.seekbarRow.setVisibility(config.isFeatureEnabled("seekbar", true) ? View.VISIBLE : View.GONE);
    }

    private void updateDecoderBadge(ReelVH h) {
        int m = config.getDecoderMode();
        h.btnActionDecoder.setText(m == AppConfig.DECODER_HW ? "HW" : (m == AppConfig.DECODER_HW_PLUS ? "HW+" : "SW"));
    }

    @OptIn(markerClass = UnstableApi.class)
    private void startPlaybackForHolder(ReelVH h, int pos) {
        if (pos < 0 || pos >= videos.size()) return;
        VideoItem video = videos.get(pos);

        if (h.player == null) {
            h.player = EcoDecoderFactory.createEcoPlayer(context, config.getDecoderMode());
            h.playerView.setPlayer(h.player);
            h.playerView.setResizeMode(ASPECT_MODES[aspectIndex]);
        }

        h.player.setMediaItem(MediaItem.fromUri(video.uri));
        if (video.lastPositionMs > 0) {
            h.player.seekTo(video.lastPositionMs);
        }
        h.player.setRepeatMode(config.isLoopSingle() ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
        h.player.setPlaybackParameters(new PlaybackParameters(currentSpeed));
        h.player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_ENDED && !config.isLoopSingle()) {
                    int p = h.getBindingAdapterPosition();
                    if (p >= 0) callback.onVideoFinishedAutoAdvance(p);
                }
            }
        });
        h.player.prepare();
        h.player.play();
        h.ivCenterPause.setVisibility(View.GONE);
        startProgressLoop(h);
    }

    private void startProgressLoop(ReelVH h) {
        uiHandler.removeCallbacks(h.progressTicker);
        h.progressTicker = new Runnable() {
            @Override
            public void run() {
                if (h.player != null && h.player.isPlaying()) {
                    long dur = h.player.getDuration();
                    long cur = h.player.getCurrentPosition();
                    int p = h.getBindingAdapterPosition();
                    if (p >= 0 && p < videos.size()) {
                        videos.get(p).lastPositionMs = cur;
                    if (loopPointAMs != null && loopPointBMs != null && cur >= loopPointBMs) {
                        h.player.seekTo(loopPointAMs);
                    }
                    if (((cur / 1000L) % 5L) == 0L) {
                        dbHelper.saveWatchProgress(videos.get(p), cur);
                    }
                    }
                    if (activeHolder != null && activeHolder.player != null) {
                        audioProcessor.applyToSession(activeHolder.player.getAudioSessionId(), config);
                        updateSubtitleText(activeHolder, cur);
                    }
                    if (dur > 0) {
                        h.videoSeekBar.setProgress((int) ((cur * 1000L) / dur));
                        h.tvCurrentTime.setText(formatMs(cur));
                        h.tvTotalTime.setText(formatMs(dur));
                    }
                }
                uiHandler.postDelayed(this, 250);
            }
        };
        uiHandler.post(h.progressTicker);
    }

    @OptIn(markerClass = UnstableApi.class)
    private void applyLoudnessBoost(ExoPlayer player, int gainMb) {
        if (player == null) return;
        try {
            int sessionId = player.getAudioSessionId();
            if (sessionId > 0) {
                if (loudnessEnhancer != null) loudnessEnhancer.release();
                loudnessEnhancer = new LoudnessEnhancer(sessionId);
                loudnessEnhancer.setTargetGain(gainMb);
                loudnessEnhancer.setEnabled(gainMb > 0);
            }
        } catch (Exception ignored) {}
    }

    private Bitmap captureCurrentFrame(ReelVH h) {
        View surface = h.playerView.getVideoSurfaceView();
        if (surface instanceof TextureView) {
            return ((TextureView) surface).getBitmap();
        }
        return null;
    }

    private void showHudMessage(ReelVH h, String msg) {
        h.tvGestureHud.setText(msg);
        h.tvGestureHud.setVisibility(View.VISIBLE);
        uiHandler.removeCallbacks(h.hideHudRunnable);
        h.hideHudRunnable = () -> h.tvGestureHud.setVisibility(View.GONE);
        uiHandler.postDelayed(h.hideHudRunnable, 1100);
    }

    private void releasePlayer(ReelVH h) {
        uiHandler.removeCallbacks(h.progressTicker);
        if (h.player != null) {
            int p = h.getBindingAdapterPosition();
            if (p >= 0 && p < videos.size()) {
                videos.get(p).lastPositionMs = Math.max(0L, h.player.getCurrentPosition());
            }
            h.playerView.setPlayer(null);
            h.player.release();
            h.player = null;
        }
    }

    @Override
    public void onViewRecycled(@NonNull ReelVH holder) {
        releasePlayer(holder);
        super.onViewRecycled(holder);
    }

    @Override
    public int getItemCount() {
        return videos.size();
    }

    private String formatMs(long ms) {
        if (ms <= 0) return "00:00";
        long totalSec = ms / 1000;
        long min = totalSec / 60;
        long sec = totalSec % 60;
        return String.format(Locale.US, "%02d:%02d", min, sec);
    }

    private void updateSubtitleText(ReelVH h, long posMs) {
        if (h.tvSubtitleOverlay == null) return;
        if (!config.isSubtitlesEnabled()) {
            h.tvSubtitleOverlay.setVisibility(View.GONE);
            return;
        }
        h.tvSubtitleOverlay.setTextSize(config.getSubtitleFontSize());
        h.tvSubtitleOverlay.setTextColor(config.getSubtitleTextColor());
        h.tvSubtitleOverlay.setTranslationX(config.getSubPosX());
        h.tvSubtitleOverlay.setTranslationY(config.getSubPosY());

        String cue = SubtitleCueManager.findCueAt(loadedCues, posMs, config.getSubtitleOffsetMs());
        if (cue != null && !cue.isEmpty()) {
            h.tvSubtitleOverlay.setText(cue);
            h.tvSubtitleOverlay.setVisibility(View.VISIBLE);
        } else {
            h.tvSubtitleOverlay.setVisibility(View.GONE);
        }

    }

    private void bindSubtitleDrag(ReelVH h) {
        if (h.tvSubtitleOverlay == null) return;
        h.tvSubtitleOverlay.setOnTouchListener(new View.OnTouchListener() {
            private float sx, sy, baseX, baseY;
            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                int a = ev.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    sx = ev.getRawX();
                    sy = ev.getRawY();
                    baseX = v.getTranslationX();
                    baseY = v.getTranslationY();
                    return true;
                } else if (a == MotionEvent.ACTION_MOVE) {
                    float nx = baseX + (ev.getRawX() - sx);
                    float ny = baseY + (ev.getRawY() - sy);
                    v.setTranslationX(nx);
                    v.setTranslationY(ny);
                    config.setSubPos(nx, ny);
                    return true;
                }
                return false;
            }
        });
    }

    static class ReelVH extends RecyclerView.ViewHolder {
        final ZoomablePlayerContainer zoomContainer;
        final PlayerView playerView;
        final View leftEdgeSwipeZone, rightEdgeSwipeZone;
        final ImageView ivCenterPause;
        final TextView tvGestureHud, tvSubtitleOverlay, tvVideoTitle, tvVideoMeta, tvCurrentTime, tvTotalTime;
        final TextView tvAbLoopLabel, tvLoopLabel, tvSpeedLabel, tvAspectLabel, btnActionAbLoop, btnActionBookmark, btnActionDecoder;
        final HorizontalScrollView horizontalDockScroll, quickPinsScroll;
        final LinearLayout bottomOverlayContainer, playbackNavBarBox, horizontalActionDock;
        final LinearLayout actionSnap, actionMove, actionDelete, actionAbLoop, actionBookmark, actionLock, actionFavorite, actionLoop, actionSpeed, actionDecoder, actionAspect, actionMore;
        final LinearLayout videoInfoRow, seekbarRow, quickPinsContainer;
        final ImageButton btnActionSnap, btnActionMove, btnActionDelete, btnActionLock, btnActionFavorite, btnActionLoop, btnActionSpeed, btnActionAspect, btnActionMore;
        final SeekBar videoSeekBar;

        ExoPlayer player;
        Runnable progressTicker;
        Runnable hideHudRunnable;

        ReelVH(@NonNull View v) {
            super(v);
            zoomContainer = v.findViewById(R.id.zoomContainer);
            playerView = v.findViewById(R.id.playerView);
            leftEdgeSwipeZone = v.findViewById(R.id.leftEdgeSwipeZone);
            rightEdgeSwipeZone = v.findViewById(R.id.rightEdgeSwipeZone);
            ivCenterPause = v.findViewById(R.id.ivCenterPause);
            tvGestureHud = v.findViewById(R.id.tvGestureHud);
            tvSubtitleOverlay = v.findViewById(R.id.tvSubtitleOverlay);
            tvVideoTitle = v.findViewById(R.id.tvVideoTitle);
            tvVideoMeta = v.findViewById(R.id.tvVideoMeta);
            tvCurrentTime = v.findViewById(R.id.tvCurrentTime);
            tvTotalTime = v.findViewById(R.id.tvTotalTime);
            tvLoopLabel = v.findViewById(R.id.tvLoopLabel);
            tvSpeedLabel = v.findViewById(R.id.tvSpeedLabel);
            tvAspectLabel = v.findViewById(R.id.tvAspectLabel);
            btnActionDecoder = v.findViewById(R.id.btnActionDecoder);

            horizontalDockScroll = v.findViewById(R.id.horizontalDockScroll);
            quickPinsScroll = v.findViewById(R.id.quickPinsScroll);
            bottomOverlayContainer = v.findViewById(R.id.bottomOverlayContainer);
            playbackNavBarBox = v.findViewById(R.id.playbackNavBarBox);
            horizontalActionDock = v.findViewById(R.id.horizontalActionDock);

            actionSnap = v.findViewById(R.id.actionSnap);
            actionMove = v.findViewById(R.id.actionMove);
            actionAbLoop = v.findViewById(R.id.actionAbLoop);
            actionBookmark = v.findViewById(R.id.actionBookmark);
            actionLock = v.findViewById(R.id.actionLock);
            actionDelete = v.findViewById(R.id.actionDelete);
            actionFavorite = v.findViewById(R.id.actionFavorite);
            actionLoop = v.findViewById(R.id.actionLoop);
            actionSpeed = v.findViewById(R.id.actionSpeed);
            actionDecoder = v.findViewById(R.id.actionDecoder);
            actionAspect = v.findViewById(R.id.actionAspect);
            actionMore = v.findViewById(R.id.actionMore);

            videoInfoRow = v.findViewById(R.id.videoInfoRow);
            seekbarRow = v.findViewById(R.id.seekbarRow);
            quickPinsContainer = v.findViewById(R.id.quickPinsContainer);

            btnActionSnap = v.findViewById(R.id.btnActionSnap);
            btnActionMove = v.findViewById(R.id.btnActionMove);
            btnActionAbLoop = v.findViewById(R.id.btnActionAbLoop);
            btnActionBookmark = v.findViewById(R.id.btnActionBookmark);
            btnActionLock = v.findViewById(R.id.btnActionLock);
            tvAbLoopLabel = v.findViewById(R.id.tvAbLoopLabel);
            btnActionDelete = v.findViewById(R.id.btnActionDelete);
            btnActionFavorite = v.findViewById(R.id.btnActionFavorite);
            btnActionLoop = v.findViewById(R.id.btnActionLoop);
            btnActionSpeed = v.findViewById(R.id.btnActionSpeed);
            btnActionAspect = v.findViewById(R.id.btnActionAspect);
            btnActionMore = v.findViewById(R.id.btnActionMore);
            videoSeekBar = v.findViewById(R.id.videoSeekBar);
        }
    }
}
