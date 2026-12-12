/*
 * Copyright 2015 DanhDroid. All rights reserved.
 *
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

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcel;
import android.os.Parcelable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SearchView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.xbmc.kore.R;
import org.xbmc.kore.Settings;
import org.xbmc.kore.host.HostConnection;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.GenericApiMethod;
import org.xbmc.kore.jsonrpc.method.Files;
import org.xbmc.kore.jsonrpc.method.Player;
import org.xbmc.kore.jsonrpc.method.Playlist;
import org.xbmc.kore.jsonrpc.type.ItemType;
import org.xbmc.kore.jsonrpc.type.ListType;
import org.xbmc.kore.jsonrpc.type.PlayerType;
import org.xbmc.kore.jsonrpc.type.PlaylistType;
import org.xbmc.kore.ui.AbstractListFragment;
import org.xbmc.kore.ui.generic.KodiImagePicker;
import org.xbmc.kore.ui.generic.LibraryEditor;
import org.xbmc.kore.ui.sections.playlists.PlaylistChooser;
import org.xbmc.kore.ui.sections.playlists.TagPlaylists;
import org.xbmc.kore.ui.sections.remote.FileDetailsDialog;
import org.xbmc.kore.ui.widgets.LetterIndexBar;
import org.xbmc.kore.utils.ArtLoader;
import org.xbmc.kore.utils.FileDownloadHelper;
import org.xbmc.kore.utils.KodiImageUrl;
import org.xbmc.kore.utils.LibraryUpdater;
import org.xbmc.kore.utils.LogUtils;
import org.xbmc.kore.utils.MediaFavourites;
import org.xbmc.kore.utils.PictureRefresh;
import org.xbmc.kore.utils.UIUtils;
import org.xbmc.kore.utils.Utils;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Presents a list of files of different types (Video/Music)
 */
public class MediaFileListFragment extends AbstractListFragment {
    private static final String TAG = LogUtils.makeLogTag(MediaFileListFragment.class);

    public static final String MEDIA_TYPE = "mediaType";
    public static final String SORT_METHOD = "sortMethod";
    public static final String CURRENT_LOCATION = "currentLocation";
    public static final String DELAY_LOAD = "delayLoad";
    /** The Kore playlist this list shows, so the item menu can offer "Remove from playlist" */
    public static final String TAG_PLAYLIST = "tagPlaylist";

    private static final String ADDON_SOURCE = "addons:";

    private HostManager hostManager;
    /**
     * Handler on which to post RPC callbacks
     */
    private final Handler callbackHandler = new Handler(Looper.getMainLooper());

    String mediaType = Files.Media.FILES;
    ListType.Sort sortMethod = null;
    /**
     * The current location we're browsing. Can be null, if we're at the main Sources level
     */
    FileLocation currentLocation = null;
    /**
     * Whether to delay loading until onResume, instead of when we get a valid connection
     */
    boolean delayLoad = false;

    Queue<FileLocation> mediaQueueFileLocation = new LinkedList<>();
    /**
     * Whether to start the playlist (if nothing is playing) once mediaQueueFileLocation is fully queued.
     * Used by "Add all to queue", where nothing was started with Player.Open beforehand
     */
    boolean startPlaylistAfterQueueing = false;

    /** How the list is shown (see FileListView), and the letter index */
    String sortMode = FileListView.SORT_FILE;
    boolean sortDescending = false;
    String listStyle = FileListView.STYLE_TITLE_ARTIST;
    String filterQuery = "";
    private MenuItem filterMenuItem;
    /** The folder last asked for, so late answers for folders we've left are ignored */
    private FileLocation requestedLocation;

