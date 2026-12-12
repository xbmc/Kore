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
package org.xbmc.kore.ui.sections.file;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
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
import org.xbmc.kore.jsonrpc.method.Files;
import org.xbmc.kore.ui.generic.KodiImagePicker;
import org.xbmc.kore.ui.generic.LibraryEditor;
import org.xbmc.kore.utils.ArtLoader;
import org.xbmc.kore.utils.KodiImageUrl;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * "Picture in lists": which picture one file shows in Kore's lists, as an exception to the previews setting.
 * Offers, each with a preview: the setting's choice, a frame of the video (or the cover in a music file), the
 * pictures next to it made for it (thumb, poster, fanart...), Kodi's library artwork for it, or any other picture
 * on Kodi. Nothing is downloaded or copied: the choice is kept as a Kodi picture address.
 */
public final class ListPictureChooser {
    private ListPictureChooser() { }

    private static final Handler handler = new Handler(Looper.getMainLooper());

    private static final class Option {
        final String label;
        /** null: back to the previews setting; "" : pick another picture */
        @Nullable final String url;
        @Nullable final String preview;

        Option(String label, @Nullable String url, @Nullable String preview) {
            this.label = label;
            this.url = url;
            this.preview = preview;
        }
    }

    /**
     * @param file The file
     * @param defaultArt What the list shows for it without an exception (the previews setting's choice)
     * @param mediaType Files tab media type (video / music)
     * @param onChanged Called after the choice changed, to redraw the list
     */
    public static void show(final Context context, final String file, @Nullable String defaultArt, String title,
                            String mediaType, final Runnable onChanged) {
        final HostManager hostManager = HostManager.getInstance(context);
        if (hostManager.getHostInfo() == null) return;
        final int hostId = hostManager.getHostInfo().getId();
        final String current = FolderArt.get(context, hostId, file);
        final boolean music = Files.Media.MUSIC.equalsIgnoreCase(mediaType);

        final List<Option> options = new ArrayList<>();
        options.add(new Option(context.getString(R.string.list_picture_default), null, defaultArt));
        String frame = KodiImageUrl.fromFile(file, music ? KodiImageUrl.TYPE_MUSIC : KodiImageUrl.TYPE_VIDEO);
        if (frame != null) {
            options.add(new Option(context.getString(music ? R.string.list_picture_cover : R.string.list_picture_frame),
                                   frame, frame));
        }
        final Adapter adapter = new Adapter(context, options, current);
        if (current != null && !current.equals(frame) && !ArtLoader.isLocal(current)) {
            // Picked earlier from elsewhere on Kodi: keep it on the list, so it can be seen
            adapter.add(new Option(context.getString(R.string.list_picture_picked), current, current));
        }
        final String other = context.getString(R.string.list_picture_other);
        adapter.add(new Option(other, "", null));

        final AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(context.getString(R.string.list_picture_title, title))
                .setAdapter(adapter, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.getListView().setOnItemClickListener((parent, view, position, id) -> {
            Option o = adapter.getItem(position);
            if (o == null) return;
            dialog.dismiss();
            if (o.url == null) {
                if (current != null) FolderArt.remove(context, hostId, file);
            } else if (o.url.isEmpty()) {
                KodiImagePicker.browse(context, parentOf(file), image -> {
                    FolderArt.setKodiImage(context.getApplicationContext(), hostId, file, image);
                    onChanged.run();
                });
                return;
            } else {
                FolderArt.setUrl(context, hostId, file, o.url);
            }
            onChanged.run();
        });
        dialog.show();

        // The pictures next to the file that were made for it
        final String folder = parentOf(file);
        if (folder != null) {
            new GenericApiMethod("Files.GetDirectory").param("directory", folder).param("media", Files.Media.PICTURES)
                    .params("properties", "file")
                    .execute(hostManager.getConnection(), new ApiCallback<JsonNode>() {
                        @Override
                        public void onSuccess(JsonNode result) {
                            String base = baseOf(file);
                            List<String> own = new ArrayList<>();
                            for (JsonNode f : result.path("files")) {
                                String path = f.path("file").asText("");
                                if ("directory".equals(f.path("filetype").asText())) continue;
                                String name = PreviewArt.lastSegment(path).toLowerCase(Locale.ROOT);
                                if (name.startsWith(base + "-") || name.startsWith(base + ".")) own.add(path);
                            }
                            // thumb, landscape, poster first, as in the previews setting
                            java.util.Collections.sort(own, (a, b) -> rank(a, base) - rank(b, base));
                            for (String path : own) {
                                String url = KodiImageUrl.fromFile(path, KodiImageUrl.TYPE_PICTURE);
                                String label = PreviewArt.lastSegment(path).substring(Math.min(base.length(),
                                        PreviewArt.lastSegment(path).length())).replaceFirst("^[-.]", "");
                                adapter.addBeforeLast(new Option(context.getString(R.string.list_picture_file, label),
                                                                 url, url));
                            }
                        }

                        @Override
                        public void onError(int errorCode, String description) { }
                    }, handler);
        }

        // Kodi's library artwork for it
        new GenericApiMethod("Files.GetFileDetails").param("file", file).param("media", music ? Files.Media.MUSIC : Files.Media.VIDEO)
                .params("properties", "art")
                .execute(hostManager.getConnection(), new ApiCallback<JsonNode>() {
                    @Override
                    public void onSuccess(JsonNode result) {
                        JsonNode art = result.path("filedetails").path("art");
                        Iterator<String> types = art.fieldNames();
                        while (types.hasNext()) {
                            String type = types.next();
                            String url = art.path(type).asText("");
                            if (url.isEmpty() || adapter.hasUrl(url)) continue;
                            String label = type.contains(".") ? type : LibraryEditor.artLabel(context, type);
                            adapter.addBeforeLast(new Option(context.getString(R.string.list_picture_library, label),
                                                             url, url));
                        }
                    }

                    @Override
                    public void onError(int errorCode, String description) { }
                }, handler);
    }

    private static int rank(String path, String base) {
        String rest = PreviewArt.lastSegment(path).toLowerCase(Locale.ROOT).substring(base.length());
        for (int i = 0; i < PreviewArt.OWN_SUFFIXES.length; i++) {
            if (rest.equals(PreviewArt.OWN_SUFFIXES[i])) return i;
        }
        return PreviewArt.OWN_SUFFIXES.length;
    }

    private static String baseOf(String file) {
        return PreviewArt.withoutExtension(PreviewArt.lastSegment(file)).toLowerCase(Locale.ROOT);
    }

    @Nullable
    private static String parentOf(String path) {
        int cut = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return cut > 0 ? path.substring(0, cut + 1) : null;
    }

    private static final class Adapter extends ArrayAdapter<Option> {
        @Nullable private final String current;

        Adapter(Context context, List<Option> options, @Nullable String current) {
            super(context, 0, options);
            this.current = current;
        }

        boolean hasUrl(String url) {
            for (int i = 0; i < getCount(); i++) {
                Option o = getItem(i);
                if (o != null && url.equals(o.url)) return true;
            }
            return false;
        }

        /** Keeps "another picture" last */
        void addBeforeLast(Option option) {
            if (option.url != null && hasUrl(option.url)) return;
            insert(option, Math.max(0, getCount() - 1));
        }

        private boolean isCurrent(Option o) {
            if (o.url == null) return current == null;
            return !o.url.isEmpty() && o.url.equals(current);
        }

        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            Context context = getContext();
            LinearLayout row;
            ImageView image;
            TextView label, note;
            if (convertView instanceof LinearLayout) {
                row = (LinearLayout) convertView;
                image = (ImageView) ((FrameLayout) row.getChildAt(0)).getChildAt(0);
                LinearLayout texts = (LinearLayout) row.getChildAt(1);
                label = (TextView) texts.getChildAt(0);
                note = (TextView) texts.getChildAt(1);
            } else {
                row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                int pad = dp(context, 20);
                row.setPadding(pad, dp(context, 8), pad, dp(context, 8));

                FrameLayout frame = new FrameLayout(context);
                frame.setBackgroundColor(resolveColor(context, R.attr.colorSurfaceVariant));
                image = new ImageView(context);
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                frame.addView(image, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                  ViewGroup.LayoutParams.MATCH_PARENT));
                // Big enough to see what it is: 16:9, like a video
                row.addView(frame, new LinearLayout.LayoutParams(dp(context, 128), dp(context, 72)));

                LinearLayout texts = new LinearLayout(context);
                texts.setOrientation(LinearLayout.VERTICAL);
                label = new TextView(context);
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                label.setMaxLines(2);
                label.setEllipsize(TextUtils.TruncateAt.END);
                texts.addView(label);
                note = new TextView(context);
                note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                note.setTextColor(resolveColor(context, R.attr.colorPrimary));
                note.setText(R.string.list_picture_current);
                texts.addView(note);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMarginStart(dp(context, 16));
                row.addView(texts, lp);
            }
            Option o = getItem(position);
            if (o == null) return row;
            label.setText(o.label);
            note.setVisibility(isCurrent(o) ? View.VISIBLE : View.GONE);
            HostManager hostManager = HostManager.getInstance(context);
            hostManager.getPicasso().cancelRequest(image);
            if (o.preview != null && !o.preview.isEmpty()) {
                image.setImageTintList(null);
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                if (ArtLoader.isLocal(o.preview)) {
                    ArtLoader.load(context, hostManager, o.preview, "", image, dp(context, 256), dp(context, 144));
                } else {
                    ArtLoader.loadKodiArt(context, image, o.preview, dp(context, 256));
                }
            } else {
                image.setScaleType(ImageView.ScaleType.CENTER);
                image.setImageResource(o.url != null && o.url.isEmpty() ? R.drawable.ic_round_folder_24 :
                                       R.drawable.ic_round_image_24);
                image.setImageTintList(android.content.res.ColorStateList.valueOf(
                        resolveColor(context, R.attr.colorOnSurfaceVariant)));
            }
            return row;
        }
    }

    private static int dp(Context context, int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                                               context.getResources().getDisplayMetrics());
    }

    private static int resolveColor(Context context, int attr) {
        TypedValue tv = new TypedValue();
        if (!context.getTheme().resolveAttribute(attr, tv, true)) return 0xFF808080;
        return tv.resourceId != 0 ? context.getColor(tv.resourceId) : tv.data;
    }
}
