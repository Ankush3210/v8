package com.ankush.reelflow.ui.main;

import android.Manifest;
import android.app.PictureInPictureParams;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Rational;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.media3.common.Format;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.ankush.reelflow.R;
import com.ankush.reelflow.data.FolderItem;
import com.ankush.reelflow.data.VaultDatabaseHelper;
import com.ankush.reelflow.data.VideoItem;
import com.ankush.reelflow.engine.MediaStoreScanner;
import com.ankush.reelflow.theme.AppConfig;
import com.ankush.reelflow.ui.feed.ReelsAdapter;
import com.ankush.reelflow.ui.organizer.FileTransferManager;
import com.ankush.reelflow.ui.organizer.FolderPickerSheet;
import com.ankush.reelflow.ui.settings.AudioSubtitleSheet;
import com.ankush.reelflow.ui.settings.HudCustomizerSheet;
import com.ankush.reelflow.ui.settings.ThemeStudioSheet;

import java.io.File;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private AppConfig config;
    private VaultDatabaseHelper dbHelper;
    private FileTransferManager transferManager;

    private DrawerLayout drawerLayout;
    private FrameLayout rootContainer, frontBrowserScreen, playerScreen;
    private LinearLayout folderVideosScreen, loadingOverlay, emptyView, audioModeBanner;
    private ImageView ivCustomWallpaper;
    private View wallpaperDimLayer;
    private EditText etFrontSearch;
    private TextView tvFrontHeaderTitle, chipAllVideos, chipFavorites, chipHistory, chipShowHidden, tvSelectedFolderName, tvLoadingText, tvMainLastPlayTitle, tvMainLastPlayMeta, tvFolderLastPlayTitle, tvFolderLastPlayMeta;
    private RecyclerView rvFrontFolders, rvFolderVideos;
    private ViewPager2 viewPagerReels;

    private final List<VideoItem> allVideos = new ArrayList<>();
    private final List<FolderItem> allFolders = new ArrayList<>();
    private final List<FolderItem> displayedFolders = new ArrayList<>();
    private final List<VideoItem> currentFolderVideos = new ArrayList<>();
    private final List<VideoItem> activePlaylist = new ArrayList<>();

    private FrontFolderAdapter frontFolderAdapter;
    private FolderVideosAdapter folderVideosAdapter;
    private ReelsAdapter reelsAdapter;

    private String currentFolderTitle = "All Videos";
    private String currentFolderPath = "ALL";
    private String activePlaylistLabel = "All Videos";
    private boolean isAudioOnlyMode = false;
    private CountDownTimer sleepTimer;

    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final Runnable ecoHudDimRunnable = () -> {
        if (config != null && config.isAutoDimHud() && playerScreen.getVisibility() == View.VISIBLE) {
            if (reelsAdapter != null) reelsAdapter.setHudDimmed(true);
        }
    };

    private final ActivityResultLauncher<String> readPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) checkFullStorageAndLoad();
            });

    private final ActivityResultLauncher<String[]> subtitlePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    try {
                        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (Exception ignored) {}
                    config.setSubtitleUri(uri.toString());
                    config.setSubtitlesEnabled(true);
                    if (reelsAdapter != null) reelsAdapter.reloadSubtitles();
                    Toast.makeText(this, "Subtitle file loaded (drag text anywhere on video)", Toast.LENGTH_LONG).show();
                }
            });

    private final ActivityResultLauncher<String> wallpaperPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    try {
                        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (Exception ignored) {}
                    config.setWallpaperUri(uri.toString());
                    applyThemeAndWallpaper();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_main);

        config = new AppConfig(this);
        dbHelper = new VaultDatabaseHelper(this);
        transferManager = new FileTransferManager(this, ioExecutor, dbHelper);

        drawerLayout = findViewById(R.id.drawerLayout);
        rootContainer = findViewById(R.id.rootContainer);
        frontBrowserScreen = findViewById(R.id.frontBrowserScreen);
        folderVideosScreen = findViewById(R.id.folderVideosScreen);
        playerScreen = findViewById(R.id.playerScreen);
        ivCustomWallpaper = findViewById(R.id.ivCustomWallpaper);
        wallpaperDimLayer = findViewById(R.id.wallpaperDimLayer);
        etFrontSearch = findViewById(R.id.etFrontSearch);
        tvFrontHeaderTitle = findViewById(R.id.tvFrontHeaderTitle);
        chipAllVideos = findViewById(R.id.chipAllVideos);
        chipFavorites = findViewById(R.id.chipFavorites);
        chipHistory = findViewById(R.id.chipHistory);
        chipShowHidden = findViewById(R.id.chipShowHidden);
        tvMainLastPlayTitle = findViewById(R.id.tvMainLastPlayTitle);
        tvMainLastPlayMeta = findViewById(R.id.tvMainLastPlayMeta);
        tvFolderLastPlayTitle = findViewById(R.id.tvFolderLastPlayTitle);
        tvFolderLastPlayMeta = findViewById(R.id.tvFolderLastPlayMeta);
        tvSelectedFolderName = findViewById(R.id.tvSelectedFolderName);
        tvLoadingText = findViewById(R.id.tvLoadingText);
        rvFrontFolders = findViewById(R.id.rvFrontFolders);
        rvFolderVideos = findViewById(R.id.rvFolderVideos);
        viewPagerReels = findViewById(R.id.viewPagerReels);
        loadingOverlay = findViewById(R.id.loadingOverlay);
        emptyView = findViewById(R.id.emptyView);
        audioModeBanner = findViewById(R.id.audioModeBanner);

        applyThemeAndWallpaper();
        setupFrontFolderBrowser();
        setupFolderVideosList();
        setupDrawerMenu();
        setupReelsPlayer();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START);
                } else if (playerScreen.getVisibility() == View.VISIBLE) {
                    closePlayerBackToFolderVideos();
                } else if (folderVideosScreen.getVisibility() == View.VISIBLE) {
                    closeFolderVideosBackToFolders();
                } else {
                    finish();
                }
            }
        });

        findViewById(R.id.btnGrantPerm).setOnClickListener(v -> requestStoragePermissions());
        requestStoragePermissions();
    }

    private void setupFrontFolderBrowser() {
        applyFolderLayoutManager();
        frontFolderAdapter = new FrontFolderAdapter();
        rvFrontFolders.setAdapter(frontFolderAdapter);

        findViewById(R.id.btnOpenDrawer).setOnClickListener(v -> drawerLayout.openDrawer(GravityCompat.START));

        findViewById(R.id.btnSearchToggle).setOnClickListener(v -> {
            if (etFrontSearch.getVisibility() == View.VISIBLE) {
                etFrontSearch.setText("");
                etFrontSearch.setVisibility(View.GONE);
            } else {
                etFrontSearch.setVisibility(View.VISIBLE);
                etFrontSearch.requestFocus();
            }
        });

        etFrontSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterDisplayedFolders(s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        findViewById(R.id.btnViewSortDialog).setOnClickListener(v -> openFolderLayoutDialog());

        chipAllVideos.setOnClickListener(v -> openFolderVideosScreen("ALL", "All Videos"));
        chipFavorites.setOnClickListener(v -> openFolderVideosScreen("FAVORITES", "Favorites"));

        chipShowHidden.setText("Hidden: " + (config.isShowHidden() ? "ON" : "OFF"));
        chipHistory.setOnClickListener(v -> openLastTenHistoryDialog());

        findViewById(R.id.btnResumeMainLastPlay).setOnClickListener(v -> resumeFromRecord(dbHelper.getGlobalLastPlayed()));
        findViewById(R.id.btnResumeFolderLastPlay).setOnClickListener(v -> resumeFromRecord(dbHelper.getLastPlayedInFolder(currentFolderPath)));

        com.google.android.material.button.MaterialButton btnUnlock = findViewById(R.id.btnUnlockTouch);
        btnUnlock.setOnClickListener(v -> {
            btnUnlock.setVisibility(View.GONE);
            if (reelsAdapter != null) reelsAdapter.setTouchLocked(false);
            Toast.makeText(this, "Touch unlocked", Toast.LENGTH_SHORT).show();
        });

        refreshLastPlayBars();

        chipShowHidden.setOnClickListener(v -> {
            boolean next = !config.isShowHidden();
            config.setShowHidden(next);
            chipShowHidden.setText("Hidden: " + (next ? "ON" : "OFF"));
            scanAllVideosFast();
        });

    }

    private void setupFolderVideosList() {
        rvFolderVideos.setLayoutManager(new LinearLayoutManager(this));
        folderVideosAdapter = new FolderVideosAdapter();
        rvFolderVideos.setAdapter(folderVideosAdapter);

        findViewById(R.id.btnBackFromVideoList).setOnClickListener(v -> closeFolderVideosBackToFolders());
        findViewById(R.id.btnPlayFolderFromTop).setOnClickListener(v -> {
            if (!currentFolderVideos.isEmpty()) {
                startReelsFromList(currentFolderVideos, 0, currentFolderTitle, false);
            }
        });
    }

    private void openFolderVideosScreen(String folderPath, String folderName) {
        currentFolderPath = folderPath;
        currentFolderTitle = folderName;
        rebuildCurrentFolderVideos();

        if (currentFolderVideos.isEmpty()) {
            Toast.makeText(this, "No videos in " + folderName, Toast.LENGTH_SHORT).show();
            return;
        }

        tvSelectedFolderName.setText(folderName + " (" + currentFolderVideos.size() + ")");
        frontBrowserScreen.setVisibility(View.GONE);
        folderVideosScreen.setVisibility(View.VISIBLE);
        folderVideosAdapter.notifyDataSetChanged();
        refreshLastPlayBars();
    }

    private void rebuildCurrentFolderVideos() {
        currentFolderVideos.clear();
        if ("ALL".equals(currentFolderPath)) {
            currentFolderVideos.addAll(allVideos);
        } else if ("FAVORITES".equals(currentFolderPath)) {
            Set<String> favs = dbHelper.getFavoritePaths();
            for (VideoItem v : allVideos) {
                if (favs.contains(v.filePath)) currentFolderVideos.add(v);
            }
        } else {
            for (VideoItem v : allVideos) {
                if (v.folderPath.equals(currentFolderPath)) currentFolderVideos.add(v);
            }
        }
        tvSelectedFolderName.setText(currentFolderTitle + " (" + currentFolderVideos.size() + ")");
    }

    private void closeFolderVideosBackToFolders() {
        folderVideosScreen.setVisibility(View.GONE);
        frontBrowserScreen.setVisibility(View.VISIBLE);
        updateHeaderChips();
        frontFolderAdapter.notifyDataSetChanged();
    }

    private void closePlayerBackToFolderVideos() {
        mainHandler.removeCallbacks(ecoHudDimRunnable);
        if (reelsAdapter != null) reelsAdapter.pauseCurrent();
        applyImmersiveFullScreen(false);
        playerScreen.setVisibility(View.GONE);
        rebuildCurrentFolderVideos();
        folderVideosScreen.setVisibility(View.VISIBLE);
        folderVideosAdapter.notifyDataSetChanged();
        refreshLastPlayBars();
    }

    private void startReelsFromList(List<VideoItem> sourceList, int startIndex, String title, boolean shuffle) {
        activePlaylist.clear();
        activePlaylist.addAll(sourceList);
        if (shuffle) {
            Collections.shuffle(activePlaylist);
            startIndex = 0;
        }
        activePlaylistLabel = title;
        int safeStart = Math.max(0, Math.min(startIndex, activePlaylist.size() - 1));

        frontBrowserScreen.setVisibility(View.GONE);
        folderVideosScreen.setVisibility(View.GONE);
        playerScreen.setVisibility(View.VISIBLE);
        applyImmersiveFullScreen(true);
        reelsAdapter.notifyDataSetChanged();
        viewPagerReels.setCurrentItem(safeStart, false);
        viewPagerReels.post(() -> activatePage(safeStart));
        wakeEcoHud();
    }

    private void setupDrawerMenu() {
        applyOrientationMode();
        if (reelsAdapter != null) reelsAdapter.reloadSubtitles();

        findViewById(R.id.drawerItemLast10History).setOnClickListener(v -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            openLastTenHistoryDialog();
        });

        findViewById(R.id.drawerItemBookmarks).setOnClickListener(v -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            openBookmarksDialog();
        });

        findViewById(R.id.drawerItemOrientation).setOnClickListener(v -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            String[] modes = {"Auto Rotate", "Vertical (Portrait)", "Horizontal (Landscape — MX / VLC)"};
            new AlertDialog.Builder(this)
                    .setTitle("Screen Orientation Mode")
                    .setSingleChoiceItems(modes, config.getOrientationMode(), (d, which) -> {
                        config.setOrientationMode(which);
                        applyOrientationMode();
                        d.dismiss();
                    })
                    .show();
        });

        findViewById(R.id.drawerItemAudioStudio).setOnClickListener(v -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            ExoPlayer p = reelsAdapter != null ? reelsAdapter.getActivePlayer() : null;
            AudioSubtitleSheet.showAudioStudio(this, config, p, new AudioSubtitleSheet.AudioSubCallbacks() {
                @Override public void onAudioSettingsChanged() {
                    if (reelsAdapter != null) reelsAdapter.applyLiveAudioConfig();
                }
                @Override public void onSelectAudioTrack(int trackIndex) {
                    if (p != null) {
                        p.setTrackSelectionParameters(
                                p.getTrackSelectionParameters().buildUpon()
                                        .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_AUDIO, false)
                                        .build()
                        );
                    }
                }
                @Override public void onPickSubtitleFile() {
                    subtitlePickerLauncher.launch(new String[]{"text/*", "application/x-subrip", "*/*"});
                }
                @Override public void onSubtitleSettingsChanged() {
                    if (reelsAdapter != null) reelsAdapter.reloadSubtitles();
                }
            });
        });

        findViewById(R.id.drawerItemSubtitleStudio).setOnClickListener(v -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            ExoPlayer p = reelsAdapter != null ? reelsAdapter.getActivePlayer() : null;
            AudioSubtitleSheet.showSubtitleStudio(this, config, new AudioSubtitleSheet.AudioSubCallbacks() {
                @Override public void onAudioSettingsChanged() {
                    if (reelsAdapter != null) reelsAdapter.applyLiveAudioConfig();
                }
                @Override public void onSelectAudioTrack(int trackIndex) {}
                @Override public void onPickSubtitleFile() {
                    subtitlePickerLauncher.launch(new String[]{"text/*", "application/x-subrip", "*/*"});
                }
                @Override public void onSubtitleSettingsChanged() {
                    if (reelsAdapter != null) reelsAdapter.reloadSubtitles();
                }
            });
        });

        findViewById(R.id.drawerItemThemes).setOnClickListener(v -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            ThemeStudioSheet.show(this, config, new ThemeStudioSheet.ThemeChangedCallback() {
                @Override public void onThemeUpdated() { applyThemeAndWallpaper(); }
                @Override public void onRequestWallpaperPick() { wallpaperPickerLauncher.launch("image/*"); }
            });
        });

        findViewById(R.id.drawerItemLayouts).setOnClickListener(v -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            openFolderLayoutDialog();
        });

        findViewById(R.id.drawerItemVideoOverlay).setOnClickListener(v -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            HudCustomizerSheet.showVideoOverlayControlsSheet(this, config, () -> {
                if (reelsAdapter != null) reelsAdapter.refreshHudVisibility();
            });
        });

        findViewById(R.id.drawerItemPinnedFolders).setOnClickListener(v -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            FolderPickerSheet.show(this, "Pin Folders to Quick-Move Strip", true, allFolders, config, dbHelper,
                    new FolderPickerSheet.FolderSelectListener() {
                        @Override public void onFolderChosen(FolderItem folder) {
                            dbHelper.togglePinFolder(folder.path, folder.name);
                            frontFolderAdapter.notifyDataSetChanged();
                        }
                        @Override public void onPinsUpdated() {
                            frontFolderAdapter.notifyDataSetChanged();
                            if (reelsAdapter != null) reelsAdapter.refreshHudVisibility();
                        }
                    });
        });

        findViewById(R.id.drawerItemDecoder).setOnClickListener(v -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            String[] modes = {"HW Decoder (Recommended Eco Battery)", "HW+ Decoder", "SW Decoder"};
            new AlertDialog.Builder(this)
                    .setTitle("Select Video Decoder")
                    .setSingleChoiceItems(modes, config.getDecoderMode(), (d, which) -> {
                        config.setDecoderMode(which);
                        d.dismiss();
                        Toast.makeText(this, "Decoder updated", Toast.LENGTH_SHORT).show();
                    })
                    .show();
        });

        findViewById(R.id.drawerItemRefresh).setOnClickListener(v -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            scanAllVideosFast();
        });
    }

    private void openFolderLayoutDialog() {
        HudCustomizerSheet.showFolderLayoutDialog(this, config, new HudCustomizerSheet.LayoutSettingsCallback() {
            @Override
            public void onFolderLayoutOrFieldsChanged() {
                applyFolderLayoutManager();
                frontFolderAdapter.notifyDataSetChanged();
            }

            @Override
            public void onFolderSortChanged() {
                chipShowHidden.setText("Hidden: " + (config.isShowHidden() ? "ON" : "OFF"));
                scanAllVideosFast();
            }
        });
    }

    private void applyFolderLayoutManager() {
        if (config.isGridLayout()) {
            rvFrontFolders.setLayoutManager(new GridLayoutManager(this, 2));
        } else {
            rvFrontFolders.setLayoutManager(new LinearLayoutManager(this));
        }
    }

    private void setupReelsPlayer() {
        reelsAdapter = new ReelsAdapter(this, activePlaylist, config, dbHelper, new ReelsAdapter.ReelCallback() {
            @Override
            public void onOneClickMoveDialog(VideoItem video, int pos) {
                openMoveToFolderSheet(video, pos, true, true);
            }

            @Override
            public void onQuickPinMove(VideoItem video, int pos, File destFolder) {
                executeMoveOrCopy(video, pos, destFolder, true, true);
            }

            @Override
            public void onOneClickDelete(VideoItem video, int pos) {
                performDelete(video, pos, true);
            }

            @Override
            public void onSnapScreenshot(VideoItem video, Bitmap frame) {
                saveFramePng(frame);
            }

            @Override
            public void onAddBookmark(VideoItem video, long posMs) {
                dbHelper.addBookmark(video, posMs, "Scene @ " + formatDurationShort(posMs));
                Toast.makeText(MainActivity.this, "Saved bookmark at " + formatDurationShort(posMs), Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onLockTouchToggled(boolean locked) {
                findViewById(R.id.btnUnlockTouch).setVisibility(locked ? View.VISIBLE : View.GONE);
                Toast.makeText(MainActivity.this, "Touch locked — tap top-right lock to unlock", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onToggleFavorite(VideoItem video, int pos) {
                boolean nowFav = dbHelper.toggleFavorite(video.filePath);
                reelsAdapter.notifyItemChanged(pos);
                updateHeaderChips();
                Toast.makeText(MainActivity.this, nowFav ? "Added to Favorites" : "Removed from Favorites", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onVideoFinishedAutoAdvance(int pos) {
                if (pos + 1 < activePlaylist.size()) {
                    viewPagerReels.setCurrentItem(pos + 1, true);
                }
            }

            @Override
            public void onOpenMoreTools(VideoItem video, int pos, ExoPlayer player, Bitmap currentFrame) {
                openVideo3DotMenu(video, pos, player, currentFrame, true);
            }

            @Override
            public void onUserInteractionWakeHud() {
                wakeEcoHud();
            }
        });

        viewPagerReels.setAdapter(reelsAdapter);
        viewPagerReels.setOffscreenPageLimit(1);
        viewPagerReels.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                activatePage(position);
                wakeEcoHud();
            }
        });
    }

    /**
     * 3-Dot Action Sheet (works both from Folder Video List and inside Reels Player):
     * Move, Copy, Delete, Info, Cut/Trim, Resize (Canvas Mode), Extract Audio, Rename.
     */
    private void openVideo3DotMenu(VideoItem video, int pos, ExoPlayer player, Bitmap frame, boolean inPlayer) {
        String[] opts = {
                "1. Move to Folder (Real Storage Move)",
                "2. Copy to Folder",
                "3. Delete Video (Real Storage Delete + Undo)",
                "4. Video File Information",
                "5. Cut / Trim Segment",
                "6. Resize / Fit-Fill Mode",
                "7. Extract Audio Track (.m4a)",
                "8. Rename Video File"
        };

        new AlertDialog.Builder(this)
                .setTitle(video.name)
                .setItems(opts, (d, which) -> {
                    if (which == 0) openMoveToFolderSheet(video, pos, true, inPlayer);
                    else if (which == 1) openMoveToFolderSheet(video, pos, false, inPlayer);
                    else if (which == 2) performDelete(video, pos, inPlayer);
                    else if (which == 3) showMediaInfoDialog(video, player);
                    else if (which == 4) openCutVideoDialog(video);
                    else if (which == 5) {
                        if (reelsAdapter != null) {
                            reelsAdapter.cycleAspectMode();
                        }
                    } else if (which == 6) {
                        Toast.makeText(this, "Extracting audio...", Toast.LENGTH_SHORT).show();
                        transferManager.extractAudioTrack(video, (ok, msg, out) ->
                                Toast.makeText(this, msg, Toast.LENGTH_LONG).show());
                    } else if (which == 7) openRenameDialog(video, pos, inPlayer);
                })
                .show();
    }

    private void openCutVideoDialog(VideoItem video) {
        long totalSec = Math.max(1L, video.durationMs / 1000L);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 24, 48, 12);

        EditText etStart = new EditText(this);
        etStart.setHint("Start second (e.g. 0)");
        etStart.setText("0");
        box.addView(etStart);

        EditText etEnd = new EditText(this);
        etEnd.setHint("End second (max " + totalSec + ")");
        etEnd.setText(String.valueOf(Math.min(15L, totalSec)));
        box.addView(etEnd);

        new AlertDialog.Builder(this)
                .setTitle("Cut / Trim Video (Seconds)")
                .setView(box)
                .setPositiveButton("Cut & Save", (d, w) -> {
                    try {
                        int s = Integer.parseInt(etStart.getText().toString().trim());
                        int e = Integer.parseInt(etEnd.getText().toString().trim());
                        if (e <= s) {
                            Toast.makeText(this, "End second must be greater than start", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        Toast.makeText(this, "Cutting segment...", Toast.LENGTH_SHORT).show();
                        transferManager.cutAndSaveVideo(video, s, e, (ok, msg, out) -> {
                            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                            if (ok) scanAllVideosFast();
                        });
                    } catch (Exception ex) {
                        Toast.makeText(this, "Enter valid numbers", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void performDelete(VideoItem video, int pos, boolean inPlayer) {
        View anchor = inPlayer ? viewPagerReels : rvFolderVideos;
        transferManager.oneClickDeleteWithUndo(anchor, video, pos, new FileTransferManager.TransferResult() {
            @Override public void onMoveSuccess(File destFile, String oldFolderPath) {}
            @Override public void onCopySuccess(String destFolderName) {}

            @Override
            public void onOneClickDeleted(VideoItem delVideo, int removedPos, File stagedTrashFile) {
                allVideos.remove(delVideo);
                currentFolderVideos.remove(delVideo);
                updateFolderStats(delVideo.folderPath, null, null, delVideo.sizeBytes);
                if (inPlayer) {
                    removeItemFromPlaylistKeepingPosition(removedPos);
                } else {
                    folderVideosAdapter.notifyDataSetChanged();
        refreshLastPlayBars();
                    tvSelectedFolderName.setText(currentFolderTitle + " (" + currentFolderVideos.size() + ")");
                }
            }

            @Override
            public void onRestored(VideoItem restoredVideo, int restorePos) {
                allVideos.add(0, restoredVideo);
                currentFolderVideos.add(0, restoredVideo);
                updateFolderStats(null, restoredVideo.folderPath, restoredVideo.folderName, restoredVideo.sizeBytes);
                if (inPlayer) {
                    int insertIdx = Math.min(restorePos, activePlaylist.size());
                    activePlaylist.add(insertIdx, restoredVideo);
                    reelsAdapter.notifyItemInserted(insertIdx);
                    viewPagerReels.setCurrentItem(insertIdx, false);
                    activatePage(insertIdx);
                } else {
                    folderVideosAdapter.notifyDataSetChanged();
        refreshLastPlayBars();
                }
                Toast.makeText(MainActivity.this, "Restored video", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void openMoveToFolderSheet(VideoItem video, int pos, boolean isMove, boolean inPlayer) {
        List<FolderItem> targets = new ArrayList<>();
        for (FolderItem f : allFolders) {
            if (!isMove || !f.path.equals(video.folderPath)) {
                targets.add(f);
            }
        }

        FolderPickerSheet.show(this, isMove ? "Move Video To Folder" : "Copy Video To Folder", isMove, targets, config, dbHelper,
                new FolderPickerSheet.FolderSelectListener() {
                    @Override
                    public void onFolderChosen(FolderItem folder) {
                        executeMoveOrCopy(video, pos, new File(folder.path), isMove, inPlayer);
                    }

                    @Override
                    public void onPinsUpdated() {
                        reelsAdapter.refreshHudVisibility();
                    }
                });
    }

    private void executeMoveOrCopy(VideoItem video, int pos, File destDir, boolean isMove, boolean inPlayer) {
        transferManager.moveOrCopyVideo(video, destDir, isMove, new FileTransferManager.TransferResult() {
            @Override
            public void onMoveSuccess(File destFile, String oldFolderPath) {
                updateFolderStats(oldFolderPath, destDir.getAbsolutePath(), destDir.getName(), video.sizeBytes);
                Toast.makeText(MainActivity.this, "Moved to " + destDir.getName(), Toast.LENGTH_SHORT).show();
                if (!"ALL".equals(currentFolderPath)) {
                    currentFolderVideos.remove(video);
                    if (inPlayer) {
                        removeItemFromPlaylistKeepingPosition(pos);
                    } else {
                        folderVideosAdapter.notifyDataSetChanged();
        refreshLastPlayBars();
                        tvSelectedFolderName.setText(currentFolderTitle + " (" + currentFolderVideos.size() + ")");
                    }
                } else {
                    if (inPlayer && pos >= 0) reelsAdapter.notifyItemChanged(pos);
                    else folderVideosAdapter.notifyDataSetChanged();
        refreshLastPlayBars();
                }
            }

            @Override
            public void onCopySuccess(String destFolderName) {
                updateFolderStats(null, destDir.getAbsolutePath(), destFolderName, video.sizeBytes);
                Toast.makeText(MainActivity.this, "Copied to " + destFolderName, Toast.LENGTH_SHORT).show();
            }

            @Override public void onOneClickDeleted(VideoItem video, int removedPos, File stagedTrashFile) {}
            @Override public void onRestored(VideoItem video, int restorePos) {}
        });
    }

    private void removeItemFromPlaylistKeepingPosition(int position) {
        if (position < 0 || position >= activePlaylist.size()) return;
        activePlaylist.remove(position);
        reelsAdapter.notifyItemRemoved(position);
        if (activePlaylist.isEmpty()) {
            closePlayerBackToFolderVideos();
            return;
        }
        int stayPos = Math.min(position, activePlaylist.size() - 1);
        viewPagerReels.setCurrentItem(stayPos, false);
        viewPagerReels.post(() -> activatePage(stayPos));
    }

    private void updateFolderStats(String oldPath, String newPath, String newName, long bytes) {
        if (oldPath != null) {
            for (int i = 0; i < allFolders.size(); i++) {
                FolderItem f = allFolders.get(i);
                if (f.path.equals(oldPath)) {
                    f.count--;
                    f.totalBytes = Math.max(0, f.totalBytes - bytes);
                    if (f.count <= 0) allFolders.remove(i);
                    break;
                }
            }
        }
        if (newPath != null) {
            boolean found = false;
            for (FolderItem f : allFolders) {
                if (f.path.equals(newPath)) {
                    f.count++;
                    f.totalBytes += bytes;
                    found = true;
                    break;
                }
            }
            if (!found) {
                allFolders.add(0, new FolderItem(newName, newPath, 1, bytes, System.currentTimeMillis() / 1000L));
            }
        }
        filterDisplayedFolders(etFrontSearch.getText().toString());
    }

    private void openRenameDialog(VideoItem video, int pos, boolean inPlayer) {
        EditText input = new EditText(this);
        input.setText(video.name);
        new AlertDialog.Builder(this)
                .setTitle("Rename Video")
                .setView(input)
                .setPositiveButton("Rename", (d, w) -> {
                    String newName = input.getText().toString().trim();
                    if (newName.isEmpty() || newName.equals(video.name)) return;
                    File src = new File(video.filePath);
                    File dst = new File(src.getParentFile(), newName);
                    if (src.renameTo(dst)) {
                        video.name = newName;
                        video.filePath = dst.getAbsolutePath();
                        MediaScannerConnection.scanFile(this, new String[]{dst.getAbsolutePath()}, new String[]{"video/*"}, null);
                        if (inPlayer && pos >= 0) reelsAdapter.notifyItemChanged(pos);
                        else folderVideosAdapter.notifyDataSetChanged();
        refreshLastPlayBars();
                        Toast.makeText(this, "Renamed", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Rename failed", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void wakeEcoHud() {
        mainHandler.removeCallbacks(ecoHudDimRunnable);
        if (reelsAdapter != null) reelsAdapter.setHudDimmed(false);
        if (config.isAutoDimHud()) {
            mainHandler.postDelayed(ecoHudDimRunnable, 3500);
        }
    }

    private void refreshLastPlayBars() {
        VaultDatabaseHelper.WatchProgressRecord globalLast = dbHelper.getGlobalLastPlayed();
        if (globalLast != null) {
            tvMainLastPlayTitle.setText(globalLast.fileName);
            tvMainLastPlayMeta.setText(globalLast.folderName + " • Watched " + formatDurationShort(globalLast.positionMs)
                    + (globalLast.durationMs > 0 ? " / " + formatDurationShort(globalLast.durationMs) : ""));
        } else {
            tvMainLastPlayTitle.setText("No video played yet");
            tvMainLastPlayMeta.setText("Tap any folder or video to start");
        }

        VaultDatabaseHelper.WatchProgressRecord folderLast = dbHelper.getLastPlayedInFolder(currentFolderPath);
        if (folderLast != null) {
            tvFolderLastPlayTitle.setText(folderLast.fileName);
            tvFolderLastPlayMeta.setText("Watched " + formatDurationShort(folderLast.positionMs)
                    + (folderLast.durationMs > 0 ? " / " + formatDurationShort(folderLast.durationMs) : ""));
        } else {
            tvFolderLastPlayTitle.setText("No video played in this folder yet");
            tvFolderLastPlayMeta.setText("Tap any video above to play");
        }
    }

    private String formatDurationShort(long ms) {
        long s = Math.max(0L, ms / 1000L);
        return String.format(Locale.US, "%02d:%02d", s / 60L, s % 60L);
    }

    private void resumeFromRecord(VaultDatabaseHelper.WatchProgressRecord rec) {
        if (rec == null) {
            Toast.makeText(this, "No saved playback position yet", Toast.LENGTH_SHORT).show();
            return;
        }
        List<VideoItem> targetList = new ArrayList<>();
        for (VideoItem v : allVideos) {
            if (v.folderPath.equals(rec.folderPath)) targetList.add(v);
        }
        if (targetList.isEmpty()) targetList.addAll(allVideos);
        int idx = 0;
        for (int i = 0; i < targetList.size(); i++) {
            if (targetList.get(i).filePath.equals(rec.filePath)) {
                idx = i;
                targetList.get(i).lastPositionMs = rec.positionMs;
                break;
            }
        }
        startReelsFromList(targetList, idx, rec.folderName, false);
    }

    private void openLastTenHistoryDialog() {
        List<VaultDatabaseHelper.WatchProgressRecord> list = dbHelper.getLastTenWatched();
        if (list.isEmpty()) {
            Toast.makeText(this, "No watch history recorded yet", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            VaultDatabaseHelper.WatchProgressRecord r = list.get(i);
            int pct = r.durationMs > 0 ? (int) Math.min(100L, (r.positionMs * 100L) / r.durationMs) : 0;
            labels[i] = (i + 1) + ". " + r.fileName + " (" + formatDurationShort(r.positionMs) + " • " + pct + "% • " + r.folderName + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle("Last 10 Watched Videos")
                .setItems(labels, (d, which) -> resumeFromRecord(list.get(which)))
                .show();
    }

    private void openBookmarksDialog() {
        List<VaultDatabaseHelper.BookmarkRecord> bms = dbHelper.getAllBookmarks();
        if (bms.isEmpty()) {
            Toast.makeText(this, "No bookmarks saved yet (tap BM while watching)", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[bms.size()];
        for (int i = 0; i < bms.size(); i++) {
            VaultDatabaseHelper.BookmarkRecord b = bms.get(i);
            labels[i] = b.fileName + " @ " + formatDurationShort(b.positionMs);
        }
        new AlertDialog.Builder(this)
                .setTitle("Saved Scene Bookmarks")
                .setItems(labels, (d, which) -> {
                    VaultDatabaseHelper.BookmarkRecord b = bms.get(which);
                    List<VideoItem> list = new ArrayList<>();
                    int targetIdx = 0;
                    for (VideoItem v : allVideos) {
                        if (v.filePath.equals(b.filePath)) {
                            v.lastPositionMs = b.positionMs;
                            targetIdx = list.size();
                            list.add(v);
                        }
                    }
                    if (!list.isEmpty()) {
                        startReelsFromList(list, targetIdx, "Bookmarks", false);
                    }
                })
                .show();
    }

    private void saveFramePng(Bitmap frame) {
        if (frame == null) {
            Toast.makeText(this, "Frame unavailable while paused", Toast.LENGTH_SHORT).show();
            return;
        }
        ioExecutor.execute(() -> {
            String name = "ReelFlow_Snap_" + System.currentTimeMillis() + ".png";
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ReelFlow");
            }
            Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            boolean saved = false;
            if (uri != null) {
                try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                    saved = frame.compress(Bitmap.CompressFormat.PNG, 100, os);
                } catch (Exception ignored) {}
            }
            boolean ok = saved;
            mainHandler.post(() -> Toast.makeText(this, ok ? "Saved snapshot to Pictures/ReelFlow" : "Snapshot failed", Toast.LENGTH_SHORT).show());
        });
    }

    private void activatePage(int pos) {
        if (activePlaylist.isEmpty()) return;
        int safePos = Math.max(0, Math.min(pos, activePlaylist.size() - 1));
        RecyclerView rv = (RecyclerView) viewPagerReels.getChildAt(0);
        if (rv != null) reelsAdapter.setActivePosition(safePos, rv);
        VideoItem curVideo = activePlaylist.get(safePos);
        dbHelper.saveWatchProgress(curVideo, curVideo.lastPositionMs);
        refreshLastPlayBars();
        updateTopPill(safePos);
    }

    private void updateTopPill(int pos) {
    }

    private void applyOrientationMode() {
        int m = config.getOrientationMode();
        if (m == AppConfig.ORIENTATION_PORTRAIT) {
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
        } else if (m == AppConfig.ORIENTATION_LANDSCAPE) {
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        } else {
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        }
    }

    private void applyImmersiveFullScreen(boolean fullScreen) {
        androidx.core.view.WindowInsetsControllerCompat ctrl =
                androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (ctrl != null) {
            if (fullScreen) {
                ctrl.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars());
                ctrl.setSystemBarsBehavior(androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            } else {
                ctrl.show(androidx.core.view.WindowInsetsCompat.Type.systemBars());
            }
        }
    }

    private void applyThemeAndWallpaper() {
        int bgColor = config.resolveBgColor();
        rootContainer.setBackgroundColor(bgColor);
        View drawerScroll = findViewById(R.id.navDrawerScroll);
        if (config.isGlassTheme()) {
            android.graphics.drawable.GradientDrawable drawerGlass = new android.graphics.drawable.GradientDrawable();
            drawerGlass.setColor(Color.argb(215, 11, 17, 30));
            drawerGlass.setStroke(2, Color.argb(95, 56, 189, 248));
            drawerScroll.setBackground(drawerGlass);
        } else {
            drawerScroll.setBackgroundColor(config.resolveCardColor());
        }
        tvFrontHeaderTitle.setTextColor(config.resolveTextColor());

        String wpUri = config.getWallpaperUri();
        if (wpUri != null && !wpUri.isEmpty()) {
            try {
                ivCustomWallpaper.setImageURI(Uri.parse(wpUri));
                ivCustomWallpaper.setVisibility(View.VISIBLE);
                int alpha = (int) ((config.getWallpaperDim() / 100.0) * 255);
                wallpaperDimLayer.setBackgroundColor(Color.argb(alpha, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor)));
                wallpaperDimLayer.setVisibility(View.VISIBLE);
            } catch (Exception e) {
                ivCustomWallpaper.setVisibility(View.GONE);
                wallpaperDimLayer.setVisibility(View.GONE);
            }
        } else {
            ivCustomWallpaper.setVisibility(View.GONE);
            wallpaperDimLayer.setVisibility(View.GONE);
        }
        if (frontFolderAdapter != null) frontFolderAdapter.notifyDataSetChanged();
    }

    private void requestStoragePermissions() {
        String readPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? Manifest.permission.READ_MEDIA_VIDEO
                : Manifest.permission.READ_EXTERNAL_STORAGE;

        if (ContextCompat.checkSelfPermission(this, readPerm) != PackageManager.PERMISSION_GRANTED) {
            emptyView.setVisibility(View.VISIBLE);
            readPermLauncher.launch(readPerm);
        } else {
            checkFullStorageAndLoad();
        }
    }

    private void checkFullStorageAndLoad() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            new AlertDialog.Builder(this)
                    .setTitle("Enable Real Move & Delete on Phone")
                    .setMessage("Grant 'All files access' so Move and Delete actually move/delete real files in your phone storage.")
                    .setPositiveButton("Allow", (d, w) -> {
                        try {
                            Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                            i.setData(Uri.parse("package:" + getPackageName()));
                            startActivity(i);
                        } catch (Exception e) {
                            startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                        }
                    })
                    .setNegativeButton("Continue", (d, w) -> scanAllVideosFast())
                    .show();
        } else {
            scanAllVideosFast();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (allVideos.isEmpty()) {
            String readPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ? Manifest.permission.READ_MEDIA_VIDEO
                    : Manifest.permission.READ_EXTERNAL_STORAGE;
            if (ContextCompat.checkSelfPermission(this, readPerm) == PackageManager.PERMISSION_GRANTED) {
                scanAllVideosFast();
            }
        } else if (playerScreen.getVisibility() == View.VISIBLE) {
            reelsAdapter.resumeCurrent();
        }
    }

    @Override
    protected void onPause() {
        boolean inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode();
        if (!isAudioOnlyMode && !inPip && reelsAdapter != null) {
            reelsAdapter.pauseCurrent();
        }
        super.onPause();
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        if (isInPictureInPictureMode) {
        } else if (playerScreen.getVisibility() == View.VISIBLE) {
        }
    }

    private void scanAllVideosFast() {
        emptyView.setVisibility(View.GONE);
        loadingOverlay.setVisibility(View.VISIBLE);
        tvLoadingText.setText("Scanning folders...");

        ioExecutor.execute(() -> {
            MediaStoreScanner.ScanResult res = MediaStoreScanner.scanAll(
                    getContentResolver(), config.isShowHidden(), config.getFolderSortMode());
            mainHandler.post(() -> {
                allVideos.clear();
                allVideos.addAll(res.videos);
                allFolders.clear();
                allFolders.addAll(res.folders);
                loadingOverlay.setVisibility(View.GONE);
                updateHeaderChips();
                filterDisplayedFolders(etFrontSearch.getText().toString());
            });
        });
    }

    private void updateHeaderChips() {
        chipAllVideos.setText("All Videos (" + allVideos.size() + ")");
        chipFavorites.setText("Favorites (" + dbHelper.getFavoritePaths().size() + ")");
    }

    private void filterDisplayedFolders(String query) {
        String q = query == null ? "" : query.toLowerCase(Locale.US).trim();
        displayedFolders.clear();
        for (FolderItem f : allFolders) {
            if (q.isEmpty() || f.name.toLowerCase(Locale.US).contains(q) || f.path.toLowerCase(Locale.US).contains(q)) {
                displayedFolders.add(f);
            }
        }
        frontFolderAdapter.notifyDataSetChanged();
    }

    @OptIn(markerClass = UnstableApi.class)
    private void showMediaInfoDialog(VideoItem video, ExoPlayer player) {
        StringBuilder sb = new StringBuilder();
        sb.append("App: ReelFlow Studio v7.0.0\n");
        sb.append("File: ").append(video.name).append("\n");
        sb.append("Folder: ").append(video.folderName).append("\n");
        sb.append("Path: ").append(video.filePath).append("\n");
        sb.append("Size: ").append(formatBytes(video.sizeBytes)).append("\n");
        if (player != null && player.getVideoFormat() != null) {
            Format vf = player.getVideoFormat();
            sb.append("Resolution: ").append(vf.width).append(" x ").append(vf.height).append("\n");
            sb.append("Codec: ").append(vf.sampleMimeType).append("\n");
        }
        new AlertDialog.Builder(this)
                .setTitle("Video Properties")
                .setMessage(sb.toString())
                .setPositiveButton("OK", null)
                .show();
    }

    private String formatBytes(long bytes) {
        double gb = bytes / (1024.0 * 1024.0 * 1024.0);
        if (gb >= 1.0) return String.format(Locale.US, "%.1f GB", gb);
        double mb = bytes / (1024.0 * 1024.0);
        return String.format(Locale.US, "%.0f MB", Math.max(1.0, mb));
    }

    class FrontFolderAdapter extends RecyclerView.Adapter<FrontFolderAdapter.MxFolderVH> {

        @NonNull
        @Override
        public MxFolderVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_mx_folder, parent, false);
            return new MxFolderVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull MxFolderVH h, int position) {
            FolderItem item = displayedFolders.get(position);
            if (config.isGlassTheme()) {
                h.itemView.setBackgroundResource(R.drawable.bg_glass_bar);
                h.itemView.setPadding(24, 20, 20, 20);
            } else {
                h.itemView.setBackground(null);
                h.itemView.setPadding(0, 20, 0, 20);
            }
            h.name.setText(item.name);
            h.name.setTextColor(config.resolveTextColor());

            h.count.setText(item.count == 1 ? "1 media file" : item.count + " media files");
            h.count.setTextColor(config.resolveMutedTextColor());

            h.badge.setText(item.count > 99 ? "99+" : String.valueOf(item.count));

            if (config.isShowFolderSize()) {
                h.size.setVisibility(View.VISIBLE);
                h.size.setText(formatBytes(item.totalBytes));
            } else {
                h.size.setVisibility(View.GONE);
            }

            if (config.isShowFolderPath()) {
                h.path.setVisibility(View.VISIBLE);
                h.path.setText(item.path);
            } else {
                h.path.setVisibility(View.GONE);
            }

            boolean pinned = dbHelper.isFolderPinned(item.path);
            h.btnPin.setAlpha(pinned ? 1.0f : 0.30f);

            // Open folder video list first so user can pick which video to play
            h.itemView.setOnClickListener(v -> openFolderVideosScreen(item.path, item.name));

            h.btnPin.setOnClickListener(v -> {
                dbHelper.togglePinFolder(item.path, item.name);
                boolean nowPinned = dbHelper.isFolderPinned(item.path);
                h.btnPin.setAlpha(nowPinned ? 1.0f : 0.30f);
                Toast.makeText(MainActivity.this, nowPinned ? "Pinned to Quick-Move Strip" : "Unpinned", Toast.LENGTH_SHORT).show();
            });
        }

        @Override
        public int getItemCount() {
            return displayedFolders.size();
        }

        class MxFolderVH extends RecyclerView.ViewHolder {
            final TextView name, count, size, path, badge;
            final ImageButton btnPin;

            MxFolderVH(@NonNull View v) {
                super(v);
                name = v.findViewById(R.id.tvMxFolderName);
                count = v.findViewById(R.id.tvMxFolderCount);
                size = v.findViewById(R.id.tvMxFolderSize);
                path = v.findViewById(R.id.tvMxFolderPath);
                badge = v.findViewById(R.id.tvFolderBadge);
                btnPin = v.findViewById(R.id.btnPinMxFolder);
            }
        }
    }

    class FolderVideosAdapter extends RecyclerView.Adapter<FolderVideosAdapter.VideoRowVH> {

        @NonNull
        @Override
        public VideoRowVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_folder_video, parent, false);
            return new VideoRowVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VideoRowVH h, int position) {
            VideoItem item = currentFolderVideos.get(position);
            h.title.setText(item.name);
            long sec = Math.max(0L, item.durationMs / 1000L);
            String durStr = String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60);
            h.meta.setText(String.format(Locale.US, "%s • %.1f MB", durStr, item.sizeBytes / (1024.0 * 1024.0)));

            h.thumb.setImageBitmap(null);
            ioExecutor.execute(() -> {
                try {
                    MediaMetadataRetriever mmr = new MediaMetadataRetriever();
                    mmr.setDataSource(item.filePath);
                    Bitmap b = mmr.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    mmr.release();
                    if (b != null) {
                        mainHandler.post(() -> h.thumb.setImageBitmap(b));
                    }
                } catch (Exception ignored) {}
            });

            h.itemView.setOnClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p >= 0 && p < currentFolderVideos.size()) {
                    startReelsFromList(currentFolderVideos, p, currentFolderTitle, false);
                }
            });

            h.btnMenu.setOnClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p >= 0 && p < currentFolderVideos.size()) {
                    openVideo3DotMenu(currentFolderVideos.get(p), p, null, null, false);
                }
            });
        }

        @Override
        public int getItemCount() {
            return currentFolderVideos.size();
        }

        class VideoRowVH extends RecyclerView.ViewHolder {
            final ImageView thumb;
            final TextView title, meta;
            final ImageButton btnMenu;

            VideoRowVH(@NonNull View v) {
                super(v);
                thumb = v.findViewById(R.id.ivVideoThumb);
                title = v.findViewById(R.id.tvItemVideoTitle);
                meta = v.findViewById(R.id.tvItemVideoMeta);
                btnMenu = v.findViewById(R.id.btnVideoRowMenu);
            }
        }
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacks(ecoHudDimRunnable);
        if (sleepTimer != null) sleepTimer.cancel();
        if (reelsAdapter != null) reelsAdapter.pauseCurrent();
        ioExecutor.shutdownNow();
        super.onDestroy();
    }
}
