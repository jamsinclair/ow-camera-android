package com.github.jamsinclair.owcamera2;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.SoundPool;
import android.util.Log;
import android.util.SparseIntArray;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Manages loading and playing sounds, via SoundPool.
 */
class SoundPoolManager {
    private static final String TAG = "SoundPoolManager";

    private final Context context;

    private SoundPool sound_pool;
    private SparseIntArray sound_ids;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    SoundPoolManager(Context context) {
        this.context = context;
    }

    void initSound() {
        if( sound_pool == null ) {
            if( MyDebug.LOG )
                Log.d(TAG, "create new sound_pool");
            {
                AudioAttributes audio_attributes = new AudioAttributes.Builder()
                    .setLegacyStreamType(AudioManager.STREAM_SYSTEM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
                sound_pool = new SoundPool.Builder()
                    .setMaxStreams(1)
                    .setAudioAttributes(audio_attributes)
                    .build();
            }
            sound_ids = new SparseIntArray();
        }
    }

    void releaseSound() {
        if( sound_pool != null ) {
            if( MyDebug.LOG )
                Log.d(TAG, "release sound_pool");

            long debug_time = 0;
            if( MyDebug.LOG ) {
                debug_time = System.currentTimeMillis();
            }
            final long debug_time_f = debug_time;

            SoundPool sp = sound_pool;
            sound_pool = null; // prevent further use on UI thread
            sound_ids = null;

            Future<?> f = executor.submit(() -> {
                sp.release();
                if( MyDebug.LOG )
                    Log.d(TAG, "releaseSound [background]: time to release: " + (System.currentTimeMillis() - debug_time_f));
            });

            // Wait on UI thread, but only briefly.
            // sp.release() only takes ~1-10ms on Galaxy S24+, but we've had ANRs from Google Play for
            // sp.release(). Also seems better to at least wait for a bit.
            try {
                f.get(50, TimeUnit.MILLISECONDS);
            }
            catch(TimeoutException e) {
                if( MyDebug.LOG )
                    Log.d(TAG, "releaseSound: release timed out, leave it to continue on background thread");
            }
            catch(Exception e) {
                MyDebug.logStackTrace(TAG, "exception waiting for sp.release thread", e);
            }
            if( MyDebug.LOG )
                Log.d(TAG, "releaseSound [UI thread]: time to release: " + (System.currentTimeMillis() - debug_time));
        }
    }

    /* Must be called before playSound (allowing enough time to load the sound).
     */
    void loadSound(int resource_id) {
        if( sound_pool != null ) {
            if( MyDebug.LOG )
                Log.d(TAG, "loading sound resource: " + resource_id);
            int sound_id = sound_pool.load(context, resource_id, 1);
            if( MyDebug.LOG )
                Log.d(TAG, "    loaded sound: " + sound_id);
            sound_ids.put(resource_id, sound_id);
        }
    }

    /* Must call loadSound first (allowing enough time to load the sound).
     */
    void playSound(int resource_id) {
        if( sound_pool != null ) {
            if( sound_ids.indexOfKey(resource_id) < 0 ) {
                if( MyDebug.LOG )
                    Log.d(TAG, "resource not loaded: " + resource_id);
            }
            else {
                int sound_id = sound_ids.get(resource_id);
                if( MyDebug.LOG )
                    Log.d(TAG, "play sound: " + sound_id);
                sound_pool.play(sound_id, 1.0f, 1.0f, 0, 0, 1);
            }
        }
    }
}
