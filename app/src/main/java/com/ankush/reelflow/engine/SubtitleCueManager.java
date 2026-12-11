package com.ankush.reelflow.engine;

import android.content.Context;
import android.net.Uri;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class SubtitleCueManager {

    public static class Cue {
        public final long startMs;
        public final long endMs;
        public final String text;

        public Cue(long startMs, long endMs, String text) {
            this.startMs = startMs;
            this.endMs = endMs;
            this.text = text;
        }
    }

    public static List<Cue> loadFromUri(Context context, String uriStr) {
        List<Cue> out = new ArrayList<>();
        if (uriStr == null || uriStr.isEmpty()) return out;
        try (InputStream is = context.getContentResolver().openInputStream(Uri.parse(uriStr));
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append("\n");
            }
            String[] blocks = sb.toString().replace("\r\n", "\n").split("\n\n+");
            for (String blk : blocks) {
                String[] lines = blk.split("\n");
                for (int i = 0; i < lines.length; i++) {
                    if (lines[i].contains("-->") && i + 1 < lines.length) {
                        String[] parts = lines[i].split("-->");
                        if (parts.length == 2) {
                            long st = parseTimeMs(parts[0].trim());
                            long en = parseTimeMs(parts[1].trim());
                            StringBuilder txt = new StringBuilder();
                            for (int j = i + 1; j < lines.length; j++) {
                                if (j > i + 1) txt.append("\n");
                                txt.append(lines[j].replaceAll("<[^>]*>", "").trim());
                            }
                            if (txt.length() > 0 && en > st) {
                                out.add(new Cue(st, en, txt.toString()));
                            }
                        }
                        break;
                    }
                }
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static long parseTimeMs(String raw) {
        try {
            String clean = raw.split(" ")[0].replace(',', '.');
            String[] hms = clean.split(":");
            if (hms.length == 3) {
                long h = Long.parseLong(hms[0].trim());
                long m = Long.parseLong(hms[1].trim());
                double s = Double.parseDouble(hms[2].trim());
                return (h * 3600_000L) + (m * 60_000L) + (long) (s * 1000.0);
            }
        } catch (Exception ignored) {}
        return 0L;
    }

    public static String findCueAt(List<Cue> cues, long positionMs, long offsetMs) {
        if (cues == null || cues.isEmpty()) return "";
        long adjusted = positionMs + offsetMs;
        for (Cue c : cues) {
            if (adjusted >= c.startMs && adjusted <= c.endMs) {
                return c.text;
            }
        }
        return "";
    }
}
