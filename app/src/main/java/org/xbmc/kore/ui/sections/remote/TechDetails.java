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
package org.xbmc.kore.ui.sections.remote;

import android.content.Context;
import android.os.Handler;
import android.text.TextUtils;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.xbmc.kore.R;
import org.xbmc.kore.host.HostConnection;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.method.Files;
import org.xbmc.kore.jsonrpc.method.XBMC;
import org.xbmc.kore.utils.UIUtils;

import static org.xbmc.kore.ui.sections.remote.TechFormat.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Collects technical details about what Kodi is playing: file, video, audio and subtitle streams,
 * decoders and (on Kodi 22+) live bitrates. Everything comes from Kodi info labels, the same data
 * Kodi's own player info overlay shows.
 */
public final class TechDetails {

    public static final class Row {
        public final String key;
        public final String label;
        public final String value;

        Row(String key, String label, String value) {
            this.key = key;
            this.label = label;
            this.value = value;
        }
    }

    public static final class Section {
        public final String title;
        public final List<Row> rows;

        Section(String title, List<Row> rows) {
            this.title = title;
            this.rows = rows;
        }
    }

    public interface Callback {
        void onDetails(@NonNull List<Section> sections);
    }

    private static final String FILE = "Player.Filenameandpath";
    private static final String V_CODEC = "VideoPlayer.VideoCodec";
    private static final String V_RES = "VideoPlayer.VideoResolution";
    private static final String V_ASPECT = "VideoPlayer.VideoAspect";
    private static final String V_HDR = "VideoPlayer.HdrType";
    private static final String V_3D = "VideoPlayer.StereoscopicMode";
    private static final String P_V_DECODER = "Player.Process(videodecoder)";
    private static final String P_V_WIDTH = "Player.Process(videowidth)";
    private static final String P_V_HEIGHT = "Player.Process(videoheight)";
    private static final String P_V_FPS = "Player.Process(videofps)";
    private static final String P_V_DAR = "Player.Process(videodar)";
    private static final String P_V_PIXFMT = "Player.Process(pixformat)";
    private static final String P_V_DEINT = "Player.Process(deintmethod)";
    private static final String P_V_SCAN = "Player.Process(videoscantype)";
    private static final String P_V_BITRATE = "Player.Process(videolivebitrate)";
    private static final String A_CODEC = "VideoPlayer.AudioCodec";
    private static final String A_CHANNELS = "VideoPlayer.AudioChannels";
    private static final String A_LANG = "VideoPlayer.AudioLanguage";
    private static final String A_TRACKS = "VideoPlayer.AudioStreamCount";
    private static final String P_A_DECODER = "Player.Process(audiodecoder)";
    private static final String P_A_LAYOUT = "Player.Process(audiochannels)";
    private static final String P_A_RATE = "Player.Process(audiosamplerate)";
    private static final String P_A_BITS = "Player.Process(audiobitspersample)";
    private static final String P_A_BITRATE = "Player.Process(audiolivebitrate)";
    private static final String M_CODEC = "MusicPlayer.Codec";
    private static final String M_BITRATE = "MusicPlayer.BitRate";
    private static final String M_RATE = "MusicPlayer.SampleRate";
    private static final String M_BITS = "MusicPlayer.BitsPerSample";
    private static final String M_CHANNELS = "MusicPlayer.Channels";
    private static final String S_LANG = "VideoPlayer.SubtitlesLanguage";
    private static final String P_S_DECODER = "Player.Process(subtitledecoder)";

    private static final String[] LABELS = {
            FILE, V_CODEC, V_RES, V_ASPECT, V_HDR, V_3D,
            P_V_DECODER, P_V_WIDTH, P_V_HEIGHT, P_V_FPS, P_V_DAR, P_V_PIXFMT, P_V_DEINT, P_V_SCAN, P_V_BITRATE,
            A_CODEC, A_CHANNELS, A_LANG, A_TRACKS,
            P_A_DECODER, P_A_LAYOUT, P_A_RATE, P_A_BITS, P_A_BITRATE,
            M_CODEC, M_BITRATE, M_RATE, M_BITS, M_CHANNELS,
            S_LANG, P_S_DECODER
    };

