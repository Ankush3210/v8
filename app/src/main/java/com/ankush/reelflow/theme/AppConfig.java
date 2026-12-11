package com.ankush.reelflow.theme;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

public class AppConfig {

    public static final int THEME_AMOLED = 0;
    public static final int THEME_BLUE_NIGHT = 1;
    public static final int THEME_CUSTOM = 2;
    public static final int THEME_GLASS = 3;

    public static final int DECODER_HW = 0;
    public static final int DECODER_HW_PLUS = 1;
    public static final int DECODER_SW = 2;

    public static final int SORT_TITLE_ASC = 0;
    public static final int SORT_DATE_DESC = 1;
    public static final int SORT_SIZE_DESC = 2;
    public static final int SORT_COUNT_DESC = 3;

    public static final int ORIENTATION_AUTO = 0;
    public static final int ORIENTATION_PORTRAIT = 1;
    public static final int ORIENTATION_LANDSCAPE = 2;

    public static final int AUDIO_PRESET_BALANCED = 0;
    public static final int AUDIO_PRESET_VOICE_CLARITY = 1;
    public static final int AUDIO_PRESET_BASS_BOOST = 2;
    public static final int AUDIO_PRESET_CINEMA = 3;

    private final SharedPreferences prefs;

    public AppConfig(Context context) {
        prefs = context.getSharedPreferences("reelflow_v7_prefs", Context.MODE_PRIVATE);
    }

    public int getThemeId() { return prefs.getInt("theme_id", THEME_GLASS); }
    public boolean isGlassTheme() { return getThemeId() == THEME_GLASS; }
    public void setThemeId(int id) { prefs.edit().putInt("theme_id", id).apply(); }

    public int getCustomBgColor() { return prefs.getInt("custom_bg", Color.rgb(10, 25, 47)); }
    public void setCustomBgColor(int color) { prefs.edit().putInt("custom_bg", color).apply(); }

    public String getWallpaperUri() { return prefs.getString("wallpaper_uri", ""); }
    public void setWallpaperUri(String uri) { prefs.edit().putString("wallpaper_uri", uri).apply(); }

    public int getWallpaperDim() { return prefs.getInt("wallpaper_dim", 75); }
    public void setWallpaperDim(int dim) { prefs.edit().putInt("wallpaper_dim", dim).apply(); }

    public int getDecoderMode() { return prefs.getInt("decoder_mode", DECODER_HW); }
    public void setDecoderMode(int mode) { prefs.edit().putInt("decoder_mode", mode).apply(); }

    public int getOrientationMode() { return prefs.getInt("orientation_mode", ORIENTATION_AUTO); }
    public void setOrientationMode(int mode) { prefs.edit().putInt("orientation_mode", mode).apply(); }

    // Audio Track Selection & Sound Processing (Bass, Voice Dialogue Clarity, Stable Audio)
    public int getPreferredAudioTrackIndex() { return prefs.getInt("audio_track_idx", 0); }
    public void setPreferredAudioTrackIndex(int idx) { prefs.edit().putInt("audio_track_idx", idx).apply(); }

    public int getAudioPreset() { return prefs.getInt("audio_preset", AUDIO_PRESET_BALANCED); }
    public void setAudioPreset(int preset) { prefs.edit().putInt("audio_preset", preset).apply(); }

    public int getBassBoostStrength() { return prefs.getInt("bass_strength", 250); }
    public void setBassBoostStrength(int mb) { prefs.edit().putInt("bass_strength", mb).apply(); }

    public boolean isVoiceDialogueBoost() { return prefs.getBoolean("voice_boost", false); }
    public void setVoiceDialogueBoost(boolean on) { prefs.edit().putBoolean("voice_boost", on).apply(); }

    public boolean isStableAudioVolume() { return prefs.getBoolean("stable_audio", true); }
    public void setStableAudioVolume(boolean on) { prefs.edit().putBoolean("stable_audio", on).apply(); }

    // Subtitle Customization (SRT file URI, font size, text color, time sync offset ms)
    public String getSubtitleUri() { return prefs.getString("sub_uri", ""); }
    public void setSubtitleUri(String uri) { prefs.edit().putString("sub_uri", uri).apply(); }

