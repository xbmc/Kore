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
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.xbmc.kore.R;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.GenericApiMethod;
import org.xbmc.kore.jsonrpc.method.Files;
import org.xbmc.kore.service.library.LibrarySyncService;
import org.xbmc.kore.utils.ArtLoader;
import org.xbmc.kore.utils.LibraryText;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Edits an item of Kodi's library (movie, episode, music video, song): the main text fields and the artwork.
 * Kodi keeps the changes until the item is refreshed from its scraper or .nfo.
 */
public final class LibraryEditor {
    private LibraryEditor() { }

    private static final Handler handler = new Handler(Looper.getMainLooper());

    /** How a field is shown and sent */
    enum FieldType { TEXT, LONG_TEXT, NUMBER, LIST, DATE }

    static final class Field {
        final String key;
        @StringRes final int label;
        final FieldType type;

        Field(String key, @StringRes int label, FieldType type) {
            this.key = key;
            this.label = label;
            this.type = type;
        }
    }

    /** One kind of library item and the JSON-RPC methods for it */
    static final class Kind {
        final String library, getMethod, setMethod, idKey, resultKey;
        final boolean availableArt;
        final Field[] fields;
        final String[] art;

        Kind(String library, String item, String idKey, String resultKey, boolean availableArt, Field[] fields,
             String... art) {
            this.library = library;
            this.getMethod = library + ".Get" + item + "Details";
            this.setMethod = library + ".Set" + item + "Details";
            this.idKey = idKey;
            this.resultKey = resultKey;
            this.availableArt = availableArt;
            this.fields = fields;
            this.art = art;
        }

        String[] properties() {
            List<String> p = new ArrayList<>();
            for (Field f : fields) p.add(f.key);
            p.add("art");
            // To refresh just that show in Kore's copy of the library
            if ("episodeid".equals(idKey)) p.add("tvshowid");
            return p.toArray(new String[0]);
        }
    }

    private static final Field TITLE = new Field("title", R.string.edit_title, FieldType.TEXT);
    private static final Field YEAR = new Field("year", R.string.edit_year, FieldType.NUMBER);
    private static final Field GENRE = new Field("genre", R.string.edit_genre, FieldType.LIST);
    private static final Field PLOT = new Field("plot", R.string.edit_plot, FieldType.LONG_TEXT);
    private static final Field ARTIST = new Field("artist", R.string.edit_artist, FieldType.LIST);

    static final Kind MOVIE = new Kind("VideoLibrary", "Movie", "movieid", "moviedetails", true, new Field[] {
            TITLE, new Field("originaltitle", R.string.edit_original_title, FieldType.TEXT),
            YEAR, GENRE, new Field("tagline", R.string.edit_tagline, FieldType.TEXT), PLOT},
            "poster", "fanart", "clearlogo");
    static final Kind EPISODE = new Kind("VideoLibrary", "Episode", "episodeid", "episodedetails", true, new Field[] {
            TITLE, new Field("season", R.string.edit_season, FieldType.NUMBER),
            new Field("episode", R.string.edit_episode, FieldType.NUMBER),
            new Field("firstaired", R.string.edit_first_aired, FieldType.DATE), PLOT},
            "thumb");
    static final Kind MUSIC_VIDEO = new Kind("VideoLibrary", "MusicVideo", "musicvideoid", "musicvideodetails", true,
            new Field[] {TITLE, ARTIST, new Field("album", R.string.edit_album, FieldType.TEXT), YEAR, GENRE, PLOT},
            "thumb", "poster", "fanart");
    static final Kind SONG = new Kind("AudioLibrary", "Song", "songid", "songdetails", false, new Field[] {
            TITLE, ARTIST, YEAR, GENRE, new Field("track", R.string.edit_track, FieldType.NUMBER),
            new Field("comment", R.string.edit_comment, FieldType.LONG_TEXT)},
            "thumb");

    @Nullable
    static Kind kindFor(String type) {
        if (type == null) return null;
        switch (type) {
            case "movie": return MOVIE;
            case "episode": return EPISODE;
            case "musicvideo": return MUSIC_VIDEO;
            case "song": return SONG;
            default: return null;
        }
    }

    /**
     * Finds the file in Kodi's library and opens the editor, or says it isn't in the library
     * @param filesMediaType Files tab media type (video/music)
     */
    public static void editFile(final Context context, final String file, String filesMediaType) {
        editFile(context, file, filesMediaType, null);
    }