    private static final String B_HW_DECODER = "Player.Process(videohwdecoder)";
    private static final String B_SUBS_ENABLED = "VideoPlayer.SubtitlesEnabled";
    private static final String B_HAS_VIDEO = "Player.HasVideo";

    private final Context context;
    private boolean loading = false;
    private String lastFile;
    private Files.FileDetails lastFileDetails;

    public TechDetails(Context context) {
        this.context = context.getApplicationContext();
    }

    /**
     * Fetches the details and calls back on the given handler. Skipped while a previous load is still running.
     */
    public void load(final HostConnection connection, final Handler handler, final Callback callback) {
        if (loading || connection == null) return;
        loading = true;

        new XBMC.GetInfoLabels(LABELS).execute(connection, new ApiCallback<Map<String, String>>() {
            @Override
            public void onSuccess(final Map<String, String> labels) {
                new XBMC.GetInfoBooleans(B_HW_DECODER, B_SUBS_ENABLED, B_HAS_VIDEO)
                        .execute(connection, new ApiCallback<Map<String, Boolean>>() {
                    @Override
                    public void onSuccess(Map<String, Boolean> booleans) {
                        withFileDetails(connection, handler, labels.get(FILE), () -> {
                            loading = false;
                            callback.onDetails(build(labels, booleans));
                        });
                    }

                    @Override
                    public void onError(int errorCode, String description) {
                        loading = false;
                        callback.onDetails(build(labels, Collections.emptyMap()));
                    }
                }, handler);
            }

            @Override
            public void onError(int errorCode, String description) {
                loading = false;
            }
        }, handler);
    }

    /** File details only change with the file, so they're fetched once per file */
    private void withFileDetails(HostConnection connection, Handler handler, String file, Runnable then) {
        if (TextUtils.isEmpty(file) || file.equals(lastFile)) {
            then.run();
            return;
        }
        lastFile = file;
        lastFileDetails = null;
        // Streams and plugin URLs have no file details, don't bother Kodi with those
        if (file.startsWith("plugin://") || file.startsWith("http://") || file.startsWith("https://") ||
            file.startsWith("pvr://")) {
            then.run();
            return;
        }
        new Files.GetFileDetails(file).execute(connection, new ApiCallback<Files.FileDetails>() {
            @Override
            public void onSuccess(Files.FileDetails result) {
                lastFileDetails = result;
                then.run();
            }

            @Override
            public void onError(int errorCode, String description) {
                then.run();
            }
        }, handler);
    }

