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
package org.xbmc.kore.ui.sections.playlists;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.widget.FrameLayout;
import android.widget.Toast;
import androidx.annotation.Nullable;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.xbmc.kore.R;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.GenericApiMethod;
import org.xbmc.kore.jsonrpc.method.Files;
import org.xbmc.kore.utils.LibraryUpdater;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * "Add to playlist": puts a music video or film on Kore playlists (or takes it off), offering to add the file to
 * Kodi's library first when it isn't there yet
 */
public final class PlaylistChooser {
    private PlaylistChooser() { }

    private static final Handler handler = new Handler(Looper.getMainLooper());

    /**
     * From a file, wherever it's listed
     * @param libraryType What the listing said the file is in Kodi's library, or null if unknown / not in it
     * @param folder The file's folder, to update the library from if needed (null: worked out from the path)
     * @param onChanged Called after the file's playlists changed, or after it was added to the library
     */
    public static void forFile(final Context context, final String file, @Nullable String libraryType, int libraryId,
                               @Nullable String title, @Nullable String folder, @Nullable final Runnable onChanged) {
        final String name = !TextUtils.isEmpty(title) ? title : fileName(file);
        if (libraryType != null && libraryId > 0) {
            forItem(context, libraryType, libraryId, name, onChanged);
            return;
        }
        final String scanFolder = folder != null ? folder : parentOf(file);
        lookUp(context, file, (type, id) -> {
            if (type != null && id > 0) {
                forItem(context, type, id, name, onChanged);
            } else {
                offerLibraryAdd(context, file, name, scanFolder, onChanged);
            }
        });
    }

    private interface Found {
        void onFound(@Nullable String libraryType, int id);
    }

    /** Asks Kodi whether the file is in its video library */
    private static void lookUp(Context context, String file, final Found found) {
        new GenericApiMethod("Files.GetFileDetails").param("file", file).param("media", Files.Media.VIDEO)
                .params("properties", "title")
                .execute(HostManager.getInstance(context).getConnection(), new ApiCallback<JsonNode>() {
                    @Override
                    public void onSuccess(JsonNode result) {
                        JsonNode d = result.path("filedetails");
                        String type = d.path("type").asText(null);
                        int id = d.path("id").asInt(-1);
                        found.onFound("unknown".equals(type) ? null : type, id);
                    }

                    @Override
                    public void onError(int errorCode, String description) { found.onFound(null, -1); }
                }, handler);
    }

