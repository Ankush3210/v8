package com.ankush.reelflow.engine;

import android.media.audiofx.BassBoost;
import android.media.audiofx.DynamicsProcessing;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.os.Build;

import com.ankush.reelflow.theme.AppConfig;

/**
 * Applies multi-band Equalizer, Bass Boost, Dialogue Voice Clarity,
 * and YouTube-style Stable Volume (Loudness Normalization) to the active audio session.
 */
public class SmartAudioProcessor {

    private Equalizer eq;
    private BassBoost bass;
    private LoudnessEnhancer stabilizer;
    private int boundSessionId = -1;

    public void applyToSession(int sessionId, AppConfig config) {
        if (sessionId <= 0) return;
        try {
            if (boundSessionId != sessionId) {
                release();
                boundSessionId = sessionId;
                eq = new Equalizer(0, sessionId);
                eq.setEnabled(true);
                bass = new BassBoost(0, sessionId);
                bass.setEnabled(true);
                stabilizer = new LoudnessEnhancer(sessionId);
            }

            int preset = config.getAudioPreset();
            int customBass = config.getBassBoostStrength();
            boolean voiceBoost = config.isVoiceDialogueBoost();
            boolean stableAudio = config.isStableAudioVolume();

            short numBands = eq.getNumberOfBands();
            for (short b = 0; b < numBands; b++) {
                int freqHz = eq.getCenterFreq(b) / 1000;
                short minLvl = eq.getBandLevelRange()[0];
                short maxLvl = eq.getBandLevelRange()[1];
                int gainMb = 0;

                if (preset == AppConfig.AUDIO_PRESET_VOICE_CLARITY || voiceBoost) {
                    // Boost vocal frequencies (1kHz - 4kHz) and slightly trim rumble so dialogue cuts through music
                    if (freqHz >= 900 && freqHz <= 4200) gainMb = 650;
                    else if (freqHz < 160) gainMb = -250;
                    else gainMb = 150;
                } else if (preset == AppConfig.AUDIO_PRESET_BASS_BOOST) {
                    if (freqHz <= 220) gainMb = 700;
                    else if (freqHz >= 4000) gainMb = 250;
                } else if (preset == AppConfig.AUDIO_PRESET_CINEMA) {
                    if (freqHz <= 180) gainMb = 450;
                    else if (freqHz >= 1200 && freqHz <= 3500) gainMb = 350;
                    else if (freqHz >= 6000) gainMb = 300;
                }

                short clamped = (short) Math.max(minLvl, Math.min(maxLvl, gainMb));
                eq.setBandLevel(b, clamped);
            }

            int bassStrength = (preset == AppConfig.AUDIO_PRESET_BASS_BOOST)
                    ? Math.max(700, customBass)
                    : (voiceBoost ? 0 : customBass);
            bass.setStrength((short) Math.max(0, Math.min(1000, bassStrength)));

            // YouTube-style Stable Volume: lifts quiet dialogue and prevents sudden loud reel spikes
            if (stabilizer != null) {
                int targetGain = stableAudio ? (voiceBoost ? 450 : 280) : 0;
                stabilizer.setTargetGain(targetGain);
                stabilizer.setEnabled(targetGain > 0);
            }
        } catch (Exception ignored) {}
    }

    public void release() {
        try { if (eq != null) eq.release(); } catch (Exception ignored) {}
        try { if (bass != null) bass.release(); } catch (Exception ignored) {}
        try { if (stabilizer != null) stabilizer.release(); } catch (Exception ignored) {}
        eq = null;
        bass = null;
        stabilizer = null;
        boundSessionId = -1;
    }
}
