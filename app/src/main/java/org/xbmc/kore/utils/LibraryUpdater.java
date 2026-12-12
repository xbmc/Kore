/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.xbmc.kore.utils;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;
import androidx.annotation.Nullable;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.xbmc.kore.R;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.GenericApiMethod;
import org.xbmc.kore.jsonrpc.method.Files;
import org.xbmc.kore.jsonrpc.method.XBMC;
import org.xbmc.kore.service.library.LibrarySyncService;

import java.util.Map;

/**
 * Asks Kodi to update (scan) or clean its video/music library, for everything or for one folder, and follows it
 * until Kodi is done.
 * <p>
 * Careful: Kodi's update command is a toggle. Sent while an update is still running (a music update that looks
 * things up online can take a long while), it stops that update instead of starting one. So Kore asks Kodi
 * whether it's busy first.
 * <p>
 * When Kodi is done, Kore refreshes its own copy of the library (what the Movies / TV shows / Music / Music
 * videos sections show), which otherwise only updates on a pull to refresh there.
 */
public final class LibraryUpdater {
    private LibraryUpdater() { }

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final long POLL_MS = 3000;
    /** How long to wait for Kodi to report the job as started (a quick job may be done before we look) */
    private static final long START_GRACE_MS = 10000;
    private static final long MAX_WATCH_MS = 3 * 60 * 60 * 1000L;

    /** Only the video and music tabs have a library behind them */
    public static boolean supports(String mediaType) {
        return Files.Media.VIDEO.equalsIgnoreCase(mediaType) || Files.Media.MUSIC.equalsIgnoreCase(mediaType);
    }

    private static boolean isMusic(String mediaType) {
        return Files.Media.MUSIC.equalsIgnoreCase(mediaType);
    }

    private static String library(String mediaType) {
        return isMusic(mediaType) ? "AudioLibrary" : "VideoLibrary";
    }

    private static String busyInfo(String mediaType) {
        return isMusic(mediaType) ? "Library.IsScanningMusic" : "Library.IsScanningVideo";
    }

    private interface Busy {
        void onResult(@Nullable Boolean busy);
    }

    /** Asks Kodi whether it's updating / cleaning that library right now; null if it couldn't tell */
    private static void isBusy(Context context, String mediaType, Busy callback) {
        final String info = busyInfo(mediaType);
        new XBMC.GetInfoBooleans(info)
                .execute(HostManager.getInstance(context).getConnection(), new ApiCallback<Map<String, Boolean>>() {
                    @Override
                    public void onSuccess(Map<String, Boolean> result) {
                        Boolean busy = result.get(info);
                        callback.onResult(busy == null ? Boolean.FALSE : busy);
                    }

                    @Override
                    public void onError(int errorCode, String description) {
                        callback.onResult(null);
                    }
                }, handler);
    }

    /**
     * Scans for new/changed items. Kodi only reads files that are new or changed since the last update, and only in
     * sources that have a content type (scraper) set, so this never undoes edits made in the library.
     * @param directory Just this folder (and below), or null for the whole library
     */
    public static void scan(final Context context, final String mediaType, @Nullable final String directory) {
        isBusy(context, mediaType, busy -> {
            if (Boolean.TRUE.equals(busy)) {
                askToStop(context, mediaType);
            } else {
                sendScan(context, mediaType, directory);
            }
        });
    }

    /**
     * Updates the library from a folder, then calls whenDone once Kodi is finished. If Kodi is already busy with
     * that library, says so and does nothing (sending the update would stop the running one)
     */
    public static void scanThen(final Context context, final String mediaType, final String directory,
                                final Runnable whenDone) {
        isBusy(context, mediaType, busy -> {
            if (Boolean.TRUE.equals(busy)) {
                Toast.makeText(context, R.string.library_busy_wait, Toast.LENGTH_LONG).show();
            } else {
                sendScan(context, mediaType, directory, whenDone);
            }
        });
    }

    private static void sendScan(final Context context, final String mediaType, @Nullable final String directory) {
        sendScan(context, mediaType, directory, null);
    }

    private static void sendScan(final Context context, final String mediaType, @Nullable final String directory,
                                 @Nullable final Runnable whenDone) {
        GenericApiMethod scan = new GenericApiMethod(library(mediaType) + ".Scan").param("showdialogs", true);
        if (directory != null) scan.param("directory", directory);
        final Context app = context.getApplicationContext();
        scan.execute(HostManager.getInstance(context).getConnection(), new ApiCallback<JsonNode>() {
            @Override
            public void onSuccess(JsonNode result) {
                Toast.makeText(app, directory == null ? R.string.library_scan_started :
                                    R.string.library_scan_folder_started, Toast.LENGTH_LONG).show();
                watch(app, mediaType, R.string.library_scan_finished, whenDone);
            }

            @Override
            public void onError(int errorCode, String description) {
                Toast.makeText(app, app.getString(R.string.library_error, description), Toast.LENGTH_LONG).show();
            }
        }, handler);
    }