    private static void offerLibraryAdd(final Context context, final String file, final String name,
                                        @Nullable final String folder, @Nullable final Runnable onChanged) {
        if (folder == null) {
            explainContentType(context);
            return;
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.playlist_not_in_library_title)
                .setMessage(R.string.playlist_not_in_library)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.menu_add_to_library, (d, w) ->
                        addToLibrary(context, file, folder, () -> forFile(context, file, null, -1, name, folder, onChanged),
                                     onChanged))
                .show();
    }

    /**
     * Updates the library from the file's folder; once Kodi is done, calls inLibrary if the file made it in, or
     * explains why not
     */
    public static void addToLibrary(final Context context, final String file, final String folder,
                                    @Nullable final Runnable inLibrary, @Nullable final Runnable afterScan) {
        LibraryUpdater.scanThen(context, Files.Media.VIDEO, folder, () -> {
            if (afterScan != null) afterScan.run();
            lookUp(context, file, (type, id) -> {
                if (type != null && id > 0) {
                    Toast.makeText(context.getApplicationContext(), R.string.library_added, Toast.LENGTH_SHORT).show();
                    try {
                        if (inLibrary != null) inLibrary.run();
                    } catch (RuntimeException e) {
                        // The screen it was asked from is gone
                    }
                } else {
                    explainContentType(context);
                }
            });
        });
    }

    private static void explainContentType(Context context) {
        try {
            new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.library_not_added_title)
                    .setMessage(R.string.library_not_added)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
        } catch (RuntimeException e) {
            // The screen is gone (the update took a while): a toast still gets the message across
            Toast.makeText(context.getApplicationContext(), R.string.library_not_added, Toast.LENGTH_LONG).show();
        }
    }

    /** For an item already in the library */
    public static void forItem(final Context context, final String libraryType, final int id, final String title,
                               @Nullable final Runnable onChanged) {
        if (!TagPlaylists.supports(libraryType)) {
            Toast.makeText(context, R.string.playlist_unsupported, Toast.LENGTH_LONG).show();
            return;
        }
        final AtomicReference<List<String>> names = new AtomicReference<>();
        final AtomicReference<List<String>> tags = new AtomicReference<>();
        final int[] left = {2};
        final Runnable both = () -> {
            if (--left[0] > 0) return;
            if (tags.get() == null) {
                Toast.makeText(context, R.string.playlist_error, Toast.LENGTH_LONG).show();
                return;
            }
            Set<String> current = new LinkedHashSet<>();
            for (String t : tags.get()) if (TagPlaylists.isPlaylistTag(t)) current.add(TagPlaylists.nameOf(t));
            List<String> all = new ArrayList<>(names.get() != null ? names.get() : new ArrayList<>());
            for (String c : current) if (!all.contains(c)) all.add(c);
            if (all.isEmpty()) {
                askName(context, null, newName ->
                        show(context, libraryType, id, title, tags.get(), current, listOf(newName), newName, onChanged));
            } else {
                show(context, libraryType, id, title, tags.get(), current, all, null, onChanged);
            }
        };
        TagPlaylists.names(context, (result, error) -> {
            names.set(result);
            both.run();
        });
        TagPlaylists.itemTags(context, libraryType, id, (result, error) -> {
            tags.set(result);
            both.run();
        });
    }

    private static List<String> listOf(String name) {
        List<String> l = new ArrayList<>();
        l.add(name);
        return l;
    }

    /** The checklist of playlists, the item's current ones ticked */
    private static void show(final Context context, final String libraryType, final int id, final String title,
                             final List<String> itemTags, final Set<String> current, final List<String> names,
                             @Nullable final String preChecked, @Nullable final Runnable onChanged) {
        final String[] labels = names.toArray(new String[0]);
        final boolean[] checked = new boolean[labels.length];
        for (int i = 0; i < labels.length; i++) {
            checked[i] = current.contains(labels[i]) || labels[i].equals(preChecked);
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(context.getString(R.string.playlist_choose_title, title))
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setNeutralButton(R.string.playlist_new, (d, w) ->
                        askName(context, names, newName -> {
                            List<String> more = new ArrayList<>(names);
                            // Keep what was ticked so far
                            Set<String> ticked = new LinkedHashSet<>();
                            for (int i = 0; i < labels.length; i++) if (checked[i]) ticked.add(labels[i]);
                            if (!more.contains(newName)) more.add(newName);
                            ticked.add(newName);
                            showTicked(context, libraryType, id, title, itemTags, current, more, ticked, onChanged);
                        }))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.edit_save, (d, w) -> {
                    Set<String> selected = new LinkedHashSet<>();
                    for (int i = 0; i < labels.length; i++) if (checked[i]) selected.add(labels[i]);
                    save(context, libraryType, id, itemTags, current, selected, onChanged);
                })
                .show();
    }

    private static void showTicked(Context context, String libraryType, int id, String title, List<String> itemTags,
                                   Set<String> current, List<String> names, Set<String> ticked,
                                   @Nullable Runnable onChanged) {
        // show() ticks the item's current playlists plus one more; here the user's ticks so far are the "current"
        // for display, while the real current set is kept for working out what changed
        final String[] labels = names.toArray(new String[0]);
        final boolean[] checked = new boolean[labels.length];
        for (int i = 0; i < labels.length; i++) checked[i] = ticked.contains(labels[i]);
        new MaterialAlertDialogBuilder(context)
                .setTitle(context.getString(R.string.playlist_choose_title, title))
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.edit_save, (d, w) -> {
                    Set<String> selected = new LinkedHashSet<>();
                    for (int i = 0; i < labels.length; i++) if (checked[i]) selected.add(labels[i]);
                    save(context, libraryType, id, itemTags, current, selected, onChanged);
                })
                .show();
    }

    private static void save(final Context context, String libraryType, int id, List<String> itemTags,
                             Set<String> current, final Set<String> selected, @Nullable final Runnable onChanged) {
        if (selected.equals(current)) return;
        final Context app = context.getApplicationContext();
        TagPlaylists.setItemTags(context, libraryType, id, TagPlaylists.withPlaylists(itemTags, selected),
                                 (r, error) -> {
                                     if (error != null) {
                                         Toast.makeText(app, app.getString(R.string.library_error, error),
                                                        Toast.LENGTH_LONG).show();
                                         return;
                                     }
                                     // Kodi knows these names now
                                     for (String name : selected) TagPlaylists.removePending(app, name);
                                     Set<String> added = new LinkedHashSet<>(selected);
                                     added.removeAll(current);
                                     Set<String> removed = new LinkedHashSet<>(current);
                                     removed.removeAll(selected);
                                     String message;
                                     if (added.size() == 1 && removed.isEmpty()) {
                                         message = app.getString(R.string.playlist_added, added.iterator().next());
                                     } else if (added.isEmpty() && removed.size() == 1) {
                                         message = app.getString(R.string.playlist_removed, removed.iterator().next());
                                     } else {
                                         message = app.getString(R.string.playlist_saved);
                                     }
                                     Toast.makeText(app, message, Toast.LENGTH_SHORT).show();
                                     if (onChanged != null) onChanged.run();
                                 });
    }

    public interface NameCallback {
        void onName(String name);
    }

    /**
     * Asks for a playlist name
     * @param existing Names in use: typing one of them (any letter case) picks that playlist
     */
    public static void askName(final Context context, @Nullable final List<String> existing,
                               final NameCallback callback) {
        askName(context, R.string.playlist_new, null, existing, callback);
    }

    public static void askName(final Context context, int titleRes, @Nullable String initial,
                               @Nullable final List<String> existing, final NameCallback callback) {
        TextInputLayout layout = new TextInputLayout(context);
        layout.setHint(context.getString(R.string.playlist_name));
        final TextInputEditText input = new TextInputEditText(layout.getContext());
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setSingleLine(true);
        if (initial != null) input.setText(initial);
        layout.addView(input);
        FrameLayout frame = new FrameLayout(context);
        int pad = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 24,
                                                  context.getResources().getDisplayMetrics());
        frame.setPadding(pad, pad / 3, pad, 0);
        frame.addView(layout);
        new MaterialAlertDialogBuilder(context)
                .setTitle(titleRes)
                .setView(frame)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String name = input.getText() == null ? "" : input.getText().toString().trim();
                    if (name.isEmpty()) return;
                    if (existing != null) {
                        for (String e : existing) {
                            if (e.toLowerCase(Locale.ROOT).equals(name.toLowerCase(Locale.ROOT))) {
                                name = e;
                                break;
                            }
                        }
                    }
                    callback.onName(name);
                })
                .show();
    }

    private static String fileName(String path) {
        if (path == null) return "";
        String p = path;
        while (p.endsWith("/") || p.endsWith("\\")) p = p.substring(0, p.length() - 1);
        int cut = Math.max(p.lastIndexOf('/'), p.lastIndexOf('\\'));
        return cut >= 0 ? p.substring(cut + 1) : p;
    }

    @Nullable
    private static String parentOf(String path) {
        if (path == null) return null;
        int cut = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return cut > 0 ? path.substring(0, cut + 1) : null;
    }
}