    // Picking a folder image from the phone (the folder it's for survives the activity being recreated)
    private static final String PENDING_FOLDER_ART = "pending_folder_art";
    private String pendingFolderArtPath;
    /** Set when this list is a Kore playlist (see TAG_PLAYLIST) */
    private String tagPlaylist;
    private final ActivityResultLauncher<String> pickFolderImage =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::onFolderImagePicked);
    private LetterIndexBar letterIndexBar;
    private TextView letterBubble;
    private final List<Integer> letterPositions = new ArrayList<>();
    private int listPaddingEnd = -1;
    private static final int LETTER_INDEX_MIN_ITEMS = 25;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        // Before super, which creates the adapter
        sortMode = Settings.getFileSort(requireContext());
        sortDescending = Settings.getFileSortDescending(requireContext());
        listStyle = Settings.getFileListStyle(requireContext());
        super.onCreate(savedInstanceState);
        hostManager = HostManager.getInstance(requireContext());
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        Bundle args = getArguments();
        if (args != null) {
            mediaType = args.getString(MEDIA_TYPE, Files.Media.FILES);
            sortMethod = args.getParcelable(SORT_METHOD);
            currentLocation = args.getParcelable(CURRENT_LOCATION);
            delayLoad = args.getBoolean(DELAY_LOAD, false);
            tagPlaylist = args.getString(TAG_PLAYLIST);
        }

        if (savedInstanceState != null) {
            mediaType = savedInstanceState.getString(MEDIA_TYPE, Files.Media.FILES);
            sortMethod = savedInstanceState.getParcelable(SORT_METHOD);
            currentLocation = savedInstanceState.getParcelable(CURRENT_LOCATION);
            pendingFolderArtPath = savedInstanceState.getString(PENDING_FOLDER_ART);
        }

        setupLetterIndex((ViewGroup) view);
    }

    /**
     * A–Z strip on the right of long lists, plus the big letter shown while dragging over it
     */
    private void setupLetterIndex(ViewGroup root) {
        if (!(root instanceof FrameLayout)) return;
        int barWidth = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 24, getResources().getDisplayMetrics());
        int bubbleSize = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 88, getResources().getDisplayMetrics());

        letterIndexBar = new LetterIndexBar(requireContext());
        letterIndexBar.setVisibility(View.GONE);
        root.addView(letterIndexBar, new FrameLayout.LayoutParams(barWidth, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END));

        letterBubble = new TextView(requireContext());
        letterBubble.setGravity(Gravity.CENTER);
        letterBubble.setTextSize(TypedValue.COMPLEX_UNIT_SP, 44);
        letterBubble.setBackgroundResource(R.drawable.background_round);
        TypedValue tv = new TypedValue();
        if (requireContext().getTheme().resolveAttribute(R.attr.colorPrimaryContainer, tv, true)) {
            letterBubble.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    tv.resourceId != 0 ? requireContext().getColor(tv.resourceId) : tv.data));
        }
        if (requireContext().getTheme().resolveAttribute(R.attr.colorOnPrimaryContainer, tv, true)) {
            letterBubble.setTextColor(tv.resourceId != 0 ? requireContext().getColor(tv.resourceId) : tv.data);
        }
        letterBubble.setCompoundDrawableTintList(letterBubble.getTextColors());
        letterBubble.setPaddingRelative(bubbleSize / 8, 0, bubbleSize / 8, 0);
        letterBubble.setVisibility(View.GONE);
        root.addView(letterBubble, new FrameLayout.LayoutParams(bubbleSize * 5 / 4, bubbleSize, Gravity.CENTER));

        letterIndexBar.setListener((index, touching) -> {
            if (index < 0 || index >= letterPositions.size() || binding == null) return;
            RecyclerView.LayoutManager lm = binding.list.getLayoutManager();
            if (lm instanceof LinearLayoutManager) {
                ((LinearLayoutManager) lm).scrollToPositionWithOffset(letterPositions.get(index), 0);
            }
            if (touching) {
                letterBubble.setText(letterIndexBar.getTag() instanceof List ?
                                     String.valueOf(((List<?>) letterIndexBar.getTag()).get(index)) : "");
                // Folder letters get a folder icon in the bubble, so it's clear which group you're in
                letterBubble.setCompoundDrawablesRelativeWithIntrinsicBounds(
                        0, letterIndexBar.isFolderLetter(index) ? R.drawable.ic_round_folder_24 : 0, 0, 0);
                letterBubble.setVisibility(View.VISIBLE);
            } else {
                letterBubble.postDelayed(() -> letterBubble.setVisibility(View.GONE), 250);
            }
        });
    }

    /**
     * Called by the adapter whenever the shown list changes, to update the letter index
     */
    void onShownItemsChanged(List<FileLocation> shown) {
        if (letterIndexBar == null || binding == null) return;
        List<String> letters = new ArrayList<>();
        List<Boolean> folderLetters = new ArrayList<>();
        FileListView.letters(shown, sortMode, !Settings.foldersAmongFiles(requireContext(), mediaType),
                             letters, letterPositions, folderLetters);
        boolean show = Settings.showLetterIndex(requireContext(), mediaType) &&
                       shown.size() >= LETTER_INDEX_MIN_ITEMS && letters.size() >= 2;
        letterIndexBar.setTag(letters);
        letterIndexBar.setLetters(letters, folderLetters);
        letterIndexBar.setVisibility(show ? View.VISIBLE : View.GONE);
        // Keep the list (and its ⋮ buttons) clear of the strip
        if (listPaddingEnd < 0) listPaddingEnd = binding.list.getPaddingEnd();
        int end = listPaddingEnd + (show ? letterIndexBar.getLayoutParams().width : 0);
        binding.list.setPaddingRelative(binding.list.getPaddingStart(), binding.list.getPaddingTop(),
                                        end, binding.list.getPaddingBottom());
    }

    @Override
    public void onResume() {
        super.onResume();
        // Pick up a sort/style change made on another tab
        String sort = Settings.getFileSort(requireContext());
        boolean descending = Settings.getFileSortDescending(requireContext());
        String style = Settings.getFileListStyle(requireContext());
        sortMode = sort;
        sortDescending = descending;
        listStyle = style;
        // Also picks up Settings changes (A-Z strip, folders among files); re-sorting a folder is cheap
        if (getAdapter() != null) ((MediaFileListAdapter) getAdapter()).applyView();
        // If we were asked to delay the load, only load now, as we're only visible now
        if (delayLoad) {
            delayLoad = false;
            if (currentLocation != null && lastConnectionStatusResult == CONNECTION_SUCCESS)
                browseDirectory(currentLocation);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(MEDIA_TYPE, mediaType);
        outState.putParcelable(SORT_METHOD, sortMethod);
        outState.putParcelable(CURRENT_LOCATION, currentLocation);
        outState.putString(PENDING_FOLDER_ART, pendingFolderArtPath);
    }

    @Override
    public void onConnectionStatusSuccess() {
        boolean refresh = lastConnectionStatusResult != CONNECTION_SUCCESS;
        super.onConnectionStatusSuccess();

        if (delayLoad) showStatusMessage(getString(R.string.loading), null);

        // Refresh contents if we're not asked to delay and if we're transioning to a successful connection
        if (delayLoad || !refresh) return;
        loadContents(false);
    }

    /** Pull to refresh: Kore skips the folder cache here */
    @Override
    public void onRefresh() {
        loadContents(true);
    }

    private void loadContents(boolean forceRefresh) {
        if (currentLocation == null) {
            browseSources();
        } else {
            browseDirectory(currentLocation, forceRefresh);
        }
    }

    @Override
    protected void onListItemClicked(View view, int position) {
        handleFileSelect(((MediaFileListAdapter) getAdapter()).getItem(position));
    }

    @Override
    protected RecyclerView.Adapter<ViewHolder> createAdapter() {
        return new MediaFileListAdapter(requireContext(), R.layout.item_file);
    }

    @Override
    protected String getEmptyResultsTitle() { return getString(R.string.source_empty); }

    @Override
    public void onCreateOptionsMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        super.onCreateOptionsMenu(menu, inflater);
        // Filter, "Play all in folder" (same queue/replace choice as a single file), sort and list style
        inflater.inflate(R.menu.media_file_list, menu);
        MenuItem playFolder = menu.findItem(R.id.action_play_folder);
        if (playFolder != null) playFolder.setVisible(!mediaType.equalsIgnoreCase(Files.Media.PICTURES));

        checkMenuItem(menu, sortItemId(sortMode));
        MenuItem descending = menu.findItem(R.id.sort_descending);
        if (descending != null) descending.setChecked(sortDescending);
        checkMenuItem(menu, styleItemId(listStyle));

        MenuItem library = menu.findItem(R.id.action_library);
        if (library != null) library.setVisible(LibraryUpdater.supports(mediaType));

        filterMenuItem = menu.findItem(R.id.action_filter);
        if (filterMenuItem != null && !Settings.showFilter(requireContext(), mediaType)) {
            filterMenuItem.setVisible(false);
            filterMenuItem = null;
        }
        if (filterMenuItem != null && filterMenuItem.getActionView() instanceof SearchView) {
            SearchView searchView = (SearchView) filterMenuItem.getActionView();
            searchView.setQueryHint(getString(R.string.filter_hint));
            searchView.setMaxWidth(Integer.MAX_VALUE);
            if (!TextUtils.isEmpty(filterQuery)) {
                String query = filterQuery;
                filterMenuItem.expandActionView();
                searchView.setQuery(query, false);
                searchView.clearFocus();
            }
            searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                @Override
                public boolean onQueryTextSubmit(String query) {
                    searchView.clearFocus();
                    return true;
                }

                @Override
                public boolean onQueryTextChange(String newText) {
                    setFilterQuery(newText);
                    return true;
                }
            });
            filterMenuItem.setOnActionExpandListener(new MenuItem.OnActionExpandListener() {
                @Override
                public boolean onMenuItemActionExpand(@NonNull MenuItem item) { return true; }

                @Override
                public boolean onMenuItemActionCollapse(@NonNull MenuItem item) {
                    setFilterQuery("");
                    return true;
                }
            });
        }
    }

    private void checkMenuItem(Menu menu, int itemId) {
        MenuItem item = menu.findItem(itemId);
        if (item != null) item.setChecked(true);
    }

    private static int sortItemId(String sort) {
        switch (sort) {
            case FileListView.SORT_TITLE: return R.id.sort_title;
            case FileListView.SORT_ARTIST: return R.id.sort_artist;
            case FileListView.SORT_DATE: return R.id.sort_date;
            case FileListView.SORT_SIZE: return R.id.sort_size;
            default: return R.id.sort_file;
        }
    }

    private static int styleItemId(String style) {
        switch (style) {
            case FileListView.STYLE_ARTIST_TITLE: return R.id.style_artist_title;
            case FileListView.STYLE_FILENAME: return R.id.style_filename;
            default: return R.id.style_title_artist;
        }
    }

    /** Kodi's virtual folders (library, playlists, UPnP), not real folders on a disk */
    private static boolean isVirtualFolder(String path) {
        return path == null || path.startsWith("videodb://") || path.startsWith("musicdb://") ||
               path.startsWith("special://") || path.startsWith("upnp://") || path.startsWith("plugin://");
    }

    /** Shows what changed in Kodi's library (playlists, a file added to it) in this list */
    private void reloadAfterLibraryChange() {
        if (isAdded() && currentLocation != null) browseDirectory(currentLocation, true);
    }

    private int hostId() {
        return hostManager.getHostInfo() != null ? hostManager.getHostInfo().getId() : -1;
    }

    /** The ⋮ menu of a folder: its image (shown in Kore only) and a library scan of it */
    private void showFolderMenu(View anchor, final FileLocation loc) {
        if (!isAdded() || !anchor.isAttachedToWindow()) return;
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        Menu menu = popup.getMenu();
        menu.add(Menu.NONE, R.id.action_folder_image, 1, R.string.menu_folder_image);
        if (FolderArt.get(requireContext(), hostId(), loc.file) != null) {
            menu.add(Menu.NONE, R.id.action_folder_image_remove, 2, R.string.menu_folder_image_remove);
        }
        if (LibraryUpdater.supports(mediaType) && !isVirtualFolder(loc.file)) {
            menu.add(Menu.NONE, R.id.action_folder_scan, 3, R.string.library_scan_this_folder);
        }
        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_folder_image) {
                chooseFolderImage(loc);
            } else if (id == R.id.action_folder_image_remove) {
                FolderArt.remove(requireContext(), hostId(), loc.file);
                getAdapter().notifyDataSetChanged();
            } else if (id == R.id.action_folder_scan) {
                LibraryUpdater.scan(requireContext(), mediaType, loc.file);
            }
            return true;
        });
        popup.show();
    }

    private void chooseFolderImage(final FileLocation loc) {
        String[] options = {getString(R.string.image_from_phone), getString(R.string.image_from_kodi)};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.menu_folder_image)
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        pendingFolderArtPath = loc.file;
                        try {
                            pickFolderImage.launch("image/*");
                        } catch (ActivityNotFoundException e) {
                            pendingFolderArtPath = null;
                            showToast(R.string.folder_image_failed);
                        }
                    } else {
                        final int hostId = hostId();
                        final Context app = requireContext().getApplicationContext();
                        // Start inside the folder: a cover.jpg there is the usual pick
                        KodiImagePicker.browse(requireContext(), loc.file, image -> {
                            FolderArt.setKodiImage(app, hostId, loc.file, image);
                            if (isAdded() && getAdapter() != null) getAdapter().notifyDataSetChanged();
                        });
                    }
                })
                .show();
    }

    private void onFolderImagePicked(@Nullable Uri uri) {
        final String path = pendingFolderArtPath;
        pendingFolderArtPath = null;
        if (uri == null || path == null || !isAdded()) return;
        FolderArt.setPhoneImage(requireContext(), hostId(), path, uri, ok -> {
            if (!isAdded()) return;
            if (ok) {
                if (getAdapter() != null) getAdapter().notifyDataSetChanged();
            } else {
                showToast(R.string.folder_image_failed);
            }
        });
    }

    /**
     * Short confirmations as toasts, a snackbar would sit over the now playing panel and block it
     */
    private void showToast(int messageRes) {
        if (!isAdded()) return;
        Toast.makeText(requireContext(), messageRes, Toast.LENGTH_SHORT).show();
    }

    /** A filter applies to the folder it was typed in */
    private void clearFilterOnNavigation() {
        filterQuery = "";
        if (filterMenuItem != null && filterMenuItem.isActionViewExpanded()) filterMenuItem.collapseActionView();
    }

    private void setFilterQuery(String query) {
        String q = query == null ? "" : query;
        if (q.equals(filterQuery)) return;
        filterQuery = q;
        ((MediaFileListAdapter) getAdapter()).applyView();
    }

    /** Applies and remembers a sort/style change, for all three Files tabs */
    private void changeView(String sort, boolean descending, String style) {
        sortMode = sort;
        sortDescending = descending;
        listStyle = style;
        Settings.setFileView(requireContext(), sort, descending, style);
        ((MediaFileListAdapter) getAdapter()).applyView();
        requireActivity().invalidateOptionsMenu();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_refresh_pictures) {
            // Kodi's library views mix folders, so for those only the phone's copies are dropped
            String folder = currentLocation != null && !isVirtualFolder(currentLocation.file) ? currentLocation.file : null;
            showRefreshAnimation();
            PictureRefresh.refresh(requireContext(), folder, () -> {
                if (!isAdded()) return;
                if (currentLocation != null) browseDirectory(currentLocation, true);
                else loadContents(true);
            });
            return true;
        } else if (id == R.id.library_scan_folder) {
            if (currentLocation == null || currentLocation.file == null) {
                showToast(R.string.library_open_folder_first);
            } else if (isVirtualFolder(currentLocation.file)) {
                // Kodi's library views, playlists... aren't folders on a disk
                showToast(R.string.library_scan_not_here);
            } else {
                LibraryUpdater.scan(requireContext(), mediaType, currentLocation.file);
            }
            return true;
        } else if (id == R.id.library_scan_all) {
            LibraryUpdater.scan(requireContext(), mediaType, null);
            return true;
        } else if (id == R.id.library_clean) {
            LibraryUpdater.clean(requireContext(), mediaType);
            return true;
        } else if (id == R.id.action_play_folder) {
            onPlayFolderTapped();
            return true;
        } else if (id == R.id.sort_file) {
            changeView(FileListView.SORT_FILE, sortDescending, listStyle);
            return true;
        } else if (id == R.id.sort_title) {
            changeView(FileListView.SORT_TITLE, sortDescending, listStyle);
            return true;
        } else if (id == R.id.sort_artist) {
            changeView(FileListView.SORT_ARTIST, sortDescending, listStyle);
            return true;
        } else if (id == R.id.sort_date) {
            changeView(FileListView.SORT_DATE, sortDescending, listStyle);
            return true;
        } else if (id == R.id.sort_size) {
            changeView(FileListView.SORT_SIZE, sortDescending, listStyle);
            return true;
        } else if (id == R.id.sort_descending) {
            changeView(sortMode, !sortDescending, listStyle);
            return true;
        } else if (id == R.id.style_title_artist) {
            changeView(sortMode, sortDescending, FileListView.STYLE_TITLE_ARTIST);
            return true;
        } else if (id == R.id.style_artist_title) {
            changeView(sortMode, sortDescending, FileListView.STYLE_ARTIST_TITLE);
            return true;
        } else if (id == R.id.style_filename) {
            changeView(sortMode, sortDescending, FileListView.STYLE_FILENAME);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    void handleFileSelect(FileLocation f) {
        if (f == null || f.file == null) {
            // If at first level, browse Sources
            browseSources();
        } else if (f.isDirectory) {
            browseDirectory(f);
        } else {
            onMediaFileTapped(f);
        }
    }

    /**
     * A tap on a file no longer replaces the playlist right away (unless the user asked for that in
     * Settings). Instead it asks whether to queue it, play it next or replace the playlist.
     */
    private void onMediaFileTapped(final FileLocation f) {
        // Pictures don't touch the audio/video playlists, nothing to protect there
        if (mediaType.equalsIgnoreCase(Files.Media.PICTURES)) {
            playMediaFile(f.file);
            return;
        }

        String confirm = Settings.getConfirmFilePlay(requireContext());
        if (Settings.CONFIRM_NEVER.equals(confirm)) {
            playMediaFile(f.file);
        } else if (Settings.CONFIRM_WHEN_PLAYING.equals(confirm)) {
            new Player.GetActivePlayers().execute(hostManager.getConnection(),
                    new ApiCallback<ArrayList<PlayerType.GetActivePlayersReturnType>>() {
                @Override
                public void onSuccess(ArrayList<PlayerType.GetActivePlayersReturnType> result) {
                    if (!isAdded()) return;
                    if (result.isEmpty()) playMediaFile(f.file);
                    else showFileChoiceDialog(f);
                }

                @Override
                public void onError(int errorCode, String description) {
                    // When in doubt, ask
                    if (isAdded()) showFileChoiceDialog(f);
                }
            }, callbackHandler);
        } else {
            showFileChoiceDialog(f);
        }
    }

    private void showFileChoiceDialog(final FileLocation f) {
        PlayChoiceDialog dialog = PlayChoiceDialog.showForFile(requireContext(), UIUtils.applyMarkup(requireContext(), f.title), new PlayChoiceDialog.Listener() {
            @Override
            public void onQueue() { queueMediaFile(f.file, true); }

            @Override
            public void onPlayNext() { playNextMediaFile(f.file); }

            @Override
            public void onPlayNow() { playMediaFile(f.file); }
        });
        fillPlayChoiceDialogInfo(dialog);
    }

    /**
     * "Play all in folder" toolbar action
     */
    private void onPlayFolderTapped() {
        final List<FileLocation> files = new ArrayList<>();
        for (FileLocation fl : ((MediaFileListAdapter) getAdapter()).getFileItemList()) {
            if (fl != null && fl.file != null && !fl.isDirectory) files.add(fl);
        }
        if (files.isEmpty()) {
            showToast(R.string.no_files_in_folder);
            return;
        }

        String folderName = currentLocation != null && currentLocation.file != null ?
                            getFilenameFromPath(currentLocation.file) : "";
        String count = getResources().getQuantityString(R.plurals.folder_files, files.size(), files.size());
        String title = TextUtils.isEmpty(folderName) ? count : folderName;

        PlayChoiceDialog dialog = PlayChoiceDialog.showForFolder(requireContext(), title, new PlayChoiceDialog.Listener() {
            @Override
            public void onQueue() {
                mediaQueueFileLocation.clear();
                mediaQueueFileLocation.addAll(files);
                startPlaylistAfterQueueing = true;
                callbackHandler.post(queueMediaQueueFileLocations);
            }

            @Override
            public void onPlayNext() { /* Not offered for folders */ }

            @Override
            public void onPlayNow() {
                mediaQueueFileLocation.clear();
                startPlaylistAfterQueueing = false;
                for (int i = 1; i < files.size(); i++) mediaQueueFileLocation.add(files.get(i));
                playMediaFile(files.get(0).file);
            }
        });
        if (!TextUtils.isEmpty(folderName)) dialog.setDetail(count);
        fillPlayChoiceDialogInfo(dialog);
    }

    /**
     * Shows what's playing and how big the target playlist is, so it's clear what "replace" would throw away
     */
    private void fillPlayChoiceDialogInfo(final PlayChoiceDialog dialog) {
        final HostConnection connection = hostManager.getConnection();

        new Player.GetActivePlayers().execute(connection, new ApiCallback<ArrayList<PlayerType.GetActivePlayersReturnType>>() {
            @Override
            public void onSuccess(ArrayList<PlayerType.GetActivePlayersReturnType> result) {
                if (!isAdded() || !dialog.isShowing()) return;
                for (PlayerType.GetActivePlayersReturnType player : result) {
                    if (PlayerType.GetActivePlayersReturnType.PICTURE.equals(player.type)) continue;
                    new Player.GetItem(player.playerid, ListType.FieldsAll.TITLE).execute(connection, new ApiCallback<ListType.ItemsAll>() {
                        @Override
                        public void onSuccess(ListType.ItemsAll item) {
                            if (!isAdded() || !dialog.isShowing() || item == null) return;
                            dialog.setNowPlaying(TextUtils.isEmpty(item.title) ? item.label : item.title);
                        }

                        @Override
                        public void onError(int errorCode, String description) { }
                    }, callbackHandler);
                    break;
                }
            }

            @Override
            public void onError(int errorCode, String description) { }
        }, callbackHandler);

        new Playlist.GetItems(getPlaylistId(mediaType)).execute(connection, new ApiCallback<List<ListType.ItemsAll>>() {
            @Override
            public void onSuccess(List<ListType.ItemsAll> result) {
                if (!isAdded() || !dialog.isShowing()) return;
                int count = result == null ? 0 : result.size();
                dialog.setPlaylistInfo(count == 0 ?
                                       getString(R.string.playlist_no_items) :
                                       getResources().getQuantityString(R.plurals.playlist_items, count, count));
            }

            @Override
            public void onError(int errorCode, String description) { }
        }, callbackHandler);
    }

    public boolean navigateToParentDir() {
        if (currentLocation != null && !currentLocation.isRoot) {
            handleFileSelect(currentLocation.parentDirectory);
            return true;
        }
        return false;
    }

    public boolean atRootDirectory() {
        return (currentLocation == null || currentLocation.isRoot);
    }

    private int getPlaylistId(String mediaType) {
        if (mediaType.equalsIgnoreCase(Files.Media.VIDEO)) {
            return PlaylistType.VIDEO_PLAYLISTID;
        } else if (mediaType.equalsIgnoreCase(Files.Media.PICTURES)) {
            return PlaylistType.PICTURE_PLAYLISTID;
        } else {
            return PlaylistType.MUSIC_PLAYLISTID;
        }
    }

    /** Marks "the sources list was asked for", for the same stale-response guard folders use */
    private static final FileLocation SOURCES_REQUEST = new FileLocation("", null, true, null, true);
    private static final String SOURCES_CACHE_PATH = "cache:sources";

    private String sourcesCacheKey() {
        int hostId = hostManager.getHostInfo() != null ? hostManager.getHostInfo().getId() : -1;
        return FolderCache.key(hostId, mediaType, SOURCES_CACHE_PATH, "sources");
    }

    /**
     * While still connecting (app start), show the cached sources right away instead of "Connecting..."
     */
    @Override
    public void onConnectionStatusNoResultsYet() {
        super.onConnectionStatusNoResultsYet();
        if (currentLocation != null || delayLoad ||
            Settings.FOLDER_CACHE_OFF.equals(Settings.getFolderCache(requireContext()))) return;
        FolderCache.get(requireContext(), sourcesCacheKey(), null, cached -> {
            if (cached == null || !isAdded() || binding == null || currentLocation != null ||
                lastConnectionStatusResult == CONNECTION_ERROR) return;
            // Kodi may have answered in the meantime, its list wins
            if (requestedLocation == SOURCES_REQUEST && getAdapter().getItemCount() > 0) return;
            binding.list.hideEmptyView();
            showSources(cached);
            showRefreshAnimation();
        });
    }

    /**
     * Gets and presents the list of media sources.
     * Like folders, shows the cached list first and then refreshes it from Kodi
     */
    private void browseSources() {
        currentLocation = null;
        requestedLocation = SOURCES_REQUEST;
        // Show that something is happening, Kodi can take a while
        if (binding != null) showRefreshAnimation();
        final String cacheMode = Settings.getFolderCache(requireContext());
        final String cacheKey = sourcesCacheKey();
        if (Settings.FOLDER_CACHE_OFF.equals(cacheMode)) {
            fetchSources(cacheKey, cacheMode, null);
            return;
        }
        FolderCache.get(requireContext(), cacheKey, null, cached -> {
            if (!isAdded() || requestedLocation != SOURCES_REQUEST) return;
            if (cached != null) {
                if (binding != null) binding.list.hideEmptyView();
                showSources(cached);
            }
            // Sources change rarely, but always check them (even in "manual" mode): it's one quick call
            fetchSources(cacheKey, cacheMode, cached);
        });
    }

    private void fetchSources(final String cacheKey, final String cacheMode,
                              @Nullable final List<FileLocation> shownFromCache) {
        Files.GetSources action = new Files.GetSources(mediaType);
        action.execute(hostManager.getConnection(), new ApiCallback<List<ItemType.Source>>() {
            @Override
            public void onSuccess(List<ItemType.Source> result) {
                if (!isAdded() || requestedLocation != SOURCES_REQUEST) return;
                hideRefreshAnimation();
                // Add the sources, setting no parent dir as it doesn't exist but not setting them as root
                List<FileLocation> sources = new ArrayList<>();
                for (ItemType.Source item : result) {
                    if ((item.file != null) && (!item.file.contains(ADDON_SOURCE))) {
                        sources.add(new FileLocation(item.label, item.file, true, null, false));
                    }
                }
                if (!Settings.FOLDER_CACHE_OFF.equals(cacheMode)) FolderCache.put(requireContext(), cacheKey, sources);
                if (shownFromCache != null && FolderCache.sameContent(shownFromCache, sources)) return;
                showSources(sources);
            }

            @Override
            public void onError(int errorCode, String description) {
                if (!isAdded() || requestedLocation != SOURCES_REQUEST) return;
                hideRefreshAnimation();
                if (shownFromCache != null) {
                    showToast(R.string.folder_refresh_failed);
                } else if (isResumed()) {
                    showStatusMessage(null, String.format(getString(R.string.error_getting_source_info), description));
                }
            }
        }, callbackHandler);
    }

    /** Shows the sources, with Kodi's virtual folders on top if enabled */
    private void showSources(List<FileLocation> sources) {
        currentLocation = null;
        List<FileLocation> rootContents = new ArrayList<>();
        // Kodi's library, playlists and UPnP
        clearFilterOnNavigation();
        if (Settings.showVirtualSources(requireContext())) {
            addVirtualSources(rootContents);
        }
        rootContents.addAll(sources);
        ((MediaFileListAdapter) getAdapter()).setFilelistItems(rootContents);
    }

    /**
     * Kodi virtual folders that remote clients may browse (see CFileUtils::RemoteAccessAllowed)
     */
    private void addVirtualSources(List<FileLocation> rootContents) {
        if (mediaType.equalsIgnoreCase(Files.Media.VIDEO)) {
            rootContents.add(new FileLocation(getString(R.string.virtual_database), "videodb://", true, null, false));
            rootContents.add(new FileLocation(getString(R.string.virtual_playlists), "special://videoplaylists/", true, null, false));
        } else if (mediaType.equalsIgnoreCase(Files.Media.MUSIC)) {
            rootContents.add(new FileLocation(getString(R.string.virtual_database), "musicdb://", true, null, false));
            rootContents.add(new FileLocation(getString(R.string.virtual_playlists), "special://musicplaylists/", true, null, false));
        }
        rootContents.add(new FileLocation(getString(R.string.virtual_upnp), "upnp://", true, null, false));
    }

    /**
     * Gets and presents the files of the specified directory
     * @param dir Directory to browse
     */
    private void browseDirectory(final FileLocation dir) {
        browseDirectory(dir, false);
    }

    /**
     * Shows the cached listing right away (if any), then refreshes it from Kodi, depending on the folder
     * cache setting. The list is only redrawn when the refresh changed something.
     * @param forceRefresh Skip the cache (pull to refresh)
     */
    private void browseDirectory(final FileLocation dir, boolean forceRefresh) {
        requestedLocation = dir;
        final String previews = Settings.getFilePreviews(requireContext());
        final String cacheMode = Settings.getFolderCache(requireContext());
        int hostId = hostManager.getHostInfo() != null ? hostManager.getHostInfo().getId() : -1;
        final String cacheKey = FolderCache.key(hostId, mediaType, dir.file, previews);

        // Show that something is happening, big folders can take a while
        if (binding != null) showRefreshAnimation();

        if (forceRefresh || Settings.FOLDER_CACHE_OFF.equals(cacheMode)) {
            fetchDirectory(dir, cacheKey, previews, cacheMode, null);
            return;
        }
        FolderCache.get(requireContext(), cacheKey, dir, cached -> {
            if (!isAdded() || requestedLocation != dir) return;
            if (cached != null) {
                showDirectory(dir, cached, true);
                if (Settings.FOLDER_CACHE_MANUAL.equals(cacheMode)) {
                    hideRefreshAnimation();
                    return;
                }
            }
            fetchDirectory(dir, cacheKey, previews, cacheMode, cached);
        });
    }

    /**
     * Properties to ask Kodi for. In "frame" previews mode videos don't use Kodi's thumbnails, and asking
     * for them makes Kodi look for artwork files next to every file, which is slow for big folders. Kodi's library
     * folders (videodb://) have their artwork in the database, so it's cheap there, and the category folders
     * (artists, albums) need it
     */
    private String[] directoryProperties(String previews, String path) {
        List<String> properties = new ArrayList<>(java.util.Arrays.asList(
                ListType.FieldsFiles.TITLE, ListType.FieldsFiles.ARTIST,
                ListType.FieldsFiles.ALBUM, ListType.FieldsFiles.TRACK, ListType.FieldsFiles.DURATION,
                ListType.FieldsFiles.TAGLINE, ListType.FieldsFiles.RUNTIME,
                ListType.FieldsFiles.SEASON, ListType.FieldsFiles.EPISODE,
                ListType.FieldsFiles.SHOWTITLE, ListType.FieldsFiles.THUMBNAIL, ListType.FieldsFiles.FILE,
                ListType.FieldsFiles.DISPLAYARTIST,
                ListType.FieldsFiles.SIZE, ListType.FieldsFiles.LASTMODIFIED, ListType.FieldsFiles.MIMETYPE));
        // In "own picture" mode the video's own picture is found from the folder's picture files instead
        if (mediaType.equalsIgnoreCase(Files.Media.VIDEO) &&
            (Settings.PREVIEWS_FRAME.equals(previews) || Settings.PREVIEWS_OWN.equals(previews)) &&
            (path == null || !path.startsWith("videodb://"))) {
            properties.remove(ListType.FieldsFiles.THUMBNAIL);
        }
        return properties.toArray(new String[0]);
    }

    /**
     * Gets the files of the specified directory from Kodi
     * @param shownFromCache What's already shown from the cache, null if nothing
     */
    private void fetchDirectory(final FileLocation dir, final String cacheKey, final String previews,
                                final String cacheMode, @Nullable final List<FileLocation> shownFromCache) {
        Files.GetDirectory action = new Files.GetDirectory(dir.file,
                                                           mediaType,
                                                           sortMethod,
                                                           directoryProperties(previews, dir.file));
        action.execute(hostManager.getConnection(), new ApiCallback<List<ListType.ItemFile>>() {
            @Override
            public void onSuccess(List<ListType.ItemFile> result) {
                if (!isAdded() || requestedLocation != dir) return;
                hideRefreshAnimation();

                final List<FileLocation> items = new ArrayList<>(result.size());
                for (ListType.ItemFile item : result) {
                    items.add(FileLocation.newInstanceFromItemFile(getActivity(), item, dir, mediaType, previews));
                }
                // Videos' own pictures from the folder's picture files ("own picture" previews)
                if (Files.Media.VIDEO.equalsIgnoreCase(mediaType) && Settings.PREVIEWS_OWN.equals(previews) &&
                    !isVirtualFolder(dir.file)) {
                    addOwnPictures(dir, items, () -> {
                        if (!isAdded() || requestedLocation != dir) return;
                        directoryFetched(dir, items, cacheKey, cacheMode, shownFromCache);
                    });
                    return;
                }
                // Music video artists rarely have pictures of their own in Kodi's video library
                if (MusicVideoArtistArt.appliesTo(dir.file)) {
                    MusicVideoArtistArt.fill(requireContext(), items, previews, () -> {
                        if (!isAdded() || requestedLocation != dir) return;
                        directoryFetched(dir, items, cacheKey, cacheMode, shownFromCache);
                    });
                    return;
                }
                directoryFetched(dir, items, cacheKey, cacheMode, shownFromCache);
            }

            @Override
            public void onError(int errorCode, String description) {
                if (!isAdded() || requestedLocation != dir) return;
                hideRefreshAnimation();
                if (shownFromCache != null) {
                    showToast(R.string.folder_refresh_failed);
                } else {
                    showStatusMessage(null, String.format(getString(R.string.error_getting_source_info), description));
                }
            }
        }, callbackHandler);
    }

    /**
     * Lists the folder's pictures (a quick listing, no artwork lookups) and gives each video the picture
     * made for it ("Video-thumb.jpg" and the like), if there is one; the others keep their frame
     */
    private void addOwnPictures(FileLocation dir, final List<FileLocation> items, final Runnable done) {
        new GenericApiMethod("Files.GetDirectory").param("directory", dir.file).param("media", Files.Media.PICTURES)
                .params("properties", "file")
                .execute(hostManager.getConnection(), new ApiCallback<com.fasterxml.jackson.databind.JsonNode>() {
                    @Override
                    public void onSuccess(com.fasterxml.jackson.databind.JsonNode result) {
                        java.util.Map<String, String> pictures = new java.util.HashMap<>();
                        for (com.fasterxml.jackson.databind.JsonNode f : result.path("files")) {
                            String file = f.path("file").asText("");
                            if (!file.isEmpty() && !"directory".equals(f.path("filetype").asText())) {
                                pictures.put(file.toLowerCase(java.util.Locale.ROOT), file);
                            }
                        }
                        for (FileLocation item : items) {
                            if (item.isDirectory) continue;
                            String own = PreviewArt.findOwn(item.file, pictures);
                            if (own != null) item.artUrl = KodiImageUrl.fromFile(own, KodiImageUrl.TYPE_PICTURE);
                        }
                        done.run();
                    }

                    @Override
                    public void onError(int errorCode, String description) {
                        // Frames it is
                        done.run();
                    }
                }, callbackHandler);
    }

    /** Caches what Kodi sent for a folder and shows it, unless it's what the cache already showed */
    private void directoryFetched(FileLocation dir, List<FileLocation> items, String cacheKey, String cacheMode,
                                  @Nullable List<FileLocation> shownFromCache) {
        if (!Settings.FOLDER_CACHE_OFF.equals(cacheMode)) {
            FolderCache.put(requireContext(), cacheKey, items);
        }
        // Nothing changed since the cached listing: leave the list (and scroll position) alone
        if (shownFromCache != null && FolderCache.sameContent(shownFromCache, items)) return;
        showDirectory(dir, items, shownFromCache == null);
    }

    /**
     * Shows a directory's items, with the ".." entry on top
     * @param navigated Whether this is a new folder (clears the filter) or a refresh of the shown one
     */
    private void showDirectory(FileLocation dir, List<FileLocation> items, boolean navigated) {
        currentLocation = dir;
        ArrayList<FileLocation> flList = new ArrayList<>();
        if (!dir.isRoot) {
            // Insert the parent directory as the first item in the list
            // If it doesn't exist, create a fake one just to show, and set it as root, will browse sources instead.
            // A separate ".." entry pointing at the parent. This used to rename the parent's own object, which
            // with the folder cache would show up as ".." in the cached parent listing
            FileLocation parent = dir.parentDirectory;
            FileLocation up = parent == null ?
                              new FileLocation("..", null, true, null, true) :
                              new FileLocation("..", parent.file, true, parent.parentDirectory, parent.isRoot);
            flList.add(0, up);
        }
        if (navigated) clearFilterOnNavigation();
        flList.addAll(items);
        ((MediaFileListAdapter) getAdapter()).setFilelistItems(flList);
    }

    /**
     * Starts playing the given media file
     * @param filename Filename to start playing
     */
    private void playMediaFile(final String filename) {
        PlaylistType.Item item = new PlaylistType.Item();
        item.file = filename;
        Player.Open action = new Player.Open(item);
        action.execute(hostManager.getConnection(), new ApiCallback<String>() {
            @Override
            public void onSuccess(String result) {
                HostConnection connection = hostManager.getConnection();
                startPlaylistIfNoActivePlayers(connection, getPlaylistId(mediaType), callbackHandler);
                callbackHandler.post(queueMediaQueueFileLocations);
            }

            @Override
            public void onError(int errorCode, String description) {
                if (!isResumed()) return;
                UIUtils.showSnackbar(getView(), String.format(getString(R.string.error_play_media_file), description));
            }
        }, callbackHandler);
    }

    private final Runnable queueMediaQueueFileLocations = new Runnable() {
        @Override
        public void run() {
            if (mediaQueueFileLocation.isEmpty()) {
                // Everything queued, start playing if this was an "Add all to queue" and Kodi is idle
                if (startPlaylistAfterQueueing) {
                    startPlaylistAfterQueueing = false;
                    startPlaylistIfNoActivePlayers(hostManager.getConnection(), getPlaylistId(mediaType), callbackHandler);
                    showToast(R.string.added_to_queue);
                }
                return;
            }
            final HostConnection connection = hostManager.getConnection();
            PlaylistType.Item item = new PlaylistType.Item();
            FileLocation fl = mediaQueueFileLocation.poll();
            if (fl == null) return;
            item.file = fl.file;
            Playlist.Add action = new Playlist.Add(getPlaylistId(mediaType), item);
            action.execute(connection, new ApiCallback<String>() {
                @Override
                public void onSuccess(String result ) {
                    callbackHandler.post(queueMediaQueueFileLocations);
                }

                @Override
                public void onError(int errorCode, String description) {
                    if (!isResumed()) return;
                    UIUtils.showSnackbar(getView(), String.format(getString(R.string.error_queue_media_file), description));
                    callbackHandler.post(queueMediaQueueFileLocations);
                }
            }, callbackHandler);
        }
    };

    /**
     * Starts playing the given media file on the local device
     * @param filename Filename to start playing
     */
    private void playMediaFileLocally(final String filename) {
        FileDownloadHelper.MovieInfo movieDownloadInfo = new FileDownloadHelper.MovieInfo(null, filename);
        Uri uri = Uri.parse(movieDownloadInfo.getMediaUrl(hostManager.getHostInfo()));
        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
        if (mediaType.equalsIgnoreCase(Files.Media.VIDEO)) {
            intent.setDataAndType(uri, "video/*");
        } else if (mediaType.equalsIgnoreCase(Files.Media.MUSIC)) {
            intent.setDataAndType(uri, "audio/*");
        } else if (mediaType.equalsIgnoreCase(Files.Media.PICTURES)) {
            intent.setDataAndType(uri, "image/*");
        } else {
            intent.setDataAndType(uri, "application/*");
        }
        startActivity(intent);
    }

    /**
     * Queues the given media file on the active playlist, and starts it if nothing is playing
     * @param filename File to queue
     * @param confirm show a short "Added to queue" message when done
     */
    private void queueMediaFile(final String filename, final boolean confirm) {
        final HostConnection connection = hostManager.getConnection();
        PlaylistType.Item item = new PlaylistType.Item();
        item.file = filename;
        Playlist.Add action = new Playlist.Add(getPlaylistId(mediaType), item);
        action.execute(connection, new ApiCallback<String>() {
            @Override
            public void onSuccess(String result ) {
                startPlaylistIfNoActivePlayers(connection, getPlaylistId(mediaType), callbackHandler);
                if (confirm) showToast(R.string.added_to_queue);
            }

            @Override
            public void onError(int errorCode, String description) {
                if (!isResumed()) return;
                UIUtils.showSnackbar(getView(), String.format(getString(R.string.error_queue_media_file), description));
            }
        }, callbackHandler);
    }

    /**
     * Inserts the file right after the item that's playing now. If the matching playlist isn't the one
     * playing (or nothing plays), it's simply queued, which also starts it when Kodi is idle.
     * @param filename File to play next
     */
    private void playNextMediaFile(final String filename) {
        final HostConnection connection = hostManager.getConnection();
        final int playlistId = getPlaylistId(mediaType);

        new Player.GetActivePlayers().execute(connection, new ApiCallback<ArrayList<PlayerType.GetActivePlayersReturnType>>() {
            @Override
            public void onSuccess(ArrayList<PlayerType.GetActivePlayersReturnType> result) {
                PlayerType.GetActivePlayersReturnType activePlayer = null;
                for (PlayerType.GetActivePlayersReturnType player : result) {
                    if (!PlayerType.GetActivePlayersReturnType.PICTURE.equals(player.type)) {
                        activePlayer = player;
                        break;
                    }
                }
                if (activePlayer == null) {
                    queueMediaFile(filename, true);
                    return;
                }

                new Player.GetProperties(activePlayer.playerid, PlayerType.PropertyName.PLAYLISTID, PlayerType.PropertyName.POSITION)
                        .execute(connection, new ApiCallback<PlayerType.PropertyValue>() {
                    @Override
                    public void onSuccess(PlayerType.PropertyValue properties) {
                        if (properties == null || properties.playlistid != playlistId || properties.position < 0) {
                            queueMediaFile(filename, true);
                            return;
                        }
                        PlaylistType.Item item = new PlaylistType.Item();
                        item.file = filename;
                        new Playlist.Insert(playlistId, properties.position + 1, item).execute(connection, new ApiCallback<String>() {
                            @Override
                            public void onSuccess(String result) {
                                showToast(R.string.will_play_next);
                            }

                            @Override
                            public void onError(int errorCode, String description) {
                                if (!isResumed()) return;
                                UIUtils.showSnackbar(getView(), String.format(getString(R.string.error_queue_media_file), description));
                            }
                        }, callbackHandler);
                    }

                    @Override
                    public void onError(int errorCode, String description) {
                        queueMediaFile(filename, true);
                    }
                }, callbackHandler);
            }

            @Override
            public void onError(int errorCode, String description) {
                if (!isResumed()) return;
                UIUtils.showSnackbar(getView(), String.format(getString(R.string.error_get_active_player), description));
            }
        }, callbackHandler);
    }

    /**
     * Starts a playlist if no active players are playing
     * @param connection Host connection
     * @param playlistId PlaylistId to start
     * @param callbackHandler Handler on which to post method callbacks
     */
    private void startPlaylistIfNoActivePlayers(final HostConnection connection,
                                                final int playlistId,
                                                final Handler callbackHandler) {
        Player.GetActivePlayers action = new Player.GetActivePlayers();
        action.execute(connection, new ApiCallback<ArrayList<PlayerType.GetActivePlayersReturnType>>() {
            @Override
            public void onSuccess(ArrayList<PlayerType.GetActivePlayersReturnType> result ) {
                // find out if any player is running. If it is not, start one
                if (result.isEmpty()) {
                    Player.Open action = new Player.Open(Player.Open.TYPE_PLAYLIST, playlistId);
                    action.execute(connection, new ApiCallback<String>() {
                        @Override
                        public void onSuccess(String result) { }

                        @Override
                        public void onError(int errorCode, String description) {
                            if (!isResumed()) return;
                            UIUtils.showSnackbar(getView(), String.format(getString(R.string.error_play_media_file), description));
                        }
                    }, callbackHandler);
                }
            }

            @Override
            public void onError(int errorCode, String description) {
                if (!isResumed()) return;
                UIUtils.showSnackbar(getView(), String.format(getString(R.string.error_get_active_player), description));
            }
        }, callbackHandler);

    }

    /**
     * return the filename of a given path, if path is a directory, return directory name
     * @param path of the current file
     * @return filename or directory name
     */
    public static String getFilenameFromPath(final String path) {
        String p = path;
        String pathSymbol = "/";        // unix style
        if (path.contains("\\")) {
            pathSymbol = "\\";          // windows style
        }
        // if path ends with /, remove it
        if (path.endsWith(pathSymbol)) {
            p = path.substring(0, path.length() - 1);
        }
        if (p.lastIndexOf(pathSymbol) != -1) {
            p = p.substring(p.lastIndexOf(pathSymbol)+1);
        }
        return p;
    }

    private class MediaFileListAdapter extends RecyclerView.Adapter<ViewHolder> {
        Context ctx;
        int resource;
        List<FileLocation> fileLocationItems;
        // Everything Kodi listed, fileLocationItems is the sorted/filtered view of it
        List<FileLocation> allItems;

        /** Re-applies sort/filter/style to what Kodi listed */
        void applyView() {
            if (allItems != null) setFilelistItems(allItems);
            else notifyDataSetChanged();
        }

        int artWidth;
        int artHeight;
        final boolean showDate;

        private final View.OnClickListener itemMenuClickListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final int position = (Integer)v.getTag();
                if (fileLocationItems != null) {
                    final FileLocation loc = fileLocationItems.get(position);
                    if (!loc.isDirectory) {
                        // Check the favourite status when the menu opens, to label the entry right
                        MediaFavourites.isFavourite(requireContext(), loc.file, isFavourite -> {
                            if (!isAdded() || !v.isAttachedToWindow()) return;
                            final PopupMenu popupMenu = new PopupMenu(getActivity(), v);
                            popupMenu.getMenuInflater().inflate(R.menu.file_list_item, popupMenu.getMenu());
                            popupMenu.getMenu().add(Menu.NONE, R.id.action_file_details, 10, R.string.menu_file_details);
                            popupMenu.getMenu().add(Menu.NONE, R.id.action_favourite, 11,
                                                    isFavourite ? R.string.menu_remove_favourite : R.string.menu_add_favourite);
                            if (LibraryUpdater.supports(mediaType)) {
                                popupMenu.getMenu().add(Menu.NONE, R.id.action_library_edit, 12, R.string.menu_library_edit);
                            }
                            // Which picture this file shows in lists (an exception to the previews setting)
                            if (LibraryUpdater.supports(mediaType)) {
                                popupMenu.getMenu().add(Menu.NONE, R.id.action_list_picture, 16, R.string.menu_list_picture);
                            }
                            // Playlists (tags in Kodi's library: music videos and films only)
                            boolean video = Files.Media.VIDEO.equalsIgnoreCase(mediaType);
                            if (video && (loc.libraryType == null || TagPlaylists.supports(loc.libraryType))) {
                                popupMenu.getMenu().add(Menu.NONE, R.id.action_add_to_tag_playlist, 13, R.string.menu_add_to_playlist);
                            }
                            if (tagPlaylist != null && TagPlaylists.supports(loc.libraryType)) {
                                popupMenu.getMenu().add(Menu.NONE, R.id.action_remove_from_playlist, 14, R.string.menu_remove_from_playlist);
                            }
                            if (loc.libraryType == null && LibraryUpdater.supports(mediaType) &&
                                currentLocation != null && !isVirtualFolder(currentLocation.file)) {
                                popupMenu.getMenu().add(Menu.NONE, R.id.action_add_to_library, 15, R.string.menu_add_to_library);
                            }
                            popupMenu.setOnMenuItemClickListener(item -> {
                                int itemId = item.getItemId();
                                if (itemId == R.id.action_list_picture) {
                                    ListPictureChooser.show(requireContext(), loc.file, loc.artUrl,
                                                            loc.rawTitle != null ? loc.rawTitle : loc.title, mediaType,
                                                            () -> { if (isAdded()) getAdapter().notifyDataSetChanged(); });
                                    return true;
                                } else if (itemId == R.id.action_add_to_tag_playlist) {
                                    String folder = currentLocation != null && !isVirtualFolder(currentLocation.file) ?
                                                    currentLocation.file : null;
                                    PlaylistChooser.forFile(requireContext(), loc.file, loc.libraryType, loc.libraryId,
                                                            loc.rawTitle != null ? loc.rawTitle : loc.title, folder,
                                                            MediaFileListFragment.this::reloadAfterLibraryChange);
                                    return true;
                                } else if (itemId == R.id.action_remove_from_playlist) {
                                    final android.content.Context app = requireContext().getApplicationContext();
                                    TagPlaylists.removeFrom(requireContext(), loc.libraryType, loc.libraryId, tagPlaylist, (r, error) -> {
                                        Toast.makeText(app, error != null ? app.getString(R.string.library_error, error) :
                                                            app.getString(R.string.playlist_removed, tagPlaylist),
                                                       Toast.LENGTH_SHORT).show();
                                        reloadAfterLibraryChange();
                                    });
                                    return true;
                                } else if (itemId == R.id.action_add_to_library) {
                                    PlaylistChooser.addToLibrary(requireContext(), loc.file, currentLocation.file, null,
                                                                 MediaFileListFragment.this::reloadAfterLibraryChange);
                                    return true;
                                } else if (itemId == R.id.action_library_edit) {
                                    // Reload the folder from Kodi once saved, so the list shows the change
                                    LibraryEditor.editFile(requireContext(), loc.file, mediaType, () -> {
                                        if (isAdded() && currentLocation != null) browseDirectory(currentLocation, true);
                                    });
                                    return true;
                                } else if (itemId == R.id.action_file_details) {
                                    FileDetailsDialog.show(requireContext(), loc.file, mediaType);
                                    return true;
                                } else if (itemId == R.id.action_favourite) {
                                    MediaFavourites.toggle(requireContext(), loc.title, loc.file, loc.artUrl, isFavourite);
                                    return true;
                                } else if (itemId == R.id.action_queue_item) {
                                    queueMediaFile(loc.file, true);
                                    return true;
                                } else if (itemId == R.id.action_play_next_item) {
                                    playNextMediaFile(loc.file);
                                    return true;
                                } else if (itemId == R.id.action_play_item) {
                                    playMediaFile(loc.file);
                                    return true;
                                } else if (itemId == R.id.action_play_local_item) {
                                    playMediaFileLocally(loc.file);
                                    return true;
                                } else if (itemId == R.id.action_play_from_this_item) {
                                    mediaQueueFileLocation.clear();
                                    startPlaylistAfterQueueing = false;
                                    FileLocation fl;
                                    // start playing the selected one, then queue the rest
                                    for (int i = position + 1; i < fileLocationItems.size(); i++) {
                                        fl = fileLocationItems.get(i);
                                        if (!fl.isDirectory) {
                                            mediaQueueFileLocation.add(fl);
                                        }
                                    }
                                    playMediaFile(loc.file);
                                    return true;
                                }
                                return false;
                            });
                            popupMenu.show();
                        });
                    } else if (loc.file != null) {
                        showFolderMenu(v, loc);
                    }
                }
            }
        };

        MediaFileListAdapter(Context context, int resource) {
            super();
            this.ctx = context;
            this.resource = resource;
            this.fileLocationItems = null;

            // Get the art dimensions
            Resources resources = context.getResources();
            artWidth = (int)(resources.getDimension(R.dimen.filelist_art_width) /
                             UIUtils.IMAGE_RESIZE_FACTOR);
            artHeight = (int)(resources.getDimension(R.dimen.filelist_art_heigth) /
                              UIUtils.IMAGE_RESIZE_FACTOR);
            showDate = Settings.showFileDate(context);
        }

        /**
         * Manually set the items on the adapter
         * Calls notifyDataSetChanged()
         *
         * @param items list of files/directories
         */
        public void setFilelistItems(List<FileLocation> items) {
            // Keep what Kodi sent, show it sorted/filtered (see applyView)
            this.allItems = items;
            this.fileLocationItems = FileListView.apply(items, currentLocation != null, sortMode, sortDescending,
                                                        filterQuery, listStyle,
                                                        !Settings.foldersAmongFiles(ctx, mediaType));
            onShownItemsChanged(this.fileLocationItems);
            notifyDataSetChanged();
        }

        public List<FileLocation> getFileItemList() {
            if (fileLocationItems == null)
                return new ArrayList<>();
            return new ArrayList<>(fileLocationItems);
        }

        public FileLocation getItem(int position) {
            if (fileLocationItems == null) {
                return null;
            } else {
                return fileLocationItems.get(position);
            }
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(ctx)
                                      .inflate(resource, parent, false);
            return new ViewHolder(view, getContext(), hostManager, artWidth, artHeight, itemMenuClickListener, showDate);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            FileLocation fileLocation = this.getItem(position);
            if (fileLocation != null)
                holder.bindView(fileLocation, position, listStyle);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public int getItemCount() {
            if (fileLocationItems == null) {
                return 0;
            } else {
                return fileLocationItems.size();
            }
        }
    }

    /**
     * View holder pattern
     */
    private static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView art;
        TextView title;
        TextView details;
        TextView sizeDuration;
        TextView date;
        final boolean showDate;
        ImageView contextMenu;
        HostManager hostManager;
        int artWidth;
        int artHeight;
        Context context;

        ViewHolder(View itemView, Context context, HostManager hostManager, int artWidth, int artHeight,
                   View.OnClickListener itemMenuClickListener, boolean showDate) {
            super(itemView);
            this.showDate = showDate;
            this.context = context;
            this.hostManager = hostManager;
            this.artWidth = artWidth;
            this.artHeight = artHeight;
            art = itemView.findViewById(R.id.art);
            title = itemView.findViewById(R.id.title);
            details = itemView.findViewById(R.id.details);
            contextMenu = itemView.findViewById(R.id.list_context_menu);
            sizeDuration = itemView.findViewById(R.id.other_info);
            date = itemView.findViewById(R.id.date);
            contextMenu.setOnClickListener(itemMenuClickListener);
            // Long press opens the same menu as the overflow button
            itemView.setOnLongClickListener(v -> {
                if (contextMenu.getVisibility() != View.VISIBLE) return false;
                itemMenuClickListener.onClick(contextMenu);
                return true;
            });
        }

        public void bindView(FileLocation fileLocation, int position, String listStyle) {
            // What goes on the title/details lines depends on the list style
            String titleText = FileListView.displayTitle(fileLocation, listStyle);
            String detailsText = FileListView.displayDetails(fileLocation, listStyle);
            title.setText(UIUtils.applyMarkup(context, titleText));
            // Long titles/file names wrap to two lines (three without details) instead of being cut.
            // Always set: This used to be set only for some rows, and recycled rows kept whatever they had
            title.setSingleLine(false);
            title.setMaxLines(TextUtils.isEmpty(detailsText) && TextUtils.isEmpty(fileLocation.sizeDuration) ? 3 : 2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            setViewText(details, detailsText);
            // Size on the left, modification date on the right.
            // Without a size, the date takes the size's place so the layout stays anchored
            String dateText = showDate ? fileLocation.date : null;
            if (TextUtils.isEmpty(fileLocation.sizeDuration)) {
                setViewText(sizeDuration, dateText);
                setViewText(date, null);
            } else {
                setViewText(sizeDuration, fileLocation.sizeDuration);
                setViewText(date, dateText);
            }

            // A picture picked in Kore (folder picture, or a file's "picture in lists") wins
            String artUrl = fileLocation.artUrl;
            if (hostManager.getHostInfo() != null) {
                String folderArt = FolderArt.get(context, hostManager.getHostInfo().getId(), fileLocation.file);
                if (folderArt != null) artUrl = folderArt;
            }
            ArtLoader.load(context, hostManager, artUrl, fileLocation.title, art, artWidth, artHeight);
            // For the popup menu. folders have one too (folder image, library scan), ".." doesn't
            if (fileLocation.isDirectory && (fileLocation.file == null || "..".equals(fileLocation.title))) {
                contextMenu.setVisibility(View.GONE);
            } else {
                contextMenu.setVisibility(View.VISIBLE);
                contextMenu.setTag(position);
            }
        }

        private void setViewText(TextView v, String text) {
            v.setVisibility(TextUtils.isEmpty(text) ? View.GONE : View.VISIBLE);
            if (v.getVisibility() == View.VISIBLE)
                v.setText(UIUtils.applyMarkup(context, text));
        }
    }

    public static class FileLocation implements Parcelable {
        // Text to show on the list
        public String title;
        public final String details;
        public final String sizeDuration;
        // Not final, artwork can be filled in after Kodi's listing (see MusicVideoArtistArt)
        public String artUrl;
        // Last modification date, as Kodi reports it (yyyy-MM-dd HH:mm:ss)
        public final String date;
        // Raw info for list styles, sorting and filtering (see FileListView)
        public String rawTitle;
        public String artist;
        public String album;
        public long sizeBytes;
        public String modifiedFull;
        /** What Kodi's library knows this file as ("musicvideo", "movie", "episode", "song"), and its id
         *  there; null / -1 when it isn't in the library */
        public String libraryType;
        public int libraryId = -1;

        public final String file;
        public final boolean isDirectory;
        // This location parent, can be null
        public final FileLocation parentDirectory;
        // Whether this location should be considered root, in which case its not possible to go up
        public final boolean isRoot;

        public FileLocation(String title, String path, boolean isDir, FileLocation parentDirectory, boolean isRoot) {
            this(title, path, isDir, parentDirectory, isRoot, null, null, null);
        }

        public FileLocation(String title, String path, boolean isDir, FileLocation parentDirectory, boolean isRoot,
                            String details, String sizeDuration, String artUrl) {
            this(title, path, isDir, parentDirectory, isRoot, details, sizeDuration, artUrl, null);
        }

        public FileLocation(String title, String path, boolean isDir, FileLocation parentDirectory, boolean isRoot,
                            String details, String sizeDuration, String artUrl, String date) {
            this.title = title;
            this.file = path;
            this.isDirectory = isDir;
            this.parentDirectory = parentDirectory;
            this.isRoot = isRoot;

            this.details = details;
            this.sizeDuration = sizeDuration;
            this.artUrl = artUrl;
            this.date = date;
        }


        public static FileLocation newInstanceFromItemFile(Context context, ListType.ItemFile itemFile, FileLocation parentDirectory) {
            return newInstanceFromItemFile(context, itemFile, parentDirectory, null, Settings.PREVIEWS_OFF);
        }

        /**
         * @param filesMediaType media type of the Files tab, used when the file's mime type is unknown
         * @param previews one of the Settings.PREVIEWS_ values, whether to use Kodi-generated
         *                 previews (video frame / embedded cover) instead of, or in place of missing, artwork
         */
        public static FileLocation newInstanceFromItemFile(Context context, ListType.ItemFile itemFile, FileLocation parentDirectory,
                                                           String filesMediaType, String previews) {
            String DELIMITER = "  |  ";
            String title, details;
            int duration;

            switch (itemFile.type) {
                case ListType.ItemBase.TYPE_MOVIE:
                    title = itemFile.title;
                    details = itemFile.tagline;
                    duration = itemFile.runtime;
                    break;
                case ListType.ItemBase.TYPE_EPISODE:
                    title = itemFile.title;
                    details = String.format(context.getString(R.string.season_episode), itemFile.season, itemFile.episode);
                    duration = itemFile.runtime;
                    break;
                case ListType.ItemBase.TYPE_MUSIC_VIDEO: {
                    title = itemFile.title;
                    // No dangling "|" (or "null") when there's no album
                    String artists = Utils.listStringConcat(itemFile.artist, ", ");
                    details = TextUtils.isEmpty(itemFile.album) ? artists :
                              TextUtils.isEmpty(artists) ? itemFile.album : artists + DELIMITER + itemFile.album;
                    duration = itemFile.runtime;
                    break;
                }
                case ListType.ItemBase.TYPE_ALBUM:
                    title = itemFile.displayartist + DELIMITER + itemFile.album;
                    details = getFilenameFromPath(itemFile.file);
                    duration = itemFile.duration;
                    break;
                case ListType.ItemBase.TYPE_SONG:
                    title = itemFile.label;
                    details = getFilenameFromPath(itemFile.file);
                    duration = itemFile.duration;
                    break;
                case ListType.ItemBase.TYPE_PICTURE:
                default:
                    title = itemFile.label;
                    details = null;
                    duration = 0;
                    break;
            }

            boolean isDirectory = itemFile.filetype.equalsIgnoreCase(ListType.ItemFile.FILETYPE_DIRECTORY);
            String artUrl = itemFile.thumbnail;
            if (!isDirectory && !Settings.PREVIEWS_OFF.equals(previews)) {
                String previewType = KodiImageUrl.typeFor(itemFile.mimetype, filesMediaType);
                if (KodiImageUrl.TYPE_VIDEO.equals(previewType)) {
                    // Videos: a frame of their own, or their own picture, rather than a picture shared by many
                    // (music videos often all get the same artist picture); see PreviewArt
                    artUrl = PreviewArt.forVideo(itemFile.file, artUrl, previews);
                } else if (TextUtils.isEmpty(artUrl)) {
                    // Other files keep their artwork, or get Kodi's preview (embedded cover...)
                    String generated = KodiImageUrl.fromFile(itemFile.file, previewType);
                    if (generated != null) artUrl = generated;
                }
            }
            String sizeDuration = (itemFile.size > 0) && (duration > 0) ?
                                  UIUtils.formatTime(duration) + DELIMITER + UIUtils.formatFileSize(itemFile.size) :
                                  (itemFile.size > 0) ? UIUtils.formatFileSize(itemFile.size) :
                                  (duration > 0)? UIUtils.formatTime(duration) : null;
            FileLocation fileLocation = new FileLocation(title, itemFile.file,
                                    isDirectory,
                                    parentDirectory, false,
                                    details, sizeDuration, artUrl,
                                    isDirectory ? null : shortDate(itemFile.lastmodified));
            fileLocation.rawTitle = !TextUtils.isEmpty(itemFile.title) ? itemFile.title : itemFile.label;
            fileLocation.artist = (itemFile.artist != null && !itemFile.artist.isEmpty()) ?
                                  Utils.listStringConcat(itemFile.artist, ", ") : itemFile.displayartist;
            fileLocation.album = itemFile.album;
            fileLocation.sizeBytes = itemFile.size;
            fileLocation.modifiedFull = itemFile.lastmodified;
            if (!isDirectory && itemFile.id > 0 && LIBRARY_TYPES.contains(itemFile.type)) {
                fileLocation.libraryType = itemFile.type;
                fileLocation.libraryId = itemFile.id;
            }
            return fileLocation;
        }

        private static final java.util.List<String> LIBRARY_TYPES = java.util.Arrays.asList(
                ListType.ItemBase.TYPE_MUSIC_VIDEO, ListType.ItemBase.TYPE_MOVIE, ListType.ItemBase.TYPE_EPISODE,
                ListType.ItemBase.TYPE_SONG);

        /**
         * Kodi reports "yyyy-MM-dd HH:mm:ss", the seconds only eat room on the info line
         */
        static String shortDate(String kodiDate) {
            if (kodiDate != null && kodiDate.length() == 19 && kodiDate.charAt(10) == ' ' && kodiDate.charAt(16) == ':') {
                return kodiDate.substring(0, 16);
            }
            return kodiDate;
        }

        private FileLocation(Parcel in) {
            this.title = in.readString();
            this.file = in.readString();
            this.isDirectory = (in.readInt() != 0);

            this.details = in.readString();
            this.sizeDuration = in.readString();
            this.artUrl = in.readString();
            this.date = in.readString();
            this.rawTitle = in.readString();
            this.artist = in.readString();
            this.album = in.readString();
            this.sizeBytes = in.readLong();
            this.modifiedFull = in.readString();
            this.libraryType = in.readString();
            this.libraryId = in.readInt();

            this.isRoot = (in.readInt() != 0);
            this.parentDirectory = in.readParcelable(getClass().getClassLoader());
        }

        public int describeContents() {
            return 0;
        }

        public void writeToParcel(Parcel out, int flags) {
            out.writeString(title);
            out.writeString(file);
            out.writeInt(isDirectory ? 1 : 0);

            out.writeString(details);
            out.writeString(sizeDuration);
            out.writeString(artUrl);
            out.writeString(date);
            out.writeString(rawTitle);
            out.writeString(artist);
            out.writeString(album);
            out.writeLong(sizeBytes);
            out.writeString(modifiedFull);
            out.writeString(libraryType);
            out.writeInt(libraryId);

            out.writeInt(isRoot ? 1 : 0);
            out.writeParcelable(parentDirectory, flags);
        }

        public static final Parcelable.Creator<FileLocation> CREATOR = new Parcelable.Creator<FileLocation>() {
            public FileLocation createFromParcel(Parcel in) {
                return new FileLocation(in);
            }

            public FileLocation[] newArray(int size) {
                return new FileLocation[size];
            }
        };
    }
}

