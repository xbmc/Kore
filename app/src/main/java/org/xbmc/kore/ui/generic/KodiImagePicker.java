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
package org.xbmc.kore.ui.generic;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.xbmc.kore.R;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.GenericApiMethod;
import org.xbmc.kore.utils.ArtLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Picks an image: either from a list Kodi suggests (its scraped artwork) or by browsing Kodi's files.
 * Returns the Kodi path or URL, ready to be used as artwork.
 */
public final class KodiImagePicker {
    private KodiImagePicker() { }

    public interface Callback {
        void onPicked(String image);
    }

    private static final String[] IMAGE_EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp", ".gif", ".bmp", ".tbn"};

    private static final class Entry {
        final String label;
        final String path;
        final boolean folder;
        final boolean up;
        @Nullable final String thumb;

        Entry(String label, String path, boolean folder, boolean up, @Nullable String thumb) {
            this.label = label;
            this.path = path;
            this.folder = folder;
            this.up = up;
            this.thumb = thumb;
        }
    }

    /**
     * Browses Kodi's files for a picture
     * @param startFolder Where to start (e.g. the folder of the item being edited), null for the sources
     */
    public static void browse(Context context, @Nullable String startFolder, Callback callback) {
        new Browser(context, callback).open(startFolder);
    }

    /** Shows a list of images (e.g. Kodi's available art) with previews, the picked one's URL goes to callback */
    public static void choose(Context context, String title, List<String> urls, List<String> previews,
                              Callback callback) {
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < urls.size(); i++) {
            String preview = i < previews.size() && previews.get(i) != null ? previews.get(i) : urls.get(i);
            entries.add(new Entry(label(urls.get(i)), urls.get(i), false, false, preview));
        }
        final Adapter adapter = new Adapter(context, entries);
        final AlertDialog[] dialog = new AlertDialog[1];
        ListView list = new ListView(context);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            callback.onPicked(adapter.getItem(position).path);
            dialog[0].dismiss();
        });
        dialog[0] = new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setView(list)
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static String label(String url) {
        String s = url;
        if (s.startsWith("image://")) s = android.net.Uri.decode(s.substring(8));
        if (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        int slash = s.lastIndexOf('/');
        return slash >= 0 && slash < s.length() - 1 ? s.substring(slash + 1) : s;
    }

    public static boolean isImage(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        for (String ext : IMAGE_EXTENSIONS) if (p.endsWith(ext)) return true;
        return false;
    }

    /** "smb://host/share/a/b/" -> "smb://host/share/a/", null at the top */
    @Nullable
    public static String parentOf(@Nullable String path) {
        if (path == null) return null;
        String p = path;
        while (p.endsWith("/") || p.endsWith("\\")) p = p.substring(0, p.length() - 1);
        int cut = Math.max(p.lastIndexOf('/'), p.lastIndexOf('\\'));
        if (cut < 0) return null;
        String parent = p.substring(0, cut + 1);
        // "smb://" or "C:\" alone isn't a folder Kodi lists
        if (parent.endsWith("://") || parent.length() < 3) return null;
        return parent;
    }

    private static final class Browser {
        final Context context;
        final Callback callback;
        final Handler handler = new Handler(Looper.getMainLooper());
        final Adapter adapter;
        AlertDialog dialog;
        final TextView pathView;
        final ProgressBar progress;
        @Nullable String current;
        int request;

        Browser(Context context, Callback callback) {
            this.context = context;
            this.callback = callback;
            adapter = new Adapter(context, new ArrayList<>());

            LinearLayout root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            int pad = dp(context, 20);
            pathView = new TextView(context);
            pathView.setPadding(pad, dp(context, 4), pad, dp(context, 4));
            pathView.setSingleLine(true);
            pathView.setEllipsize(TextUtils.TruncateAt.START);
            root.addView(pathView);
            progress = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
            progress.setIndeterminate(true);
            root.addView(progress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                 ViewGroup.LayoutParams.WRAP_CONTENT));
            ListView list = new ListView(context);
            list.setAdapter(adapter);
            root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            list.setOnItemClickListener((parent, view, position, id) -> {
                Entry e = adapter.getItem(position);
                if (e == null) return;
                if (e.up) open(parentOf(current));
                else if (e.folder) open(e.path);
                else {
                    callback.onPicked(e.path);
                    dialog.dismiss();
                }
            });

            dialog = new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.image_from_kodi)
                    .setView(root)
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();
            dialog.show();
        }

        void open(@Nullable String folder) {
            final int myRequest = ++request;
            progress.setVisibility(View.VISIBLE);
            HostManager hostManager = HostManager.getInstance(context);
            if (folder == null) {
                current = null;
                pathView.setText(R.string.image_sources);
                // Every kind of source can hold pictures (covers next to the videos, etc.)
                final List<Entry> entries = new ArrayList<>();
                final int[] pending = {3};
                for (String media : new String[] {"pictures", "video", "music"}) {
                    new GenericApiMethod("Files.GetSources").param("media", media)
                            .execute(hostManager.getConnection(), new ApiCallback<JsonNode>() {
                                @Override
                                public void onSuccess(JsonNode result) {
                                    for (JsonNode s : result.path("sources")) {
                                        String file = s.path("file").asText("");
                                        if (file.isEmpty() || file.startsWith("addons://")) continue;
                                        boolean dupe = false;
                                        for (Entry e : entries) if (e.path.equals(file)) dupe = true;
                                        if (!dupe) entries.add(new Entry(s.path("label").asText(file), file,
                                                                         true, false, null));
                                    }
                                    finish();
                                }

                                @Override
                                public void onError(int errorCode, String description) { finish(); }

                                void finish() {
                                    if (--pending[0] > 0 || myRequest != request) return;
                                    progress.setVisibility(View.GONE);
                                    adapter.clear();
                                    adapter.addAll(entries);
                                }
                            }, handler);
                }
                return;
            }
            new GenericApiMethod("Files.GetDirectory").param("directory", folder).param("media", "files")
                    .params("properties", "file", "mimetype")
                    .execute(hostManager.getConnection(), new ApiCallback<JsonNode>() {
                        @Override
                        public void onSuccess(JsonNode result) {
                            if (myRequest != request) return;
                            current = folder;
                            pathView.setText(folder);
                            progress.setVisibility(View.GONE);
                            List<Entry> folders = new ArrayList<>(), images = new ArrayList<>();
                            for (JsonNode f : result.path("files")) {
                                String file = f.path("file").asText("");
                                String label = f.path("label").asText(file);
                                if ("directory".equals(f.path("filetype").asText())) {
                                    folders.add(new Entry(label, file, true, false, null));
                                } else if (f.path("mimetype").asText("").startsWith("image/") || isImage(file)) {
                                    images.add(new Entry(label, file, false, false, file));
                                }
                            }
                            adapter.clear();
                            adapter.add(new Entry("..", "", true, true, null));
                            // Pictures first: usually that's what's wanted, in the folder being edited
                            adapter.addAll(images);
                            adapter.addAll(folders);
                        }

                        @Override
                        public void onError(int errorCode, String description) {
                            if (myRequest != request) return;
                            // Above a source's top folder, or gone: back to the sources
                            if (folder != null) open(null);
                        }
                    }, handler);
        }
    }

    private static final class Adapter extends ArrayAdapter<Entry> {
        Adapter(Context context, List<Entry> entries) {
            super(context, 0, entries);
        }

        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            Context context = getContext();
            LinearLayout row;
            ImageView image;
            TextView text;
            if (convertView instanceof LinearLayout) {
                row = (LinearLayout) convertView;
                image = (ImageView) row.getChildAt(0);
                text = (TextView) row.getChildAt(1);
            } else {
                row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                int pad = dp(context, 20);
                row.setPadding(pad, dp(context, 6), pad, dp(context, 6));
                row.setMinimumHeight(dp(context, 56));
                image = new ImageView(context);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                row.addView(image, new LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)));
                text = new TextView(context);
                text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                text.setMaxLines(2);
                text.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMarginStart(dp(context, 16));
                row.addView(text, lp);
            }
            Entry e = getItem(position);
            if (e == null) return row;
            text.setText(e.label);
            HostManager hostManager = HostManager.getInstance(context);
            hostManager.getPicasso().cancelRequest(image);
            if (e.thumb != null) {
                image.setImageTintList(null);
                ArtLoader.loadKodiArt(context, image, e.thumb, dp(context, 96));
            } else {
                image.setImageResource(R.drawable.ic_round_folder_24);
                image.setScaleType(ImageView.ScaleType.CENTER);
                image.setImageTintList(text.getTextColors());
                return row;
            }
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            return row;
        }
    }

    private static int dp(Context context, int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                                               context.getResources().getDisplayMetrics());
    }
}