    /** Kodi is busy with that library: sending "update" again would stop it, so ask what's wanted */
    private static void askToStop(final Context context, final String mediaType) {
        final Context app = context.getApplicationContext();
        new MaterialAlertDialogBuilder(context)
                .setTitle(isMusic(mediaType) ? R.string.library_busy_music : R.string.library_busy_video)
                .setMessage(R.string.library_busy_message)
                .setNegativeButton(R.string.library_busy_keep, (d, w) -> {
                    // Let it run, and say when it's done
                    watch(app, mediaType, R.string.library_scan_finished);
                })
                .setPositiveButton(R.string.library_busy_stop, (d, w) ->
                        // Kodi's update command stops a running update
                        new GenericApiMethod(library(mediaType) + ".Scan").param("showdialogs", true)
                                .execute(HostManager.getInstance(app).getConnection(), new ApiCallback<JsonNode>() {
                                    @Override
                                    public void onSuccess(JsonNode result) {
                                        Toast.makeText(app, R.string.library_stopped, Toast.LENGTH_SHORT).show();
                                    }

                                    @Override
                                    public void onError(int errorCode, String description) {
                                        Toast.makeText(app, app.getString(R.string.library_error, description),
                                                       Toast.LENGTH_LONG).show();
                                    }
                                }, handler))
                .show();
    }

    /**
     * Removes library entries for files Kodi can't find anymore. Asks first: an offline share's items would go too.
     */
    public static void clean(final Context context, final String mediaType) {
        isBusy(context, mediaType, busy -> {
            if (Boolean.TRUE.equals(busy)) {
                Toast.makeText(context, R.string.library_busy_wait, Toast.LENGTH_LONG).show();
                return;
            }
            new MaterialAlertDialogBuilder(context)
                    .setTitle(isMusic(mediaType) ? R.string.library_clean_music : R.string.library_clean_video)
                    .setMessage(R.string.library_clean_confirm)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.library_clean_action, (d, w) -> {
                        final Context app = context.getApplicationContext();
                        new GenericApiMethod(library(mediaType) + ".Clean").param("showdialogs", true)
                                .execute(HostManager.getInstance(context).getConnection(), new ApiCallback<JsonNode>() {
                                    @Override
                                    public void onSuccess(JsonNode result) {
                                        Toast.makeText(app, R.string.library_clean_started, Toast.LENGTH_SHORT).show();
                                        watch(app, mediaType, R.string.library_clean_finished);
                                    }

                                    @Override
                                    public void onError(int errorCode, String description) {
                                        Toast.makeText(app, app.getString(R.string.library_error, description),
                                                       Toast.LENGTH_LONG).show();
                                    }
                                }, handler);
                    })
                    .show();
        });
    }

    /** Polls Kodi until the library job is done, then says so and refreshes Kore's copy of the library */
    private static void watch(final Context app, final String mediaType, final int doneMessage) {
        watch(app, mediaType, doneMessage, null);
    }

    private static void watch(final Context app, final String mediaType, final int doneMessage,
                              @Nullable final Runnable after) {
        final long start = SystemClock.elapsedRealtime();
        final boolean[] seenBusy = {false};
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                isBusy(app, mediaType, busy -> {
                    long elapsed = SystemClock.elapsedRealtime() - start;
                    if (busy == null) {
                        // Lost the connection: give up quietly
                        return;
                    }
                    if (busy) {
                        seenBusy[0] = true;
                        if (elapsed < MAX_WATCH_MS) handler.postDelayed(this, POLL_MS);
                        return;
                    }
                    if (!seenBusy[0] && elapsed < START_GRACE_MS) {
                        handler.postDelayed(this, POLL_MS);
                        return;
                    }
                    Toast.makeText(app, doneMessage, Toast.LENGTH_SHORT).show();
                    syncLocalCopy(app, mediaType);
                    if (after != null) after.run();
                });
            }
        }, POLL_MS);
    }

    /**
     * Refreshes Kore's own copy of the library (the Movies, TV shows, Music, Music videos sections) from Kodi
     * @param mediaType "video" (movies, TV shows, music videos) or "music"
     */
    public static void syncLocalCopy(Context context, String mediaType) {
        Intent sync = new Intent(context, LibrarySyncService.class);
        if (isMusic(mediaType)) {
            sync.putExtra(LibrarySyncService.SYNC_ALL_MUSIC, true);
        } else {
            sync.putExtra(LibrarySyncService.SYNC_ALL_MOVIES, true);
            sync.putExtra(LibrarySyncService.SYNC_ALL_TVSHOWS, true);
            sync.putExtra(LibrarySyncService.SYNC_ALL_MUSIC_VIDEOS, true);
        }
        startSync(context, sync);
    }

    /** Refreshes just one part of Kore's copy of the library, e.g. LibrarySyncService.SYNC_ALL_MUSIC_VIDEOS */
    public static void syncLocalCopyOf(Context context, String syncType) {
        Intent sync = new Intent(context, LibrarySyncService.class);
        sync.putExtra(syncType, true);
        startSync(context, sync);
    }

    private static void startSync(Context context, Intent sync) {
        Bundle params = new Bundle();
        params.putBoolean(LibrarySyncService.SILENT_SYNC, true);
        sync.putExtra(LibrarySyncService.SYNC_ITEM_PARAMS, params);
        try {
            context.startService(sync);
        } catch (IllegalStateException e) {
            // App in the background: Android doesn't allow starting the service now, the sections refresh later
        }
    }
}
