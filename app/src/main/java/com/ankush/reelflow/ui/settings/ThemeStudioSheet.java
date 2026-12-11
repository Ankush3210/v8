package com.ankush.reelflow.ui.settings;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.ankush.reelflow.theme.AppConfig;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

public class ThemeStudioSheet {

    public interface ThemeChangedCallback {
        void onThemeUpdated();
        void onRequestWallpaperPick();
    }

    public static void show(Context context, AppConfig config, ThemeChangedCallback callback) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        ScrollView scroll = new ScrollView(context);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(44, 38, 44, 48);

        GradientDrawable solidCard = new GradientDrawable();
        solidCard.setColor(config.isGlassTheme() ? Color.argb(215, 11, 17, 30) : Color.rgb(14, 18, 26));
        solidCard.setCornerRadii(new float[]{48f, 48f, 48f, 48f, 0f, 0f, 0f, 0f});
        if (config.isGlassTheme()) {
            solidCard.setStroke(2, Color.argb(110, 56, 189, 248));
        }
        root.setBackground(solidCard);

        TextView title = new TextView(context);
        title.setText("Themes & Glass Studio");
        title.setTextSize(18f);
        title.setTextColor(Color.WHITE);
        title.getPaint().setFakeBoldText(true);
        root.addView(title);

        String[] names = {
                "1. Dark AMOLED (Pure Black)",
                "2. Deep Blue Night",
                "3. Custom Hex / RGB Color",
                "4. Glass Effect Theme (Frosted Translucent)"
        };

        for (int i = 0; i < names.length; i++) {
            final int id = i;
            MaterialButton btn = new MaterialButton(context);
            btn.setText(names[i] + (config.getThemeId() == id ? "  ✓" : ""));
            btn.setTextColor(Color.WHITE);
            btn.setBackgroundColor(id == AppConfig.THEME_GLASS ? Color.argb(200, 14, 116, 144)
                    : (id == 1 ? Color.rgb(29, 78, 216) : Color.rgb(30, 41, 59)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = 14;
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> {
                if (id == AppConfig.THEME_CUSTOM) {
                    dialog.dismiss();
                    showHexAndRgbPicker(context, config, callback);
                } else {
                    config.setThemeId(id);
                    callback.onThemeUpdated();
                    dialog.dismiss();
                }
            });
            root.addView(btn);
        }

        MaterialButton btnWp = new MaterialButton(context);
        btnWp.setText("Select Custom Wallpaper");
        btnWp.setTextColor(Color.WHITE);
        btnWp.setBackgroundColor(Color.rgb(51, 65, 85));
        LinearLayout.LayoutParams wpLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wpLp.topMargin = 18;
        btnWp.setLayoutParams(wpLp);
        btnWp.setOnClickListener(v -> {
            dialog.dismiss();
            callback.onRequestWallpaperPick();
        });
        root.addView(btnWp);

        if (!config.getWallpaperUri().isEmpty()) {
            TextView tvDim = new TextView(context);
            tvDim.setText("Wallpaper Dimming: " + config.getWallpaperDim() + "%");
            tvDim.setTextColor(Color.WHITE);
            tvDim.setPadding(0, 18, 0, 4);
            root.addView(tvDim);

            SeekBar sb = new SeekBar(context);
            sb.setMax(95);
            sb.setProgress(config.getWallpaperDim());
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    config.setWallpaperDim(progress);
                    tvDim.setText("Wallpaper Dimming: " + progress + "%");
                    callback.onThemeUpdated();
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });
            root.addView(sb);

            MaterialButton btnClear = new MaterialButton(context);
            btnClear.setText("Remove Wallpaper");
            btnClear.setTextColor(Color.WHITE);
            btnClear.setBackgroundColor(Color.rgb(153, 27, 27));
            btnClear.setOnClickListener(v -> {
                config.setWallpaperUri("");
                callback.onThemeUpdated();
                dialog.dismiss();
            });
            root.addView(btnClear);
        }

        scroll.addView(root);
        dialog.setContentView(scroll);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        dialog.show();
    }

    /**
     * Explicit full-opacity Hex input + RGB sliders so a black/empty box never occurs.
     */
    private static void showHexAndRgbPicker(Context context, AppConfig config, ThemeChangedCallback callback) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 28, 48, 20);
        box.setBackgroundColor(Color.rgb(15, 23, 42));

        int init = config.getCustomBgColor();
        int rInit = Color.red(init);
        int gInit = Color.green(init);
        int bInit = Color.blue(init);

        View preview = new View(context);
        preview.setMinimumHeight(90);
        preview.setBackgroundColor(Color.rgb(rInit, gInit, bInit));
        box.addView(preview);

        EditText etHex = new EditText(context);
        etHex.setText(String.format("#%02X%02X%02X", rInit, gInit, bInit));
        etHex.setHint("#0A192F");
        etHex.setTextColor(Color.WHITE);
        etHex.setHintTextColor(Color.GRAY);
        box.addView(etHex);

        SeekBar r = new SeekBar(context); r.setMax(255); r.setProgress(rInit);
        SeekBar g = new SeekBar(context); g.setMax(255); g.setProgress(gInit);
        SeekBar b = new SeekBar(context); b.setMax(255); b.setProgress(bInit);

        SeekBar.OnSeekBarChangeListener l = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int c = Color.rgb(r.getProgress(), g.getProgress(), b.getProgress());
                preview.setBackgroundColor(c);
                etHex.setText(String.format("#%02X%02X%02X", r.getProgress(), g.getProgress(), b.getProgress()));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        };
        r.setOnSeekBarChangeListener(l);
        g.setOnSeekBarChangeListener(l);
        b.setOnSeekBarChangeListener(l);

        TextView tr = new TextView(context); tr.setText("Red"); tr.setTextColor(Color.WHITE); box.addView(tr); box.addView(r);
        TextView tg = new TextView(context); tg.setText("Green"); tg.setTextColor(Color.WHITE); box.addView(tg); box.addView(g);
        TextView tb = new TextView(context); tb.setText("Blue"); tb.setTextColor(Color.WHITE); box.addView(tb); box.addView(b);

        new AlertDialog.Builder(context)
                .setTitle("Enter Hex Code or Slide RGB")
                .setView(box)
                .setPositiveButton("Apply Solid Color", (d, w) -> {
                    String hexStr = etHex.getText().toString().trim();
                    int chosenColor;
                    try {
                        if (!hexStr.startsWith("#")) hexStr = "#" + hexStr;
                        int parsed = Color.parseColor(hexStr);
                        chosenColor = Color.rgb(Color.red(parsed), Color.green(parsed), Color.blue(parsed));
                    } catch (Exception e) {
                        chosenColor = Color.rgb(r.getProgress(), g.getProgress(), b.getProgress());
                    }
                    config.setCustomBgColor(chosenColor);
                    config.setThemeId(AppConfig.THEME_CUSTOM);
                    callback.onThemeUpdated();
                    Toast.makeText(context, "Solid theme applied", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
