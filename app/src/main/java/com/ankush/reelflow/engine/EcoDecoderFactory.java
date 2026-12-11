package com.ankush.reelflow.engine;

import android.content.Context;

import androidx.annotation.OptIn;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;

import com.ankush.reelflow.theme.AppConfig;

public class EcoDecoderFactory {

    @OptIn(markerClass = UnstableApi.class)
    public static ExoPlayer createEcoPlayer(Context context, int decoderMode) {
        DefaultRenderersFactory renderersFactory = new DefaultRenderersFactory(context);
        if (decoderMode == AppConfig.DECODER_HW) {
            renderersFactory.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF);
        } else if (decoderMode == AppConfig.DECODER_HW_PLUS) {
            renderersFactory.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON);
        } else {
            renderersFactory.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER);
        }
        renderersFactory.setEnableDecoderFallback(true);

        DefaultLoadControl loadControl = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(2500, 12000, 1000, 2000)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build();

        return new ExoPlayer.Builder(context, renderersFactory)
                .setLoadControl(loadControl)
                .build();
    }
}
