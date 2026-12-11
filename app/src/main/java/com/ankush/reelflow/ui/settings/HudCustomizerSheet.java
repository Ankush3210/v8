package com.ankush.reelflow.ui.settings;

import android.content.Context;
import android.graphics.Color;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ankush.reelflow.theme.AppConfig;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

public class HudCustomizerSheet {

    public interface LayoutSettingsCallback {
        void onFolderLayoutOrFieldsChanged();
        void onFolderSortChanged();
    }

    public interface VideoOverlayCallback {
        void onVideoOverlayControlsChanged();
    }

    public static void showFolderLayoutDialog(Context context, AppConfig config, LayoutSettingsCallback callback) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        ScrollView scroll = new ScrollView(context);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(44, 36, 44, 48);
        if (config.isGlassTheme()) {
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setColor(Color.argb(215, 11, 17, 30));
            gd.setCornerRadii(new float[]{48f, 48f, 48f, 48f, 0f, 0f, 0f, 0f});
            gd.setStroke(2, Color.argb(110, 56, 189, 248));
            root.setBackground(gd);
        } else {
            root.setBackgroundColor(config.resolveCardColor());
        }

        int txt = config.resolveTextColor();
        TextView hLayout = new TextView(context);
        hLayout.setText("Folder Layout");
        hLayout.setTextSize(17f);
        hLayout.setTextColor(txt);
        hLayout.getPaint().setFakeBoldText(true);
        root.addView(hLayout);

        MaterialButton btnList = new MaterialButton(context);
        btnList.setText("List View" + (!config.isGridLayout() ? "  ✓" : ""));
        btnList.setOnClickListener(v -> {
            config.setGridLayout(false);
            dialog.dismiss();
            callback.onFolderLayoutOrFieldsChanged();
        });
        root.addView(btnList);

        MaterialButton btnGrid = new MaterialButton(context);
        btnGrid.setText("Grid View (2 Columns)" + (config.isGridLayout() ? "  ✓" : ""));
        btnGrid.setOnClickListener(v -> {
            config.setGridLayout(true);
            dialog.dismiss();
            callback.onFolderLayoutOrFieldsChanged();
        });
        root.addView(btnGrid);

        TextView hSort = new TextView(context);
        hSort.setText("Sort Folders By");
        hSort.setTextSize(17f);
        hSort.setTextColor(txt);
        hSort.setPadding(0, 22, 0, 8);
        hSort.getPaint().setFakeBoldText(true);
        root.addView(hSort);

        String[] sorts = {"Title (A to Z)", "Newest Date First", "Largest Folder Size", "Most Videos Count"};
        for (int i = 0; i < sorts.length; i++) {
            final int mode = i;
            MaterialButton b = new MaterialButton(context);
            b.setText(sorts[i] + (config.getFolderSortMode() == mode ? "  ✓" : ""));
            b.setOnClickListener(v -> {
                config.setFolderSortMode(mode);
                dialog.dismiss();
                callback.onFolderSortChanged();
            });
            root.addView(b);
        }

        TextView hFields = new TextView(context);
        hFields.setText("Fields & Advanced");
        hFields.setTextSize(17f);
        hFields.setTextColor(txt);
        hFields.setPadding(0, 22, 0, 8);
        hFields.getPaint().setFakeBoldText(true);
        root.addView(hFields);

        CheckBox cbSize = new CheckBox(context);
        cbSize.setText("Show Folder Size Badge (GB / MB)");
        cbSize.setTextColor(txt);
        cbSize.setChecked(config.isShowFolderSize());
        cbSize.setOnCheckedChangeListener((btn, checked) -> {
            config.setShowFolderSize(checked);
            callback.onFolderLayoutOrFieldsChanged();
        });
        root.addView(cbSize);

        CheckBox cbPath = new CheckBox(context);
        cbPath.setText("Show Full Storage Path");
        cbPath.setTextColor(txt);
        cbPath.setChecked(config.isShowFolderPath());
        cbPath.setOnCheckedChangeListener((btn, checked) -> {
            config.setShowFolderPath(checked);
            callback.onFolderLayoutOrFieldsChanged();
        });
        root.addView(cbPath);