    private List<Section> build(Map<String, String> l, Map<String, Boolean> b) {
        List<Section> sections = new ArrayList<>();
        boolean hasVideo = Boolean.TRUE.equals(b.get(B_HAS_VIDEO)) || !isEmpty(l.get(V_CODEC));

        // File
        List<Row> file = new ArrayList<>();
        String path = stripCredentials(l.get(FILE));
        if (!isEmpty(path)) {
            int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
            String name = slash >= 0 ? path.substring(slash + 1) : path;
            add(file, "name", R.string.tech_name, name);
            if (slash > 0) add(file, "folder", R.string.tech_folder, path.substring(0, slash + 1));
            if (lastFileDetails != null) {
                add(file, "size", R.string.tech_size, lastFileDetails.size > 0 ? UIUtils.formatFileSize(lastFileDetails.size) : null);
                add(file, "format", R.string.tech_format, lastFileDetails.mimetype);
            }
            if (lastFileDetails == null || isEmpty(lastFileDetails.mimetype)) {
                int dot = name.lastIndexOf('.');
                if (dot > 0 && dot < name.length() - 1) {
                    add(file, "format", R.string.tech_format, name.substring(dot + 1).toUpperCase(Locale.ROOT));
                }
            }
        }
        addSection(sections, R.string.tech_file, file);

        // Video
        if (hasVideo) {
            List<Row> video = new ArrayList<>();
            add(video, "vcodec", R.string.tech_codec, upper(l.get(V_CODEC)));
            add(video, "vres", R.string.tech_resolution, resolution(l.get(P_V_WIDTH), l.get(P_V_HEIGHT), l.get(V_RES)));
            add(video, "vaspect", R.string.tech_aspect, firstNonZero(l.get(V_ASPECT), l.get(P_V_DAR)));
            String fps = l.get(P_V_FPS);
            add(video, "vfps", R.string.tech_fps, isZero(fps) ? null : fps + " fps");
            add(video, "vhdr", R.string.tech_hdr, upper(l.get(V_HDR)));
            String vBitrate = l.get(P_V_BITRATE);
            add(video, "vbitrate", R.string.tech_bitrate_live, isZero(vBitrate) ? null : vBitrate);
            String decoder = l.get(P_V_DECODER);
            if (!isEmpty(decoder) && b.containsKey(B_HW_DECODER)) {
                decoder += " (" + context.getString(Boolean.TRUE.equals(b.get(B_HW_DECODER)) ?
                                                    R.string.tech_hw : R.string.tech_sw) + ")";
            }
            add(video, "vdecoder", R.string.tech_decoder, decoder);
            add(video, "vpixfmt", R.string.tech_pixfmt, l.get(P_V_PIXFMT));
            add(video, "vscan", R.string.tech_scan, l.get(P_V_SCAN));
            String deint = l.get(P_V_DEINT);
            add(video, "vdeint", R.string.tech_deint, "none".equalsIgnoreCase(deint) ? null : deint);
            add(video, "v3d", R.string.tech_3d, l.get(V_3D));
            addSection(sections, R.string.tech_video, video);
        }

        // Audio
        List<Row> audio = new ArrayList<>();
        add(audio, "acodec", R.string.tech_codec, upper(firstNonEmpty(l.get(A_CODEC), l.get(M_CODEC))));
        add(audio, "achannels", R.string.tech_channels, channels(firstNonZero(l.get(A_CHANNELS), l.get(M_CHANNELS))));
        add(audio, "alayout", R.string.tech_layout, l.get(P_A_LAYOUT));
        String rate = l.get(P_A_RATE);
        String musicRate = l.get(M_RATE);
        add(audio, "arate", R.string.tech_samplerate,
            !isZero(rate) ? rate + " Hz" : !isZero(musicRate) ? musicRate + " kHz" : null);
        String bits = firstNonZero(l.get(P_A_BITS), l.get(M_BITS));
        add(audio, "abits", R.string.tech_bitdepth, bits == null ? null : bits + " bit");
        String musicBitrate = l.get(M_BITRATE);
        if (!isZero(musicBitrate)) {
            add(audio, "abitrate", R.string.tech_bitrate, musicBitrate + " kbps");
        } else {
            String aBitrate = l.get(P_A_BITRATE);
            add(audio, "abitrate", R.string.tech_bitrate_live, isZero(aBitrate) ? null : aBitrate);
        }
        add(audio, "alang", R.string.tech_language, l.get(A_LANG));
        String tracks = l.get(A_TRACKS);
        add(audio, "atracks", R.string.tech_tracks, isZero(tracks) ? null : tracks);
        add(audio, "adecoder", R.string.tech_decoder, l.get(P_A_DECODER));
        addSection(sections, R.string.tech_audio, audio);

        // Subtitles
        if (hasVideo) {
            List<Row> subs = new ArrayList<>();
            boolean subsOn = Boolean.TRUE.equals(b.get(B_SUBS_ENABLED));
            if (subsOn || !isEmpty(l.get(S_LANG))) {
                if (b.containsKey(B_SUBS_ENABLED)) {
                    add(subs, "senabled", R.string.tech_shown,
                        context.getString(subsOn ? R.string.tech_yes : R.string.tech_no));
                }
                add(subs, "slang", R.string.tech_language, l.get(S_LANG));
                add(subs, "sdecoder", R.string.tech_decoder, l.get(P_S_DECODER));
            }
            addSection(sections, R.string.tech_subtitles, subs);
        }
        return sections;
    }

    private void add(List<Row> rows, String key, int labelRes, @Nullable String value) {
        if (isEmpty(value)) return;
        // Avoid duplicate keys (e.g. format from mime type and from the extension)
        for (Row row : rows) if (row.key.equals(key)) return;
        rows.add(new Row(key, context.getString(labelRes), value.trim()));
    }

    private void addSection(List<Section> sections, int titleRes, List<Row> rows) {
        if (!rows.isEmpty()) sections.add(new Section(context.getString(titleRes), rows));
    }
}
