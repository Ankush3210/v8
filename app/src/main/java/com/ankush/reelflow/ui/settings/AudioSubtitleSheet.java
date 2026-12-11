package com.ankush.reelflow.ui.settings;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.OptIn;
import androidx.appcompat.app.AlertDialog;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.Tracks;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;

import com.ankush.reelflow.theme.AppConfig;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

public class AudioSubtitleSheet {

    public interface AudioSubCallbacks {
        void onAudioSettingsChanged();
        void onSelectAudioTrack(int trackIndex);
        void onPickSubtitleFile();
        void onSubtitleSettingsChanged();
    }

    @OptIn(markerClass = UnstableApi.class)
    public static void showAudioStudio(Context context, AppConfig config, ExoPlayer player, AudioSubCallbacks cb) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        ScrollView scroll = new ScrollView(context);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(44, 36, 44, 48);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(215, 11, 17, 30));
        bg.setCornerRadii(new float[]{48f, 48f, 48f, 48f, 0f, 0f, 0f, 0f});
        bg.setStroke(2, Color.argb(110, 56, 189, 248));
        root.setBackground(bg);

        TextView title = new TextView(context);
        title.setText("Audio Tracks, Bass, Voice & Stable Volume");
        title.setTextSize(17f);
        title.setTextColor(Color.WHITE);
        title.getPaint().setFakeBoldText(true);
        root.addView(title);

        // 1. Multi-Audio Track Picker (for K-Dramas / MKV / MP4 with multiple languages)
        TextView hTracks = new TextView(context);
        hTracks.setText("Audio Language Track");
        hTracks.setTextColor(Color.parseColor("#38BDF8"));
        hTracks.setPadding(0, 18, 0, 6);
        hTracks.getPaint().setFakeBoldText(true);
        root.addView(hTracks);

        List<String> trackLabels = new ArrayList<>();
        if (player != null) {
            Tracks tracks = player.getCurrentTracks();
            int idx = 0;
            for (Tracks.Group grp : tracks.getGroups()) {
                if (grp.getType() == C.TRACK_TYPE_AUDIO && grp.length > 0) {
                    Format f = grp.getTrackFormat(0);
                    String lang = f.language != null ? f.language : "Track " + (idx + 1);
                    String lbl = (f.label != null ? f.label + " (" + lang + ")" : lang) + (grp.isSelected() ? "  ✓" : "");
                    trackLabels.add(lbl);
                    final int targetIdx = idx;
                    MaterialButton tb = new MaterialButton(context);
                    tb.setText("Audio: " + lbl);
                    tb.setOnClickListener(v -> {
                        cb.onSelectAudioTrack(targetIdx);
                        Toast.makeText(context, "Switched audio track", Toast.LENGTH_SHORT).show();
                    });
                    root.addView(tb);
                    idx++;
                }
            }
        }
        if (trackLabels.isEmpty()) {
            TextView noMulti = new TextView(context);
            noMulti.setText("Single audio stream in current file (or select track once playing).");
            noMulti.setTextColor(Color.parseColor("#94A3B8"));
            noMulti.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            root.addView(noMulti);
        }

        // 2. Presets (Dialogue Voice Clarity vs Bass/Music vs Balanced)
        TextView hPresets = new TextView(context);
        hPresets.setText("Sound & Equalizer Mode");
        hPresets.setTextColor(Color.parseColor("#34D399"));
        hPresets.setPadding(0, 18, 0, 6);
        hPresets.getPaint().setFakeBoldText(true);
        root.addView(hPresets);

        String[] presets = {
                "Balanced Studio",
                "Voice Clarity (Clear Dialogue Over Music)",
                "Bass Boost (Deep Beats & Music)",
                "Cinema Surround Boost"
        };
        for (int i = 0; i < presets.length; i++) {
            final int pId = i;
            MaterialButton pb = new MaterialButton(context);
            pb.setText(presets[i] + (config.getAudioPreset() == pId ? "  ✓" : ""));
            pb.setOnClickListener(v -> {
                config.setAudioPreset(pId);
                cb.onAudioSettingsChanged();
                dialog.dismiss();
                showAudioStudio(context, config, player, cb);
            });
            root.addView(pb);
        }

        // 3. Switches for Voice Boost & YouTube-Style Stable Audio
        CheckBox cbVoice = new CheckBox(context);
        cbVoice.setText("Refine Dialogue Voice (Boost Speech Over Loud Music)");
        cbVoice.setTextColor(Color.WHITE);
        cbVoice.setChecked(config.isVoiceDialogueBoost());
        cbVoice.setOnCheckedChangeListener((b, on) -> {
            config.setVoiceDialogueBoost(on);
            cb.onAudioSettingsChanged();
        });
        root.addView(cbVoice);

        CheckBox cbStable = new CheckBox(context);
        cbStable.setText("Stable Volume (Like YouTube — Prevents Loud Spikes)");
        cbStable.setTextColor(Color.WHITE);
        cbStable.setChecked(config.isStableAudioVolume());
        cbStable.setOnCheckedChangeListener((b, on) -> {
            config.setStableAudioVolume(on);
            cb.onAudioSettingsChanged();
        });
        root.addView(cbStable);

        // 4. Bass Slider
        TextView tvBass = new TextView(context);
        tvBass.setText("Bass Level: " + (config.getBassBoostStrength() / 10) + "%");
        tvBass.setTextColor(Color.WHITE);
        tvBass.setPadding(0, 12, 0, 4);
        root.addView(tvBass);

        SeekBar sbBass = new SeekBar(context);
        sbBass.setMax(1000);
        sbBass.setProgress(config.getBassBoostStrength());
        sbBass.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                config.setBassBoostStrength(progress);
                tvBass.setText("Bass Level: " + (progress / 10) + "%");
                cb.onAudioSettingsChanged();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        root.addView(sbBass);

        scroll.addView(root);
        dialog.setContentView(scroll);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        dialog.show();
    }

    public static void showSubtitleStudio(Context context, AppConfig config, AudioSubCallbacks cb) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        ScrollView scroll = new ScrollView(context);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(44, 36, 44, 48);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(215, 11, 17, 30));
        bg.setCornerRadii(new float[]{48f, 48f, 48f, 48f, 0f, 0f, 0f, 0f});
        bg.setStroke(2, Color.argb(110, 56, 189, 248));
        root.setBackground(bg);

        TextView title = new TextView(context);
        title.setText("Subtitles (.SRT), Font, Color & Sync");
        title.setTextSize(17f);
        title.setTextColor(Color.WHITE);
        title.getPaint().setFakeBoldText(true);
        root.addView(title);

        CheckBox cbSubOn = new CheckBox(context);
        cbSubOn.setText("Show Subtitles on Video (Drag Text Anywhere)");
        cbSubOn.setTextColor(Color.WHITE);
        cbSubOn.setChecked(config.isSubtitlesEnabled());
        cbSubOn.setOnCheckedChangeListener((b, on) -> {
            config.setSubtitlesEnabled(on);
            cb.onSubtitleSettingsChanged();
        });
        root.addView(cbSubOn);

        MaterialButton btnLoadSrt = new MaterialButton(context);
        btnLoadSrt.setText("Load External .SRT Subtitle File");
        btnLoadSrt.setOnClickListener(v -> {
            dialog.dismiss();
            cb.onPickSubtitleFile();
        });
        root.addView(btnLoadSrt);

        // Font Size Slider (12sp - 30sp)
        TextView tvFont = new TextView(context);
        tvFont.setText("Subtitle Font Size: " + Math.round(config.getSubtitleFontSize()) + "sp");
        tvFont.setTextColor(Color.WHITE);
        tvFont.setPadding(0, 14, 0, 4);
        root.addView(tvFont);

        SeekBar sbFont = new SeekBar(context);
        sbFont.setMax(18);
        sbFont.setProgress(Math.max(0, Math.round(config.getSubtitleFontSize()) - 12));
        sbFont.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float sp = 12f + progress;
                config.setSubtitleFontSize(sp);
                tvFont.setText("Subtitle Font Size: " + Math.round(sp) + "sp");
                cb.onSubtitleSettingsChanged();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        root.addView(sbFont);

        // Subtitle Color Choices
        String[] colorNames = {"White", "Yellow (#FACC15)", "Cyan (#38BDF8)", "Mint (#34D399)"};
        int[] colorVals = {Color.WHITE, Color.parseColor("#FACC15"), Color.parseColor("#38BDF8"), Color.parseColor("#34D399")};
        MaterialButton btnColor = new MaterialButton(context);
        btnColor.setText("Subtitle Font Color");
        btnColor.setOnClickListener(v -> new AlertDialog.Builder(context)
                .setTitle("Subtitle Text Color")
                .setItems(colorNames, (d, which) -> {
                    config.setSubtitleTextColor(colorVals[which]);
                    cb.onSubtitleSettingsChanged();
                })
                .show());
        root.addView(btnColor);

        // Time Sync Forward / Backward (-5.0s to +5.0s)
        TextView tvSync = new TextView(context);
        tvSync.setText("Subtitle Sync Offset: " + (config.getSubtitleOffsetMs() / 1000.0) + "s");
        tvSync.setTextColor(Color.parseColor("#FACC15"));
        tvSync.setPadding(0, 14, 0, 4);
        root.addView(tvSync);

        LinearLayout syncRow = new LinearLayout(context);
        syncRow.setOrientation(LinearLayout.HORIZONTAL);

        MaterialButton btnBack500 = new MaterialButton(context);
        btnBack500.setText("-0.5s Earlier");
        btnBack500.setOnClickListener(v -> {
            config.setSubtitleOffsetMs(config.getSubtitleOffsetMs() - 500L);
            tvSync.setText("Subtitle Sync Offset: " + (config.getSubtitleOffsetMs() / 1000.0) + "s");
            cb.onSubtitleSettingsChanged();
        });
        syncRow.addView(btnBack500);

        MaterialButton btnFwd500 = new MaterialButton(context);
        btnFwd500.setText("+0.5s Later");
        btnFwd500.setOnClickListener(v -> {
            config.setSubtitleOffsetMs(config.getSubtitleOffsetMs() + 500L);
            tvSync.setText("Subtitle Sync Offset: " + (config.getSubtitleOffsetMs() / 1000.0) + "s");
            cb.onSubtitleSettingsChanged();
        });
        syncRow.addView(btnFwd500);

        MaterialButton btnResetSync = new MaterialButton(context);
        btnResetSync.setText("0s");
        btnResetSync.setOnClickListener(v -> {
            config.setSubtitleOffsetMs(0L);
            tvSync.setText("Subtitle Sync Offset: 0.0s");
            cb.onSubtitleSettingsChanged();
        });
        syncRow.addView(btnResetSync);

        root.addView(syncRow);

        scroll.addView(root);
        dialog.setContentView(scroll);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        dialog.show();
    }
}
