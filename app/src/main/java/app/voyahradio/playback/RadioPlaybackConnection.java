package app.voyahradio.playback;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;

import app.voyahradio.domain.Playback;
import app.voyahradio.domain.RadioTab;

import java.util.function.Consumer;

/** Owns the visible player's connection to the independent background playback service. */
public final class RadioPlaybackConnection {
    private final Context context;
    private final Consumer<Playback> observer;
    private final Runnable disconnected;
    private RadioService service;
    private boolean bound;
    private boolean windowFocused;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((RadioService.LocalBinder) binder).service();
            service.setWindowFocused(windowFocused);
            service.refreshLanguage();
            service.observe(observer);
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            service = null;
            disconnected.run();
        }
    };

    public RadioPlaybackConnection(Context context, Consumer<Playback> observer, Runnable disconnected) {
        this.context = context;
        this.observer = observer;
        this.disconnected = disconnected;
    }

    public void bind(boolean focused) {
        if (bound) return;
        windowFocused = focused;
        bound = context.bindService(new Intent(context, RadioService.class), connection, Context.BIND_AUTO_CREATE);
    }

    public void unbind() {
        setWindowFocused(false);
        if (service != null) {
            service.removeObserver(observer);
            service = null;
        }
        if (bound) {
            context.unbindService(connection);
            bound = false;
        }
    }

    public void setWindowFocused(boolean focused) {
        windowFocused = focused;
        if (service != null) service.setWindowFocused(focused);
    }

    public void refreshLanguage() {
        if (service != null) service.refreshLanguage();
    }

    public boolean play(String id, RadioTab tab) {
        try {
            context.startForegroundService(new Intent(context, RadioService.class)
                    .setAction(RadioService.PLAY).putExtra(RadioService.STATION_ID, id)
                    .putExtra(RadioService.TAB, tab.name()));
            return true;
        } catch (IllegalStateException | SecurityException error) {
            return false;
        }
    }

    public void pause() {
        if (service != null) service.pause();
    }

    public AudioMeter meter() {
        return service == null ? null : service.meter();
    }

    public int bufferTargetMs(Playback.Status status) {
        return status == Playback.Status.BUFFERING ? RadioService.REBUFFER_MS : RadioService.INITIAL_BUFFER_MS;
    }

    public int bufferedAudioMs() {
        return service == null ? 0 : service.bufferedAudioMs();
    }

    public long receivedDuringBuffering() {
        return service == null ? 0 : service.receivedDuringBuffering();
    }
}