        CheckBox cbHidden = new CheckBox(context);
        cbHidden.setText("Show Hidden Files and Folders (.folders)");
        cbHidden.setTextColor(txt);
        cbHidden.setChecked(config.isShowHidden());
        cbHidden.setOnCheckedChangeListener((btn, checked) -> {
            config.setShowHidden(checked);
            dialog.dismiss();
            callback.onFolderSortChanged();
        });
        root.addView(cbHidden);

        scroll.addView(root);
        dialog.setContentView(scroll);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        dialog.show();
    }

    public static void showVideoOverlayControlsSheet(Context context, AppConfig config, VideoOverlayCallback callback) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        ScrollView scroll = new ScrollView(context);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(44, 36, 44, 48);
        if (config.isGlassTheme()) {
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setColor(Color.argb(215, 11, 17, 30));
            gd.setCornerRadii(new float[]{48f, 48f, 48f, 48f, 0f, 0f, 0f, 0f});
            gd.setStroke(2, Color.argb(110, 56, 189, 248));
            root.setBackground(gd);
        } else {
            root.setBackgroundColor(config.resolveCardColor());
        }

        int txt = config.resolveTextColor();
        TextView title = new TextView(context);
        title.setText("Video Controls & Remove Bars");
        title.setTextSize(18f);
        title.setTextColor(txt);
        title.getPaint().setFakeBoldText(true);
        root.addView(title);

        CheckBox cbEcoDim = new CheckBox(context);
        cbEcoDim.setText("Eco Auto-Dim Glass Bars After 3.5s");
        cbEcoDim.setTextColor(txt);
        cbEcoDim.setChecked(config.isAutoDimHud());
        cbEcoDim.setOnCheckedChangeListener((btn, checked) -> {
            config.setAutoDimHud(checked);
            callback.onVideoOverlayControlsChanged();
        });
        root.addView(cbEcoDim);

        String[][] toggles = {
                {"playback_nav_bar", "Show Bottom Video Time & Next/Seek Bar", "true"},
                {"horizontal_dock", "Show Horizontal Action Bar", "true"},
                {"edge_gestures", "Invisible Left/Right Edge Swipe (Brightness/Vol)", "true"},
                {"snap", "Direct Screenshot (Snap) Button", "true"},
                {"move", "1-Click Move Button", "true"},
                {"ab_loop", "A-B Segment Loop Button", "true"},
                {"bookmark", "Scene Bookmark Button", "true"},
                {"lock_btn", "Touch Lock Button", "true"},
                {"delete", "1-Click Delete Button", "true"},
                {"quick_pins", "1-Tap Quick-Move Pinned Folders Strip", "true"},
                {"favorite", "Favorite Star Button", "true"},
                {"loop", "Loop / Auto-Next Toggle", "true"},
                {"speed", "Playback Speed Button (0.5x - 3.0x)", "true"},
                {"decoder", "Eco Decoder Badge (HW / HW+ / SW)", "true"},
                {"aspect", "Fit / Fill / Stretch Button", "true"},
                {"more", "More Tools Button", "true"},
                {"info_overlay", "Show File Name & Size Text", "true"}
        };

        for (String[] item : toggles) {
            final String key = item[0];
            final String label = item[1];
            final boolean def = Boolean.parseBoolean(item[2]);

            CheckBox cb = new CheckBox(context);
            cb.setText(label);
            cb.setTextColor(txt);
            cb.setChecked(config.isFeatureEnabled(key, def));
            cb.setOnCheckedChangeListener((btn, checked) -> {
                config.setFeatureEnabled(key, checked);
                callback.onVideoOverlayControlsChanged();
            });
            root.addView(cb);
        }

        scroll.addView(root);
        dialog.setContentView(scroll);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        dialog.show();
    }
}