    public boolean isSubtitlesEnabled() { return prefs.getBoolean("sub_enabled", true); }
    public void setSubtitlesEnabled(boolean on) { prefs.edit().putBoolean("sub_enabled", on).apply(); }

    public float getSubtitleFontSize() { return prefs.getFloat("sub_font_size", 16f); }
    public void setSubtitleFontSize(float sp) { prefs.edit().putFloat("sub_font_size", sp).apply(); }

    public int getSubtitleTextColor() { return prefs.getInt("sub_text_color", Color.WHITE); }
    public void setSubtitleTextColor(int c) { prefs.edit().putInt("sub_text_color", c).apply(); }

    public long getSubtitleOffsetMs() { return prefs.getLong("sub_offset_ms", 0L); }
    public void setSubtitleOffsetMs(long ms) { prefs.edit().putLong("sub_offset_ms", ms).apply(); }

    public float getSubPosX() { return prefs.getFloat("sub_pos_x", 0f); }
    public float getSubPosY() { return prefs.getFloat("sub_pos_y", 0f); }
    public void setSubPos(float x, float y) { prefs.edit().putFloat("sub_pos_x", x).putFloat("sub_pos_y", y).apply(); }

    // Folder & HUD settings
    public int getFolderSortMode() { return prefs.getInt("folder_sort", SORT_TITLE_ASC); }
    public void setFolderSortMode(int mode) { prefs.edit().putInt("folder_sort", mode).apply(); }

    public boolean isGridLayout() { return prefs.getBoolean("folder_grid", false); }
    public void setGridLayout(boolean grid) { prefs.edit().putBoolean("folder_grid", grid).apply(); }

    public boolean isShowHidden() { return prefs.getBoolean("show_hidden", true); }
    public void setShowHidden(boolean show) { prefs.edit().putBoolean("show_hidden", show).apply(); }

    public boolean isShowFolderSize() { return prefs.getBoolean("field_size", true); }
    public void setShowFolderSize(boolean show) { prefs.edit().putBoolean("field_size", show).apply(); }

    public boolean isShowFolderPath() { return prefs.getBoolean("field_path", false); }
    public void setShowFolderPath(boolean show) { prefs.edit().putBoolean("field_path", show).apply(); }

    public boolean isLoopSingle() { return prefs.getBoolean("loop_single", true); }
    public void setLoopSingle(boolean loop) { prefs.edit().putBoolean("loop_single", loop).apply(); }

    public boolean isAutoDimHud() { return prefs.getBoolean("auto_dim_hud", true); }
    public void setAutoDimHud(boolean dim) { prefs.edit().putBoolean("auto_dim_hud", dim).apply(); }

    public boolean isFeatureEnabled(String key, boolean defVal) {
        return prefs.getBoolean("hud_" + key, defVal);
    }

    public void setFeatureEnabled(String key, boolean enabled) {
        prefs.edit().putBoolean("hud_" + key, enabled).apply();
    }

    public int resolveBgColor() {
        switch (getThemeId()) {
            case THEME_GLASS: return Color.rgb(6, 12, 24);
            case THEME_BLUE_NIGHT: return Color.rgb(7, 23, 46);
            case THEME_CUSTOM: {
                int c = getCustomBgColor();
                return Color.rgb(Color.red(c), Color.green(c), Color.blue(c));
            }
            case THEME_AMOLED:
            default: return Color.rgb(0, 0, 0);
        }
    }

    public int resolveCardColor() {
        switch (getThemeId()) {
            case THEME_GLASS: return Color.argb(215, 11, 17, 30);
            case THEME_BLUE_NIGHT: return Color.rgb(12, 34, 66);
            case THEME_CUSTOM: {
                int c = getCustomBgColor();
                return Color.rgb(Color.red(c), Color.green(c), Color.blue(c));
            }
            case THEME_AMOLED:
            default: return Color.rgb(11, 13, 18);
        }
    }

    public int resolveTextColor() {
        return Color.WHITE;
    }

    public int resolveMutedTextColor() {
        return Color.rgb(148, 163, 184);
    }
}