    /**
     * @param onSaved Called after Kodi saved a change (e.g. to reload the list the item is shown in)
     */
    public static void editFile(final Context context, final String file, String filesMediaType,
                                @Nullable final Runnable onSaved) {
        String media = Files.Media.MUSIC.equalsIgnoreCase(filesMediaType) ? Files.Media.MUSIC : Files.Media.VIDEO;
        new GenericApiMethod("Files.GetFileDetails").param("file", file).param("media", media).params("properties", "title")
                .execute(HostManager.getInstance(context).getConnection(), new ApiCallback<JsonNode>() {
                    @Override
                    public void onSuccess(JsonNode result) {
                        JsonNode details = result.path("filedetails");
                        Kind kind = kindFor(details.path("type").asText(null));
                        int id = details.path("id").asInt(-1);
                        if (kind == null || id <= 0) {
                            Toast.makeText(context, R.string.edit_not_in_library, Toast.LENGTH_LONG).show();
                            return;
                        }
                        load(context, kind, id, KodiImagePicker.parentOf(file), onSaved);
                    }

                    @Override
                    public void onError(int errorCode, String description) {
                        Toast.makeText(context, R.string.edit_not_in_library, Toast.LENGTH_LONG).show();
                    }
                }, handler);
    }

    private static void load(final Context context, final Kind kind, final int id, @Nullable final String folder,
                             @Nullable final Runnable onSaved) {
        new GenericApiMethod(kind.getMethod).param(kind.idKey, id).params("properties", kind.properties())
                .execute(HostManager.getInstance(context).getConnection(), new ApiCallback<JsonNode>() {
                    @Override
                    public void onSuccess(JsonNode result) {
                        new Editor(context, kind, id, folder, result.path(kind.resultKey), onSaved).show();
                    }

                    @Override
                    public void onError(int errorCode, String description) {
                        Toast.makeText(context, context.getString(R.string.library_error, description),
                                       Toast.LENGTH_LONG).show();
                    }
                }, handler);
    }

    private static final class Editor {
        final Context context;
        final Kind kind;
        final int id;
        @Nullable final String folder;
        final JsonNode details;
        final Map<Field, String> original = new LinkedHashMap<>();
        final Map<Field, EditText> inputs = new LinkedHashMap<>();
        /** Art type -> new value; a null value removes that art */
        final Map<String, String> artChanges = new LinkedHashMap<>();
        final Map<String, ImageView> artViews = new LinkedHashMap<>();
        @Nullable final Runnable onSaved;

        Editor(Context context, Kind kind, int id, @Nullable String folder, JsonNode details,
               @Nullable Runnable onSaved) {
            this.context = context;
            this.kind = kind;
            this.id = id;
            this.folder = folder;
            this.details = details;
            this.onSaved = onSaved;
        }

