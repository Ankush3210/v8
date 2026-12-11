package com.ankush.reelflow.ui.organizer;

import android.content.Context;
import android.os.Environment;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.ankush.reelflow.R;
import com.ankush.reelflow.data.FolderItem;
import com.ankush.reelflow.data.VaultDatabaseHelper;
import com.ankush.reelflow.theme.AppConfig;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class FolderPickerSheet {

    public interface FolderSelectListener {
        void onFolderChosen(FolderItem folder);
        void onPinsUpdated();
    }

    public static void show(Context context, String titleText, boolean allowNewFolder,
                            List<FolderItem> folders, AppConfig config,
                            VaultDatabaseHelper dbHelper, FolderSelectListener listener) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View view = LayoutInflater.from(context).inflate(R.layout.sheet_folder_picker, null);
        View sheetRoot = view.findViewById(R.id.sheetRoot);
        if (config.isGlassTheme()) {
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setColor(android.graphics.Color.argb(215, 11, 17, 30));
            gd.setCornerRadii(new float[]{48f, 48f, 48f, 48f, 0f, 0f, 0f, 0f});
            gd.setStroke(2, android.graphics.Color.argb(110, 56, 189, 248));
            sheetRoot.setBackground(gd);
        } else {
            sheetRoot.setBackgroundColor(config.resolveCardColor());
        }

        TextView title = view.findViewById(R.id.tvSheetTitle);
        title.setText(titleText);
        title.setTextColor(config.resolveTextColor());

        MaterialButton btnNewFolder = view.findViewById(R.id.btnNewFolder);
        btnNewFolder.setVisibility(allowNewFolder ? View.VISIBLE : View.GONE);

        EditText etSearch = view.findViewById(R.id.etSearchFolder);
        etSearch.setTextColor(config.resolveTextColor());
        etSearch.setHintTextColor(config.resolveMutedTextColor());

        RecyclerView rv = view.findViewById(R.id.rvFolders);
        rv.setLayoutManager(new LinearLayoutManager(context));

        List<FolderItem> filtered = new ArrayList<>(folders);

        RecyclerView.Adapter<FolderVH> adapter = new RecyclerView.Adapter<FolderVH>() {
            @NonNull
            @Override
            public FolderVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_folder, parent, false);
                return new FolderVH(row);
            }

            @Override
            public void onBindViewHolder(@NonNull FolderVH h, int position) {
                FolderItem item = filtered.get(position);
                h.name.setText(item.name);
                h.name.setTextColor(config.resolveTextColor());
                h.path.setText(item.path);
                h.path.setTextColor(config.resolveMutedTextColor());
                h.count.setText(String.valueOf(item.count));

                boolean pinned = dbHelper.isFolderPinned(item.path);
                h.btnPin.setAlpha(pinned ? 1.0f : 0.32f);

                h.itemView.setOnClickListener(v -> {
                    dialog.dismiss();
                    listener.onFolderChosen(item);
                });

                h.btnPin.setOnClickListener(v -> {
                    dbHelper.togglePinFolder(item.path, item.name);
                    boolean nowPinned = dbHelper.isFolderPinned(item.path);
                    h.btnPin.setAlpha(nowPinned ? 1.0f : 0.32f);
                    listener.onPinsUpdated();
                    Toast.makeText(context, nowPinned ? "Pinned to Quick-Move Bar" : "Unpinned", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public int getItemCount() {
                return filtered.size();
            }
        };
        rv.setAdapter(adapter);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String q = s.toString().toLowerCase(Locale.US).trim();
                filtered.clear();
                for (FolderItem f : folders) {
                    if (f.name.toLowerCase(Locale.US).contains(q) || f.path.toLowerCase(Locale.US).contains(q)) {
                        filtered.add(f);
                    }
                }
                adapter.notifyDataSetChanged();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        btnNewFolder.setOnClickListener(v -> {
            EditText input = new EditText(context);
            input.setHint("New folder name (e.g. BestReels)");
            new AlertDialog.Builder(context)
                    .setTitle("Create Folder & Move")
                    .setView(input)
                    .setPositiveButton("Create & Move", (d, w) -> {
                        String folderName = input.getText().toString().trim();
                        if (!folderName.isEmpty()) {
                            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), folderName);
                            dialog.dismiss();
                            listener.onFolderChosen(new FolderItem(folderName, dir.getAbsolutePath(), 0, 0, 0));
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });

        dialog.setContentView(view);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        dialog.show();
    }

    static class FolderVH extends RecyclerView.ViewHolder {
        final TextView name, path, count;
        final ImageButton btnPin;

        FolderVH(@NonNull View v) {
            super(v);
            name = v.findViewById(R.id.tvFolderName);
            path = v.findViewById(R.id.tvFolderPath);
            count = v.findViewById(R.id.tvFolderCount);
            btnPin = v.findViewById(R.id.btnPinFolder);
        }
    }
}
