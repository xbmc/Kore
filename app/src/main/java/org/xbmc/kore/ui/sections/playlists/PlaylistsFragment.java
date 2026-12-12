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

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.xbmc.kore.R;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.ui.generic.KodiImagePicker;
import org.xbmc.kore.ui.sections.file.FolderArt;

import java.util.ArrayList;
import java.util.List;

/**
 * The Playlists section. Kore's own playlists (tags in Kodi's library, editable) and the playlist
 * files Kodi already has (read-only), each with a picture.
 */
public class PlaylistsFragment extends Fragment {
    private static final int MENU_NEW = 1;
    private static final String PENDING_PICTURE = "pending_playlist_picture";

    private SwipeRefreshLayout refresh;
    private TextView empty;
    private final Adapter adapter = new Adapter();
    private int request;

    /** The playlist a picture from the phone is being picked for */
    private String pendingPictureKey;
    private final ActivityResultLauncher<String> pickPicture =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::onPicturePicked);

    /** Where a playlist's own picture is kept (the folder pictures store, under a key of its own) */
    static String pictureKey(TagPlaylists.Playlist p) {
        return p.isKodiFile() ? p.kodiPath : "tag-playlist:" + p.name;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        //noinspection deprecation
        setHasOptionsMenu(true);
        if (savedInstanceState != null) pendingPictureKey = savedInstanceState.getString(PENDING_PICTURE);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(PENDING_PICTURE, pendingPictureKey);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_playlists, container, false);
        refresh = root.findViewById(R.id.playlists_refresh);
        empty = root.findViewById(R.id.playlists_empty);
        RecyclerView list = root.findViewById(R.id.playlists_list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        refresh.setOnRefreshListener(this::load);
        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        // Coming back from a playlist, things may have been added or taken off
        load();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onCreateOptionsMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        MenuItem add = menu.add(Menu.NONE, MENU_NEW, Menu.NONE, R.string.playlist_new);
        add.setIcon(R.drawable.ic_round_add_24);
        add.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        super.onCreateOptionsMenu(menu, inflater);
    }

    @SuppressWarnings("deprecation")
    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == MENU_NEW) {
            PlaylistChooser.askName(requireContext(), adapter.names(), name -> {
                if (!isAdded()) return;
                if (adapter.names().contains(name)) {
                    Toast.makeText(requireContext(), R.string.playlist_exists, Toast.LENGTH_SHORT).show();
                    return;
                }
                TagPlaylists.addPending(requireContext(), name);
                Toast.makeText(requireContext(), R.string.playlist_created, Toast.LENGTH_LONG).show();
                load();
            });
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void load() {
        if (HostManager.getInstance(requireContext()).getHostInfo() == null) return;
        final int myRequest = ++request;
        if (adapter.getItemCount() == 0) refresh.setRefreshing(true);
        TagPlaylists.loadAll(requireContext(), (result, error) -> {
            if (!isAdded() || getView() == null || myRequest != request) return;
            refresh.setRefreshing(false);
            List<TagPlaylists.Playlist> lists = result != null ? result : new ArrayList<>();
            adapter.set(lists);
            empty.setVisibility(lists.isEmpty() ? View.VISIBLE : View.GONE);
            empty.setText(error != null ? getString(R.string.library_error, error) : getString(R.string.playlists_empty));
        });
    }

    private void open(TagPlaylists.Playlist p) {
        if (p.pending) {
            Toast.makeText(requireContext(), R.string.playlist_empty_hint, Toast.LENGTH_LONG).show();
            return;
        }
        startActivity(PlaylistActivity.intent(requireContext(), p));
    }

    private void showMenu(View anchor, final TagPlaylists.Playlist p) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        Menu menu = popup.getMenu();
        final int hostId = hostId();
        if (!p.isKodiFile()) menu.add(Menu.NONE, 1, 1, R.string.playlist_rename);
        menu.add(Menu.NONE, 2, 2, R.string.playlist_picture);
        if (FolderArt.get(requireContext(), hostId, pictureKey(p)) != null) {
            menu.add(Menu.NONE, 3, 3, R.string.playlist_picture_remove);
        }
        if (!p.isKodiFile()) menu.add(Menu.NONE, 4, 4, R.string.playlist_delete);
        popup.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: rename(p); break;
                case 2: choosePicture(p); break;
                case 3:
                    FolderArt.remove(requireContext(), hostId, pictureKey(p));
                    adapter.notifyDataSetChanged();
                    break;
                case 4: delete(p); break;
            }
            return true;
        });
        popup.show();
    }

    private int hostId() {
        HostManager hm = HostManager.getInstance(requireContext());
        return hm.getHostInfo() != null ? hm.getHostInfo().getId() : -1;
    }

    private void rename(final TagPlaylists.Playlist p) {
        PlaylistChooser.askName(requireContext(), R.string.playlist_rename, p.name, null, newName -> {
            if (!isAdded() || newName.equals(p.name)) return;
            if (adapter.names().contains(newName)) {
                Toast.makeText(requireContext(), R.string.playlist_exists, Toast.LENGTH_SHORT).show();
                return;
            }
            final Context app = requireContext().getApplicationContext();
            final int hostId = hostId();
            final String oldKey = pictureKey(p);
            refresh.setRefreshing(true);
            TagPlaylists.renameOrDelete(requireContext(), p, newName, (r, error) -> {
                if (error != null) Toast.makeText(app, app.getString(R.string.library_error, error), Toast.LENGTH_LONG).show();
                // Its picture goes along
                String picture = FolderArt.get(app, hostId, oldKey);
                if (error == null && picture != null) {
                    TagPlaylists.Playlist renamed = new TagPlaylists.Playlist();
                    renamed.name = newName;
                    FolderArt.move(app, hostId, oldKey, pictureKey(renamed));
                }
                if (isAdded()) load();
            });
        });
    }

    private void delete(final TagPlaylists.Playlist p) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.playlist_delete_title, p.name))
                .setMessage(R.string.playlist_delete_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.playlist_delete, (d, w) -> {
                    final Context app = requireContext().getApplicationContext();
                    final int hostId = hostId();
                    refresh.setRefreshing(true);
                    TagPlaylists.renameOrDelete(requireContext(), p, null, (r, error) -> {
                        if (error != null) {
                            Toast.makeText(app, app.getString(R.string.library_error, error), Toast.LENGTH_LONG).show();
                        } else {
                            FolderArt.remove(app, hostId, pictureKey(p));
                        }
                        if (isAdded()) load();
                    });
                })
                .show();
    }

    private void choosePicture(final TagPlaylists.Playlist p) {
        String[] options = {getString(R.string.image_from_phone), getString(R.string.image_from_kodi)};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.playlist_picture)
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        pendingPictureKey = pictureKey(p);
                        try {
                            pickPicture.launch("image/*");
                        } catch (ActivityNotFoundException e) {
                            pendingPictureKey = null;
                            Toast.makeText(requireContext(), R.string.folder_image_failed, Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        final Context app = requireContext().getApplicationContext();
                        final int hostId = hostId();
                        final String key = pictureKey(p);
                        KodiImagePicker.browse(requireContext(), null, image -> {
                            FolderArt.setKodiImage(app, hostId, key, image);
                            if (isAdded()) adapter.notifyDataSetChanged();
                        });
                    }
                })
                .show();
    }

    private void onPicturePicked(@Nullable Uri uri) {
        final String key = pendingPictureKey;
        pendingPictureKey = null;
        if (uri == null || key == null || !isAdded()) return;
        FolderArt.setPhoneImage(requireContext(), hostId(), key, uri, ok -> {
            if (!isAdded()) return;
            if (ok) adapter.notifyDataSetChanged();
            else Toast.makeText(requireContext(), R.string.folder_image_failed, Toast.LENGTH_SHORT).show();
        });
    }

    private String details(TagPlaylists.Playlist p) {
        if (p.pending) return getString(R.string.playlist_empty_short);
        if (p.isKodiFile()) {
            return getString("music".equals(p.kodiMedia) ? R.string.playlist_kodi_music : R.string.playlist_kodi_video);
        }
        List<String> parts = new ArrayList<>();
        if (p.musicVideos > 0) parts.add(getResources().getQuantityString(R.plurals.music_video_count, p.musicVideos, p.musicVideos));
        if (p.movies > 0) parts.add(getResources().getQuantityString(R.plurals.movie_count, p.movies, p.movies));
        return android.text.TextUtils.join(" · ", parts);
    }

    private final class Adapter extends RecyclerView.Adapter<Holder> {
        private final List<TagPlaylists.Playlist> items = new ArrayList<>();

        void set(List<TagPlaylists.Playlist> lists) {
            items.clear();
            items.addAll(lists);
            notifyDataSetChanged();
        }

        List<String> names() {
            List<String> names = new ArrayList<>();
            for (TagPlaylists.Playlist p : items) if (!p.isKodiFile()) names.add(p.name);
            return names;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_tag_playlist, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            final TagPlaylists.Playlist p = items.get(position);
            holder.name.setText(p.name);
            holder.details.setText(details(p));
            holder.icon.show(FolderArt.get(requireContext(), hostId(), pictureKey(p)), p.art);
            holder.itemView.setOnClickListener(v -> open(p));
            holder.itemView.setOnLongClickListener(v -> {
                showMenu(holder.menu, p);
                return true;
            });
            holder.menu.setOnClickListener(v -> showMenu(v, p));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }

    private static final class Holder extends RecyclerView.ViewHolder {
        final PlaylistIconView icon;
        final TextView name, details;
        final ImageButton menu;

        Holder(View v) {
            super(v);
            icon = v.findViewById(R.id.playlist_icon);
            name = v.findViewById(R.id.playlist_name);
            details = v.findViewById(R.id.playlist_details);
            menu = v.findViewById(R.id.playlist_menu);
        }
    }
}
