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

import static org.xbmc.kore.ui.sections.remote.TechFormat.*;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.xbmc.kore.R;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.method.Files;
import org.xbmc.kore.utils.UIUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Details of a file in the Files list (not necessarily playing): file info, library info and the stream
 * details Kodi knows about (codecs, resolution, languages).
 */
public final class FileDetailsDialog {
    private FileDetailsDialog() { }

    public static void show(final Context context, final String file, String media) {
        final TechDetailsView detailsView = new TechDetailsView(context);
        final TextView hint = new TextView(context);
        int padding = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 16,
                                                      context.getResources().getDisplayMetrics());
        hint.setPadding(padding, 0, padding, padding);
        hint.setVisibility(View.GONE);
        hint.setText(R.string.file_details_no_streams);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(detailsView);
        content.addView(hint);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(content);

        final AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setView(scroll)
                .setPositiveButton(R.string.close, null)
                .show();

        // Show what we know right away (name, folder), then fill in from Kodi
        detailsView.setSections(build(context, file, null));
        new Files.GetFileDetailsFull(file, media)
                .execute(HostManager.getInstance(context).getConnection(), new ApiCallback<JsonNode>() {
            @Override
            public void onSuccess(JsonNode details) {
                if (!dialog.isShowing()) return;
                detailsView.setSections(build(context, file, details));
                JsonNode streams = details == null ? null : details.get("streamdetails");
                boolean hasStreams = streams != null &&
                                     (hasItems(streams, "video") || hasItems(streams, "audio"));
                hint.setVisibility(hasStreams ? View.GONE : View.VISIBLE);
            }

            @Override
            public void onError(int errorCode, String description) {
                if (dialog.isShowing()) hint.setVisibility(View.VISIBLE);
            }
        }, new Handler(Looper.getMainLooper()));
    }

    private static boolean hasItems(JsonNode node, String key) {
        JsonNode array = node.get(key);
        return array != null && array.isArray() && array.size() > 0;
    }

    private static List<TechDetails.Section> build(Context context, String file, JsonNode d) {
        List<TechDetails.Section> sections = new ArrayList<>();

        // Library info
        List<TechDetails.Row> info = new ArrayList<>();
        if (d != null) {
            add(context, info, "title", R.string.tech_title_row, text(d, "title"));
            add(context, info, "artist", R.string.tech_artist, join(d.get("artist")));
            add(context, info, "album", R.string.tech_album, text(d, "album"));
            int seconds = d.has("runtime") && d.get("runtime").asInt(0) > 0 ? d.get("runtime").asInt(0) :
                          d.has("duration") ? d.get("duration").asInt(0) : 0;
            add(context, info, "duration", R.string.tech_duration, seconds > 0 ? UIUtils.formatTime(seconds) : null);
        }
        addSection(context, sections, R.string.tech_info, info);

        // File
        List<TechDetails.Row> fileRows = new ArrayList<>();
        String path = stripCredentials(file);
        if (!isEmpty(path)) {
            int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
            String name = slash >= 0 ? path.substring(slash + 1) : path;
            add(context, fileRows, "name", R.string.tech_name, name);
            if (slash > 0) add(context, fileRows, "folder", R.string.tech_folder, path.substring(0, slash + 1));
            if (d != null) {
                long size = d.has("size") ? d.get("size").asLong(0) : 0;
                add(context, fileRows, "size", R.string.tech_size, size > 0 ? UIUtils.formatFileSize(size) : null);
                add(context, fileRows, "format", R.string.tech_format, text(d, "mimetype"));
                add(context, fileRows, "modified", R.string.tech_modified, text(d, "lastmodified"));
            }
        }
        addSection(context, sections, R.string.tech_file, fileRows);

        JsonNode streams = d == null ? null : d.get("streamdetails");
        if (streams != null) {
            // Video: first stream
            JsonNode videos = streams.get("video");
            if (videos != null && videos.isArray() && videos.size() > 0) {
                JsonNode v = videos.get(0);
                List<TechDetails.Row> video = new ArrayList<>();
                add(context, video, "vcodec", R.string.tech_codec, upper(text(v, "codec")));
                int width = v.has("width") ? v.get("width").asInt(0) : 0;
                int height = v.has("height") ? v.get("height").asInt(0) : 0;
                String label = resolutionLabel(width);
                add(context, video, "vres", R.string.tech_resolution,
                    width > 0 && height > 0 ? width + " × " + height + (label != null ? " (" + label + ")" : "") : null);
                double aspect = v.has("aspect") ? v.get("aspect").asDouble(0) : 0;
                add(context, video, "vaspect", R.string.tech_aspect,
                    aspect > 0 ? String.format(Locale.ROOT, "%.2f", aspect) : null);
                add(context, video, "vhdr", R.string.tech_hdr, upper(text(v, "hdrtype")));
                add(context, video, "v3d", R.string.tech_3d, text(v, "stereomode"));
                addSection(context, sections, R.string.tech_video, video);
            }

            // Audio: one row per track
            JsonNode audios = streams.get("audio");
            if (audios != null && audios.isArray() && audios.size() > 0) {
                List<TechDetails.Row> audio = new ArrayList<>();
                if (audios.size() == 1) {
                    JsonNode a = audios.get(0);
                    add(context, audio, "acodec", R.string.tech_codec, upper(text(a, "codec")));
                    add(context, audio, "achannels", R.string.tech_channels,
                        channels(a.has("channels") ? a.get("channels").asText("") : null));
                    add(context, audio, "alang", R.string.tech_language, upper(text(a, "language")));
                } else {
                    for (int i = 0; i < audios.size(); i++) {
                        JsonNode a = audios.get(i);
                        List<String> parts = new ArrayList<>();
                        if (!isEmpty(text(a, "codec"))) parts.add(upper(text(a, "codec")));
                        String ch = channels(a.has("channels") ? a.get("channels").asText("") : null);
                        if (ch != null) parts.add(ch);
                        if (!isEmpty(text(a, "language"))) parts.add(upper(text(a, "language")));
                        if (!parts.isEmpty()) {
                            audio.add(new TechDetails.Row("atrack" + i,
                                                          context.getString(R.string.tech_track, i + 1),
                                                          android.text.TextUtils.join(" · ", parts)));
                        }
                    }
                }
                addSection(context, sections, R.string.tech_audio, audio);
            }

            // Subtitles: languages
            JsonNode subs = streams.get("subtitle");
            if (subs != null && subs.isArray() && subs.size() > 0) {
                List<String> languages = new ArrayList<>();
                for (JsonNode s : subs) {
                    String language = text(s, "language");
                    languages.add(isEmpty(language) ? "?" : language.toUpperCase(Locale.ROOT));
                }
                List<TechDetails.Row> subtitles = new ArrayList<>();
                add(context, subtitles, "slangs", R.string.tech_language, android.text.TextUtils.join(", ", languages));
                addSection(context, sections, R.string.tech_subtitles, subtitles);
            }
        }
        return sections;
    }

    private static String text(JsonNode node, String key) {
        if (node == null || !node.has(key) || node.get(key).isNull()) return null;
        String value = node.get(key).asText("");
        return value.isEmpty() ? null : value;
    }

    private static String join(JsonNode array) {
        if (array == null || !array.isArray() || array.size() == 0) return null;
        List<String> values = new ArrayList<>();
        for (JsonNode item : array) if (!item.asText("").isEmpty()) values.add(item.asText(""));
        return values.isEmpty() ? null : android.text.TextUtils.join(", ", values);
    }

    private static void add(Context context, List<TechDetails.Row> rows, String key, int labelRes, String value) {
        if (isEmpty(value)) return;
        rows.add(new TechDetails.Row(key, context.getString(labelRes), value.trim()));
    }

    private static void addSection(Context context, List<TechDetails.Section> sections, int titleRes,
                                   List<TechDetails.Row> rows) {
        if (!rows.isEmpty()) sections.add(new TechDetails.Section(context.getString(titleRes), rows));
    }
}