        void show() {
            LinearLayout content = new LinearLayout(context);
            content.setOrientation(LinearLayout.VERTICAL);
            int pad = dp(24);
            content.setPadding(pad, dp(8), pad, dp(8));

            for (Field f : kind.fields) {
                String value = LibraryText.display(details.get(f.key), f.type == FieldType.NUMBER);
                original.put(f, value);
                TextInputLayout layout = new TextInputLayout(context);
                layout.setHint(context.getString(f.label));
                TextInputEditText input = new TextInputEditText(layout.getContext());
                switch (f.type) {
                    case NUMBER:
                        input.setInputType(InputType.TYPE_CLASS_NUMBER);
                        break;
                    case DATE:
                        input.setInputType(InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_DATE);
                        layout.setPlaceholderText("YYYY-MM-DD");
                        break;
                    case LONG_TEXT:
                        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE |
                                           InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
                        input.setMaxLines(6);
                        break;
                    case LIST:
                        layout.setHelperText(context.getString(R.string.edit_list_hint));
                        // fall through
                    default:
                        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
                        input.setSingleLine(true);
                }
                input.setText(value);
                layout.addView(input);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(8);
                content.addView(layout, lp);
                inputs.put(f, input);
            }

            TextView artHeader = new TextView(context);
            artHeader.setText(R.string.edit_artwork);
            artHeader.setTextColor(resolveColor(R.attr.colorPrimary));
            artHeader.setPadding(0, dp(20), 0, dp(4));
            content.addView(artHeader);

            JsonNode art = details.path("art");
            Set<String> artTypes = new LinkedHashSet<>();
            for (String a : kind.art) artTypes.add(a);
            // Plus whatever else the item has (but not what it inherits, like "tvshow.poster")
            Iterator<String> names = art.fieldNames();
            while (names.hasNext()) {
                String name = names.next();
                if (!name.contains(".")) artTypes.add(name);
            }
            for (String type : artTypes) content.addView(artRow(type, art.path(type).asText(null)));

            TextView note = new TextView(context);
            note.setText(R.string.edit_note);
            note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            note.setTextColor(resolveColor(R.attr.colorOnSurfaceVariant));
            note.setPadding(0, dp(12), 0, 0);
            content.addView(note);

            ScrollView scroll = new ScrollView(context);
            scroll.addView(content);

            new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.edit_dialog_title)
                    .setView(scroll)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.edit_save, (d, w) -> save())
                    .show();
        }

        View artRow(final String type, @Nullable String current) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(6), 0, dp(6));
            TypedValue ripple = new TypedValue();
            if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)) {
                row.setBackgroundResource(ripple.resourceId);
            }

            FrameLayout frame = new FrameLayout(context);
            frame.setBackgroundColor(resolveColor(R.attr.colorSurfaceVariant));
            ImageView image = new ImageView(context);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            frame.addView(image, new FrameLayout.LayoutParams(dp(72), dp(72)));
            row.addView(frame, new LinearLayout.LayoutParams(dp(72), dp(72)));
            artViews.put(type, image);
            showArt(type, current);

            TextView label = new TextView(context);
            label.setText(artLabel(context, type));
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginStart(dp(16));
            row.addView(label, lp);

            row.setOnClickListener(v -> chooseArt(type));
            return row;
        }

        void showArt(String type, @Nullable String value) {
            ImageView view = artViews.get(type);
            if (view == null) return;
            if (TextUtils.isEmpty(value)) {
                HostManager.getInstance(context).getPicasso().cancelRequest(view);
                view.setImageResource(R.drawable.ic_round_image_24);
                view.setScaleType(ImageView.ScaleType.CENTER);
                view.setImageTintList(android.content.res.ColorStateList.valueOf(resolveColor(R.attr.colorOnSurfaceVariant)));
            } else {
                view.setImageTintList(null);
                view.setScaleType(ImageView.ScaleType.FIT_CENTER);
                ArtLoader.loadKodiArt(context, view, value, dp(144));
            }
        }

        String currentArt(String type) {
            if (artChanges.containsKey(type)) return artChanges.get(type);
            return details.path("art").path(type).asText(null);
        }

        void setArt(String type, @Nullable String value) {
            artChanges.put(type, value);
            showArt(type, value);
        }

        void chooseArt(final String type) {
            final List<String> labels = new ArrayList<>();
            final List<Runnable> actions = new ArrayList<>();
            if (kind.availableArt) {
                labels.add(context.getString(R.string.art_suggestions));
                actions.add(() -> suggestions(type));
            }
            labels.add(context.getString(R.string.image_from_kodi));
            actions.add(() -> KodiImagePicker.browse(context, folder, image -> setArt(type, image)));
            labels.add(context.getString(R.string.image_url));
            actions.add(() -> askUrl(type));
            if (!TextUtils.isEmpty(currentArt(type))) {
                labels.add(context.getString(R.string.image_remove));
                actions.add(() -> setArt(type, null));
            }
            new MaterialAlertDialogBuilder(context)
                    .setTitle(artLabel(context, type))
                    .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                    .show();
        }

        void suggestions(final String type) {
            ObjectNode item = GenericApiMethod.object();
            item.put(kind.idKey, id);
            new GenericApiMethod(kind.library + ".GetAvailableArt").param("item", item).param("arttype", type)
                    .execute(HostManager.getInstance(context).getConnection(), new ApiCallback<JsonNode>() {
                        @Override
                        public void onSuccess(JsonNode result) {
                            List<String> urls = new ArrayList<>(), previews = new ArrayList<>();
                            for (JsonNode a : result.path("availableart")) {
                                String url = a.path("url").asText("");
                                if (url.isEmpty()) continue;
                                urls.add(url);
                                previews.add(a.path("previewurl").asText(null));
                            }
                            if (urls.isEmpty()) {
                                Toast.makeText(context, R.string.art_no_suggestions, Toast.LENGTH_SHORT).show();
                                return;
                            }
                            KodiImagePicker.choose(context, artLabel(context, type), urls, previews,
                                                   image -> setArt(type, image));
                        }

                        @Override
                        public void onError(int errorCode, String description) {
                            Toast.makeText(context, R.string.art_no_suggestions, Toast.LENGTH_SHORT).show();
                        }
                    }, handler);
        }

        void askUrl(final String type) {
            TextInputLayout layout = new TextInputLayout(context);
            layout.setHint(context.getString(R.string.image_url_hint));
            TextInputEditText input = new TextInputEditText(layout.getContext());
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
            input.setSingleLine(true);
            layout.addView(input);
            FrameLayout frame = new FrameLayout(context);
            frame.setPadding(dp(24), dp(8), dp(24), 0);
            frame.addView(layout);
            new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.image_url)
                    .setView(frame)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        String url = input.getText() == null ? "" : input.getText().toString().trim();
                        if (!url.isEmpty()) setArt(type, url);
                    })
                    .show();
        }

        void save() {
            GenericApiMethod set = new GenericApiMethod(kind.setMethod).param(kind.idKey, id);
            boolean changed = false;
            for (Map.Entry<Field, EditText> e : inputs.entrySet()) {
                Field f = e.getKey();
                String text = e.getValue().getText() == null ? "" : e.getValue().getText().toString().trim();
                if (text.equals(original.get(f))) continue;
                changed = true;
                switch (f.type) {
                    case NUMBER:
                        int number = 0;
                        try {
                            if (!text.isEmpty()) number = Integer.parseInt(text);
                        } catch (NumberFormatException ignored) { }
                        set.param(f.key, number);
                        break;
                    case LIST:
                        ArrayNode array = GenericApiMethod.array();
                        for (String p : LibraryText.splitList(text)) array.add(p);
                        set.param(f.key, array);
                        break;
                    default:
                        set.param(f.key, text);
                }
            }
            if (!artChanges.isEmpty()) {
                ObjectNode art = GenericApiMethod.object();
                for (Map.Entry<String, String> e : artChanges.entrySet()) {
                    if (e.getValue() == null) art.putNull(e.getKey());
                    else art.put(e.getKey(), e.getValue());
                }
                set.param("art", art);
                changed = true;
            }
            if (!changed) return;
            final Context app = context.getApplicationContext();
            set.execute(HostManager.getInstance(context).getConnection(), new ApiCallback<JsonNode>() {
                @Override
                public void onSuccess(JsonNode result) {
                    Toast.makeText(app, R.string.edit_saved, Toast.LENGTH_SHORT).show();
                    if (onSaved != null) onSaved.run();
                    syncLocalCopy(app, kind, id, details.path("tvshowid").asInt(-1));
                }

                @Override
                public void onError(int errorCode, String description) {
                    Toast.makeText(app, app.getString(R.string.library_error, description), Toast.LENGTH_LONG).show();
                }
            }, handler);
        }

        int dp(int value) {
            return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                                                   context.getResources().getDisplayMetrics());
        }

        int resolveColor(int attr) {
            TypedValue tv = new TypedValue();
            if (!context.getTheme().resolveAttribute(attr, tv, true)) return 0xFF808080;
            return tv.resourceId != 0 ? context.getColor(tv.resourceId) : tv.data;
        }
    }

    private static Runnable pendingSync;

    /**
     * Refreshes Kore's own copy of the library (Movies, TV shows, Music, Music videos sections) for what was
     * edited, a few seconds later so several edits in a row make one refresh
     */
    private static void syncLocalCopy(final Context app, Kind kind, int id, int tvShowId) {
        final Intent sync = new Intent(app, LibrarySyncService.class);
        if (kind == MOVIE) {
            sync.putExtra(LibrarySyncService.SYNC_SINGLE_MOVIE, true);
            sync.putExtra(LibrarySyncService.SYNC_MOVIEID, id);
        } else if (kind == EPISODE && tvShowId > 0) {
            sync.putExtra(LibrarySyncService.SYNC_SINGLE_TVSHOW, true);
            sync.putExtra(LibrarySyncService.SYNC_TVSHOWID, tvShowId);
        } else if (kind == EPISODE) {
            sync.putExtra(LibrarySyncService.SYNC_ALL_TVSHOWS, true);
        } else if (kind == MUSIC_VIDEO) {
            sync.putExtra(LibrarySyncService.SYNC_ALL_MUSIC_VIDEOS, true);
        } else {
            sync.putExtra(LibrarySyncService.SYNC_ALL_MUSIC, true);
        }
        Bundle params = new Bundle();
        params.putBoolean(LibrarySyncService.SILENT_SYNC, true);
        sync.putExtra(LibrarySyncService.SYNC_ITEM_PARAMS, params);
        if (pendingSync != null) handler.removeCallbacks(pendingSync);
        pendingSync = () -> {
            pendingSync = null;
            try {
                app.startService(sync);
            } catch (IllegalStateException ignored) {
                // App in the background: the sections refresh on their next pull to refresh
            }
        };
        handler.postDelayed(pendingSync, 4000);
    }

    public static String artLabel(Context context, String type) {
        switch (type) {
            case "poster": return context.getString(R.string.art_poster);
            case "fanart": return context.getString(R.string.art_fanart);
            case "thumb": return context.getString(R.string.art_thumb);
            case "clearlogo": return context.getString(R.string.art_clearlogo);
            case "banner": return context.getString(R.string.art_banner);
            case "landscape": return context.getString(R.string.art_landscape);
            default: return type;
        }
    }
}
