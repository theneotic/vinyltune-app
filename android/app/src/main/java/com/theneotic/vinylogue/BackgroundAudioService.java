package com.theneotic.vinylogue;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.media.app.NotificationCompat.MediaStyle;
import android.support.v4.media.session.MediaSessionCompat;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class BackgroundAudioService extends Service {
    private static final String CHANNEL_ID = "vinylogue_audio_playback";
    private static final int NOTIFICATION_ID = 10101;

    public static final String ACTION_PLAY = "com.theneotic.vinylogue.ACTION_PLAY";
    public static final String ACTION_STOP = "com.theneotic.vinylogue.ACTION_STOP";
    public static final String ACTION_UPDATE = "com.theneotic.vinylogue.ACTION_UPDATE";
    public static final String ACTION_TOGGLE_PLAY = "com.theneotic.vinylogue.ACTION_TOGGLE_PLAY";
    public static final String ACTION_NEXT = "com.theneotic.vinylogue.ACTION_NEXT";
    public static final String ACTION_PREV = "com.theneotic.vinylogue.ACTION_PREV";

    private MediaSessionCompat mediaSession;
    private PowerManager.WakeLock wakeLock;
    private AudioManager audioManager;
    private AudioTrack silentAudioTrack;
    private String currentTitle = "Vinylogue Music";
    private String currentArtist = "Playing";
    private String currentArtwork = "";
    private boolean isPlaying = true;
    private Bitmap cachedArtwork = null;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        mediaSession = new MediaSessionCompat(this, "VinylogueSession");
        mediaSession.setActive(true);

        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Vinylogue::AudioWakeLock");
            wakeLock.setReferenceCounted(false);
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Vinylogue Music Playback",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Background audio controls and playback status");
            channel.setShowBadge(false);
            channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;

        String action = intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopPlaybackService();
            return START_NOT_STICKY;
        }

        if (ACTION_TOGGLE_PLAY.equals(action)) {
            BackgroundAudioPlugin.dispatchMediaAction("togglePlay");
            return START_STICKY;
        } else if (ACTION_NEXT.equals(action)) {
            BackgroundAudioPlugin.dispatchMediaAction("next");
            return START_STICKY;
        } else if (ACTION_PREV.equals(action)) {
            BackgroundAudioPlugin.dispatchMediaAction("prev");
            return START_STICKY;
        }

        if (intent.hasExtra("title")) {
            currentTitle = intent.getStringExtra("title");
        }
        if (intent.hasExtra("artist")) {
            currentArtist = intent.getStringExtra("artist");
        }
        if (intent.hasExtra("isPlaying")) {
            isPlaying = intent.getBooleanExtra("isPlaying", true);
        }
        if (intent.hasExtra("artwork")) {
            String art = intent.getStringExtra("artwork");
            if (art != null && !art.equals(currentArtwork)) {
                currentArtwork = art;
                loadArtworkAsync(currentArtwork);
            }
        }

        if (isPlaying) {
            acquireWakeLock();
            requestAudioFocus();
            startSilentAudioTrack();
        } else {
            releaseWakeLock();
            stopSilentAudioTrack();
        }

        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        return START_STICKY;
    }

    private void loadArtworkAsync(final String urlStr) {
        if (urlStr == null || urlStr.isEmpty() || urlStr.startsWith("data:")) return;
        new Thread(() -> {
            try {
                URL url = new URL(urlStr);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setDoInput(true);
                conn.connect();
                InputStream input = conn.getInputStream();
                Bitmap bmp = BitmapFactory.decodeStream(input);
                if (bmp != null) {
                    cachedArtwork = bmp;
                    NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                    if (nm != null) {
                        nm.notify(NOTIFICATION_ID, buildNotification());
                    }
                }
            } catch (Exception ignored) {}
        }).start();
    }

    private Notification buildNotification() {
        Intent openAppIntent = new Intent(this, MainActivity.class);
        openAppIntent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent contentPendingIntent = PendingIntent.getActivity(
                this, 0, openAppIntent,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0
        );

        Intent prevIntent = new Intent(this, BackgroundAudioService.class).setAction(ACTION_PREV);
        PendingIntent prevPending = PendingIntent.getService(
                this, 1, prevIntent,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0
        );

        Intent toggleIntent = new Intent(this, BackgroundAudioService.class).setAction(ACTION_TOGGLE_PLAY);
        PendingIntent togglePending = PendingIntent.getService(
                this, 2, toggleIntent,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0
        );

        Intent nextIntent = new Intent(this, BackgroundAudioService.class).setAction(ACTION_NEXT);
        PendingIntent nextPending = PendingIntent.getService(
                this, 3, nextIntent,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0
        );

        int playPauseIcon = isPlaying ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play;
        String playPauseTitle = isPlaying ? "Pause" : "Play";

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(currentTitle != null ? currentTitle : "Vinylogue")
                .setContentText(currentArtist != null ? currentArtist : "Now Playing")
                .setSubText("Vinylogue")
                .setContentIntent(contentPendingIntent)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(isPlaying)
                .addAction(android.R.drawable.ic_media_previous, "Previous", prevPending)
                .addAction(playPauseIcon, playPauseTitle, togglePending)
                .addAction(android.R.drawable.ic_media_next, "Next", nextPending)
                .setStyle(new MediaStyle()
                        .setMediaSession(mediaSession.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2));

        if (cachedArtwork != null) {
            builder.setLargeIcon(cachedArtwork);
        }

        return builder.build();
    }

    private void requestAudioFocus() {
        if (audioManager != null) {
            try {
                audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
            } catch (Exception ignored) {}
        }
    }

    private void abandonAudioFocus() {
        if (audioManager != null) {
            try {
                audioManager.abandonAudioFocus(null);
            } catch (Exception ignored) {}
        }
    }

    private void startSilentAudioTrack() {
        if (silentAudioTrack != null) return;
        new Thread(() -> {
            try {
                int sampleRate = 44100;
                int minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                int bufSize = Math.max(minBuf, sampleRate);
                byte[] silence = new byte[bufSize]; // 1 second of silence
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    AudioAttributes attrs = new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build();
                    AudioFormat format = new AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build();
                    silentAudioTrack = new AudioTrack(attrs, format, silence.length, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE);
                } else {
                    silentAudioTrack = new AudioTrack(AudioManager.STREAM_MUSIC, sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT, silence.length, AudioTrack.MODE_STATIC);
                }
                silentAudioTrack.write(silence, 0, silence.length);
                silentAudioTrack.setLoopPoints(0, silence.length / 2, -1);
                silentAudioTrack.play();
            } catch (Exception ignored) {}
        }).start();
    }

    private void stopSilentAudioTrack() {
        if (silentAudioTrack != null) {
            try {
                silentAudioTrack.stop();
                silentAudioTrack.release();
            } catch (Exception ignored) {}
            silentAudioTrack = null;
        }
    }

    private void acquireWakeLock() {
        if (wakeLock != null && !wakeLock.isHeld()) {
            wakeLock.acquire(12 * 60 * 60 * 1000L); // 12 hours max
        }
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
    }

    private void stopPlaybackService() {
        releaseWakeLock();
        stopSilentAudioTrack();
        abandonAudioFocus();
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        releaseWakeLock();
        stopSilentAudioTrack();
        abandonAudioFocus();
        if (mediaSession != null) {
            mediaSession.release();
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
