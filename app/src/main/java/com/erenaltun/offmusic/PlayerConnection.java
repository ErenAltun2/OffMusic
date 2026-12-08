package com.erenaltun.offmusic;

import android.content.ComponentName;
import android.content.Context;

import androidx.core.content.ContextCompat;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;

import com.google.common.util.concurrent.ListenableFuture;

/**
 * Bir ekranı arka plandaki PlaybackService'e bağlar.
 * Ekran açılınca connect(), kapanınca release() çağrılır.
 */
public class PlayerConnection {

    public interface Callback {
        void onConnected(MediaController controller);
    }

    private ListenableFuture<MediaController> future;
    private MediaController controller;

    public void connect(Context context, Callback callback) {
        SessionToken token = new SessionToken(context,
                new ComponentName(context, PlaybackService.class));
        future = new MediaController.Builder(context, token).buildAsync();
        ListenableFuture<MediaController> current = future;
        current.addListener(() -> {
            try {
                if (current != future) {
                    return; // bu arada release edildi
                }
                controller = current.get();
                callback.onConnected(controller);
            } catch (Exception e) {
                controller = null;
            }
        }, ContextCompat.getMainExecutor(context));
    }

    /** Bağlı değilse null döner. */
    public MediaController get() {
        return controller;
    }

    public void release() {
        controller = null;
        if (future != null) {
            MediaController.releaseFuture(future);
            future = null;
        }
    }
}
