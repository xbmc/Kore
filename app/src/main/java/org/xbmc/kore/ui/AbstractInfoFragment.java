/*
 * Copyright 2015 Martijn Brekhof. All rights reserved.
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

package org.xbmc.kore.ui;

import android.Manifest;
import android.animation.Animator;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.preference.PreferenceManager;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import androidx.transition.Transition;
import androidx.transition.TransitionInflater;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;
import org.xbmc.kore.R;
import org.xbmc.kore.Settings;
import org.xbmc.kore.databinding.FragmentMediaInfoBinding;
import org.xbmc.kore.host.HostConnectionObserver;
import org.xbmc.kore.host.HostInfo;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.ApiException;
import org.xbmc.kore.jsonrpc.event.MediaSyncEvent;
import org.xbmc.kore.jsonrpc.method.Player;
import org.xbmc.kore.jsonrpc.type.PlaylistType;
import org.xbmc.kore.service.library.LibrarySyncService;
import org.xbmc.kore.service.library.SyncItem;
import org.xbmc.kore.service.library.SyncUtils;
import org.xbmc.kore.ui.sections.remote.RemoteActivity;
import org.xbmc.kore.utils.LogUtils;
import org.xbmc.kore.utils.UIUtils;
import org.xbmc.kore.utils.Utils;

import java.util.Locale;

abstract public class AbstractInfoFragment
        extends AbstractFragment
        implements SwipeRefreshLayout.OnRefreshListener,
                   SyncUtils.OnServiceListener,
                   HostConnectionObserver.ConnectionStatusObserver {
    private static final String TAG = LogUtils.makeLogTag(AbstractInfoFragment.class);

    public interface fabPlayProvider {
        FloatingActionButton getFABPlay();
    }

    private FragmentMediaInfoBinding binding;
    private FloatingActionButton fabPlay = null;

    private HostManager hostManager;
    private HostInfo hostInfo;
    private ServiceConnection serviceConnection;
    private boolean expandDescription;
    private ViewTreeObserver.OnScrollChangedListener onScrollChangedListener;

    protected String[] seenButtonLabels;
    protected String[] pinButtonLabels;
    protected String[] enableButtonLabels;

    /**
     * Handler on which to post RPC callbacks
     */
    private final Handler callbackHandler = new Handler(Looper.getMainLooper());

    // Permission check callback
    private final ActivityResultLauncher<String> downloadFilesPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    binding.infoActionDownload.performClick();
                } else {
                    UIUtils.showSnackbar(getView(), R.string.write_storage_permission_denied);
                }
            });

    /**
     * Set args with {@link DataHolder} to provide the required info after creating a new instance of this Fragment
     */
    public AbstractInfoFragment() {
        super();
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        hostManager = HostManager.getInstance(requireContext());
        hostInfo = hostManager.getHostInfo();

        seenButtonLabels = new String[] { getString(R.string.unwatched_status), getString(R.string.watched_status) };
        pinButtonLabels = new String[] { getString(R.string.unpinned_status), getString(R.string.pinned_status) };
        enableButtonLabels = new String[] { getString(R.string.disabled_status), getString(R.string.enabled_status) };
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        binding = FragmentMediaInfoBinding.inflate(inflater, container, false);

        if (savedInstanceState == null) {
            FragmentManager fragmentManager = getChildFragmentManager();
            Fragment fragment = fragmentManager.findFragmentById(R.id.media_additional_info);
            if (fragment == null) {
                fragment = getAdditionalInfoFragment();
                if (fragment != null) {
                    fragmentManager.beginTransaction()
                                   .add(R.id.media_additional_info, fragment)
                                   .commit();
                }
            }
        }
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        setHasOptionsMenu(true);

        Bundle args = getArguments();
        String transitionName = (args == null) ? null :
                                args.getString(BaseMediaActivity.IMAGE_TRANS_NAME, null);

        if (transitionName != null) {
            // If there's a transition name setup up the shared element and fragment transition, and postpone them
            TransitionInflater transitionInflater = TransitionInflater.from(requireContext());

            // Shared element transition
            Transition seEnterTransition = transitionInflater.inflateTransition(R.transition.shared_element_image_enter);
            setSharedElementEnterTransition(seEnterTransition);
            binding.poster.setTransitionName(transitionName);

            // Fragment enter and return transition
            Transition enterTransition = transitionInflater.inflateTransition(R.transition.fragment_info_poster_enter),
                    returnTransition = transitionInflater.inflateTransition(R.transition.fragment_info_poster_enter);
            int enterDuration = getResources().getInteger(R.integer.fragment_enter_after_exit_animation_duration),
                    startDelay = getResources().getInteger(R.integer.fragment_enter_after_exit_start_offset),
                    returnDuration = getResources().getInteger(R.integer.fragment_popexit_animation_duration);
            enterTransition.setDuration(enterDuration);
            enterTransition.setStartDelay(startDelay);
            returnTransition.setDuration(returnDuration);
            setEnterTransition(enterTransition);
            setReturnTransition(returnTransition);

            postponeEnterTransition();
        }

        binding.swipeRefreshLayout.setOnRefreshListener(this);
        binding.swipeRefreshLayout.setEnabled(getSyncType() != null);

        // Inline play action, mirroring the FAB (same listener). Hidden if the FAB is disabled for this item
        View.OnClickListener playListener = getFABClickListener();
        boolean hasPlay = playListener != null;
        if (hasPlay) {
            binding.infoActionPlay.setVisibility(View.VISIBLE);
            binding.infoActionPlay.setOnClickListener(playListener);
        }

        boolean hasButtons = setupInfoActionsBar();
        binding.infoActionsBar.setVisibility((hasButtons || hasPlay) ? View.VISIBLE : View.GONE);
        binding.infoActionsBar.addOnLayoutChangeListener(
                (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> v.post(this::arrangeInfoActions));
        setupActionTooltips();

        /* Fade and parallax the hero art when scroll changes */
        final float fadeDistance = getResources().getDimension(R.dimen.info_hero_fade_distance);
        onScrollChangedListener = () -> {
            if (binding == null) return;
            float scrollY = binding.mediaPanel.getScrollY();
            binding.infoHero.setAlpha(Utils.clamp(1 - (scrollY / fadeDistance), 0, 1));
            binding.infoHero.setTranslationY(-0.5f * scrollY);
        };
        binding.mediaPanel.getViewTreeObserver().addOnScrollChangedListener(onScrollChangedListener);

        setupEdgeToEdge();
    }

    /**
     * Lets the content scroll behind the navigation bar: fragment_container leaves the bottom system bar inset to its
     * content (see UIUtils.applyDefaultWindowInsets), so the scroll view (clipToPadding off) adds it to its bottom
     * padding. This applies whether this fragment is hosted in fragment_container directly or as a tab page.
     */
    private void setupEdgeToEdge() {
        binding.mediaPanel.setClipToPadding(false);
        UIUtils.applyBottomSystemBarInsetAsPadding(binding.mediaPanel);
    }

    /**
     * Lays the play button and the icon buttons out in one row, or, if the play button's label wouldn't fit beside
     * the icon buttons (narrow screen, long translation), the play button full width with the icon buttons below
     * it. The icon buttons' row has the same width either way, so the decision doesn't depend on the current
     * arrangement.
     */
    private void arrangeInfoActions() {
        if (binding == null) return;
        LinearLayout bar = binding.infoActionsBar;
        MaterialButton play = binding.infoActionPlay;
        LinearLayout secondary = binding.infoActionsSecondary;
        if (bar.getWidth() == 0) return;

        boolean hasPlay = play.getVisibility() == View.VISIBLE;
        boolean hasSecondary = false;
        for (int i = 0; i < secondary.getChildCount(); i++) {
            if (secondary.getChildAt(i).getVisibility() == View.VISIBLE) {
                hasSecondary = true;
                break;
            }
        }
        int spacing = getResources().getDimensionPixelSize(R.dimen.info_action_spacing);

        boolean stacked = false;
        if (hasPlay && hasSecondary) {
            int available = bar.getWidth() - bar.getPaddingStart() - bar.getPaddingEnd()
                            - secondary.getWidth() - spacing;
            int iconWidth = (play.getIcon() == null) ? 0 : play.getIconSize() + play.getIconPadding();
            int required = (int)Math.ceil(play.getPaint().measureText(play.getText().toString()))
                           + iconWidth + play.getPaddingStart() + play.getPaddingEnd();
            stacked = required > available;
        }

        int orientation = stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL;
        if (bar.getOrientation() == orientation) return;

        bar.setOrientation(orientation);
        LinearLayout.LayoutParams playLayoutParams = (LinearLayout.LayoutParams) play.getLayoutParams();
        playLayoutParams.width = stacked ? ViewGroup.LayoutParams.MATCH_PARENT : 0;
        playLayoutParams.weight = stacked ? 0 : 1;
        playLayoutParams.setMarginEnd(stacked ? 0 : spacing);
        play.setLayoutParams(playLayoutParams);
        LinearLayout.LayoutParams secondaryLayoutParams = (LinearLayout.LayoutParams) secondary.getLayoutParams();
        secondaryLayoutParams.topMargin = stacked ? getResources().getDimensionPixelSize(R.dimen.kore_spacing_m) : 0;
        secondary.setLayoutParams(secondaryLayoutParams);
    }

    /**
     * Shows the fanart hero with the poster overlapping its bottom, or collapses it so that the poster and title
     * start just below the app bar
     */
    private void setHeroArtShown(boolean shown) {
        if (binding == null) return;
        boolean isShown = binding.infoHero.getVisibility() == View.VISIBLE;
        if (shown == isShown) return;

        Resources resources = getResources();
        binding.infoHero.setVisibility(shown ? View.VISIBLE : View.GONE);
        ViewGroup.MarginLayoutParams groupLayoutParams =
                (ViewGroup.MarginLayoutParams) binding.mediaPanelGroup.getLayoutParams();
        groupLayoutParams.topMargin = resources.getDimensionPixelSize(
                shown ? R.dimen.info_hero_content_top : R.dimen.info_no_hero_content_top);
        binding.mediaPanelGroup.setLayoutParams(groupLayoutParams);
        binding.infoTitleGuideline.setGuidelineBegin(
                shown ? resources.getDimensionPixelSize(R.dimen.info_hero_title_top) : 0);
    }

    /**
     * The secondary actions are icon only buttons, so show their label as a tooltip on long press
     */
    private void setupActionTooltips() {
        MaterialButton[] buttons = {
                binding.infoActionPin, binding.infoActionEnable, binding.infoActionWatched,
                binding.infoActionDownload, binding.infoActionStream, binding.infoActionQueue
        };
        for (MaterialButton button : buttons) {
            TooltipCompat.setTooltipText(button, button.getContentDescription());
        }
    }

    /**
     * Sets the label of an icon only action button (content description and tooltip)
     */
    private void setActionLabel(MaterialButton button, String label) {
        button.setContentDescription(label);
        TooltipCompat.setTooltipText(button, label);
    }

    @Override
    public void onCreateOptionsMenu(@NonNull Menu menu, MenuInflater inflater) {
        inflater.inflate(R.menu.refresh_item, menu);
        super.onCreateOptionsMenu(menu, inflater);
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getSyncType() != null) {
            serviceConnection = SyncUtils.connectToLibrarySyncService(getActivity(), this);
        }
        // Force the exit view to invisible
        binding.exitTransitionView.setVisibility(View.INVISIBLE);
    }

    @Override
    public void onResume() {
        super.onResume();
        // The activity's play FAB is only used when there's no inline play button (which shows the same action)
        View.OnClickListener listener = getFABClickListener();
        if (getActivity() instanceof fabPlayProvider && listener != null && !hasInlinePlayButton()) {
            fabPlay = ((fabPlayProvider) getActivity()).getFABPlay();
            fabPlay.setOnClickListener(listener);
        }
        hostManager.getHostConnectionObserver().registerConnectionStatusObserver(this);
    }

    @Override
    public void onPause() {
        if (fabPlay != null) {
            fabPlay.setOnClickListener(null);
            fabPlay.hide();
        }
        hostManager.getHostConnectionObserver().unregisterConnectionStatusObserver(this);
        super.onPause();
    }

    @Override
    public void onStop() {
        if (getSyncType() != null) {
            SyncUtils.disconnectFromLibrarySyncService(requireContext(), serviceConnection);
        }
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        binding.mediaPanel.getViewTreeObserver().removeOnScrollChangedListener(onScrollChangedListener);
        binding = null;
        super.onDestroyView();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
//        outState.putInt(BUNDLE_KEY_APIMETHOD_PENDING, methodId);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_refresh) {
            onRefresh();
        }
        return super.onOptionsItemSelected(item);
    }

    /*
     * Swipe refresh layout callback
     */
    /** {@inheritDoc} */
    @Override
    public void onRefresh () {
        if (getSyncType() == null) {
            binding.swipeRefreshLayout.setRefreshing(false);
            return;
        }
        startSync(false);
    }

    protected void startSync(boolean silentRefresh) {
        LogUtils.LOGD(TAG, "Starting sync. Silent? " + silentRefresh);

        if (hostInfo == null) {
            binding.swipeRefreshLayout.setRefreshing(false);
            UIUtils.showSnackbar(getView(), R.string.no_xbmc_configured);
            return;
        }

        if (!silentRefresh)
            binding.swipeRefreshLayout.setRefreshing(true);
        // Start the syncing process
        Intent syncIntent = new Intent(requireContext(), LibrarySyncService.class);
        syncIntent.putExtra(getSyncType(), true);
        Bundle syncExtras = getSyncExtras();
        if (syncExtras != null) {
            syncIntent.putExtras(syncExtras);
        }

        Bundle syncItemParams = new Bundle();
        syncItemParams.putBoolean(LibrarySyncService.SILENT_SYNC, silentRefresh);
        syncIntent.putExtra(LibrarySyncService.SYNC_ITEM_PARAMS, syncItemParams);

        requireContext().startService(syncIntent);
    }

    /**
     * Should return the {@link LibrarySyncService} SyncType that a refresh initiates.
     * Setting it to null disables syncing
     * @return {@link LibrarySyncService} SyncType
     */
    protected abstract String getSyncType();

    /**
     * Should return the extras to pass to syncing process. Specifically, if syncing a sinle item, should return
     * the {@link LibrarySyncService} syncID and itemId for the item.
     * @return Extras to pass to {@link LibrarySyncService}
     */
    protected Bundle getSyncExtras() {
        return null;
    }

    /**
     * Called when a sync process ends, overwrite to refresh information
     * @param event MediaSyncEvent that just ended
     */
    protected void onSyncProcessEnded(MediaSyncEvent event) { }

    @Override
    public void onServiceConnected(LibrarySyncService librarySyncService) {
        if (getSyncType() == null)
            return;

        SyncItem syncItem = SyncUtils.getCurrentSyncItem(librarySyncService,
                                                         hostManager.getHostInfo(),
                                                         getSyncType());
        if (syncItem != null) {
            boolean silentRefresh = syncItem.getSyncParams() != null &&
                                    syncItem.getSyncParams().getBoolean(LibrarySyncService.SILENT_SYNC, false);
            if (!silentRefresh)
                binding.swipeRefreshLayout.setRefreshing(true);
        }
    }

    /**
     * Event bus post. Called when the syncing process ended
     * @param event Media Sync Event
     */
    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEventBusPost(MediaSyncEvent event) {
        if (!isResumed() || !event.syncType.equals(getSyncType()))
            return;

        boolean silentSync = false;
        if (event.syncExtras != null) {
            silentSync = event.syncExtras.getBoolean(LibrarySyncService.SILENT_SYNC, false);
        }

        binding.swipeRefreshLayout.setRefreshing(false);
        onSyncProcessEnded(event);

        if (event.status == MediaSyncEvent.STATUS_SUCCESS) {
            if (!silentSync) {
                UIUtils.showSnackbar(getView(), R.string.sync_successful);
            }
        } else if (!silentSync) {
            String msg = (event.errorCode == ApiException.API_ERROR) ?
                         String.format(getString(R.string.error_while_syncing), event.errorMessage) :
                         getString(R.string.unable_to_connect_to_xbmc);
            UIUtils.showSnackbar(getView(), msg);
        }
    }

    /**
     * Hide/Disable UI elements that don't make sense without a connection
     */
    @Override
    public void onConnectionStatusError(int errorCode, String description) {
        if (fabPlay != null) {
            fabPlay.setEnabled(false);
            if (fabPlay.isOrWillBeShown())
                fabPlay.hide();
        }
        binding.swipeRefreshLayout.setEnabled(false);
        setInfoActionButtonsEnabledState(false);
    }

    /**
     * Show/Enable UI elements relevant when there's a connection
     */
    @Override
    public void onConnectionStatusSuccess() {
        if (fabPlay != null) {
            fabPlay.setEnabled(true);
            fabPlay.setTranslationY(0);
            if (fabPlay.isOrWillBeHidden()) {
                fabPlay.show();
            }
        }
        binding.swipeRefreshLayout.setEnabled(getSyncType() != null);
        setInfoActionButtonsEnabledState(true);
    }

    @Override
    public void onConnectionStatusNoResultsYet() {
    }

    private void setInfoActionButtonsEnabledState(boolean enabled) {
        setButtonEnabledState(binding.infoActionPlay, enabled);
        setButtonEnabledState(binding.infoActionDownload, enabled);
        setButtonEnabledState(binding.infoActionEnable, enabled);
        setButtonEnabledState(binding.infoActionPin, enabled);
        setButtonEnabledState(binding.infoActionStream, enabled);
        setButtonEnabledState(binding.infoActionQueue, enabled);
        setButtonEnabledState(binding.infoActionWatched, enabled);
    }

    private void setButtonEnabledState(MaterialButton button, boolean enabled) {
        if (button.getVisibility() == View.VISIBLE) {
            button.setEnabled(enabled);
        }
    }

    protected void setFabState(boolean enabled) {
        if (fabPlay != null) {
            fabPlay.setEnabled(enabled);
        }
        if (binding != null) {
            setButtonEnabledState(binding.infoActionPlay, enabled);
        }
    }

    protected void streamItemFromKodi(String url, String type) {
        Uri uri = Uri.parse(url);
        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
        intent.setDataAndType(uri, type);
        startActivity(intent);
    }

    protected void playItemOnKodi(PlaylistType.Item item) {
        if (item == null) {
            UIUtils.showSnackbar(getView(), R.string.no_item_available_to_play);
            return;
        }

        new Player.Open(item).execute(
                HostManager.getInstance(requireContext()).getConnection(),
                new ApiCallback<String>() {
                    @Override
                    public void onSuccess(String result) {
                        if (!isAdded()) return;
                        animateSwitchToRemote();
                    }

                    @Override
                    public void onError(int errorCode, String description) {
                        if (!isResumed()) return;
                        UIUtils.showSnackbar(getView(), R.string.unable_to_connect_to_xbmc);
                    }
                },
                callbackHandler);
    }

    /**
     * Check wether the remote should be shown and animate the switch to it
     */
    protected void animateSwitchToRemote() {
        if (binding == null) return;
        boolean switchToRemote = PreferenceManager
                .getDefaultSharedPreferences(requireContext())
                .getBoolean(Settings.KEY_PREF_SWITCH_TO_REMOTE_AFTER_MEDIA_START,
                            Settings.DEFAULT_PREF_SWITCH_TO_REMOTE_AFTER_MEDIA_START);
        // The reveal starts from the play button that was used: the inline one, or else the activity's FAB
        View origin = hasInlinePlayButton() ? binding.infoActionPlay : fabPlay;
        if (switchToRemote && origin != null && origin.isAttachedToWindow()) {
            int[] originLocation = new int[2], revealLocation = new int[2];
            origin.getLocationInWindow(originLocation);
            binding.exitTransitionView.getLocationInWindow(revealLocation);
            int cx = originLocation[0] - revealLocation[0] + origin.getWidth() / 2;
            int cy = originLocation[1] - revealLocation[1] + origin.getHeight() / 2;
            final Intent launchIntent = new Intent(requireContext(), RemoteActivity.class);

            // Show the animation
            // Cover the whole view, whose farthest corner may be further away than its size if the origin is off it
            int width = binding.exitTransitionView.getWidth(), height = binding.exitTransitionView.getHeight();
            int endRadius = (int) Math.ceil(Math.hypot(Math.max(Math.abs(cx), Math.abs(width - cx)),
                                                       Math.max(Math.abs(cy), Math.abs(height - cy))));
            Animator exitAnim = ViewAnimationUtils.createCircularReveal(binding.exitTransitionView,
                                                                        cx, cy, 0, endRadius);
            exitAnim.setDuration(200);
            exitAnim.addListener(new Animator.AnimatorListener() {
                @Override
                public void onAnimationStart(Animator animation) {}

                @Override
                public void onAnimationEnd(Animator animation) { requireContext().startActivity(launchIntent);}

                @Override
                public void onAnimationCancel(Animator animation) {}

                @Override
                public void onAnimationRepeat(Animator animation) {}
            });
            binding.exitTransitionView.setVisibility(View.VISIBLE);
            exitAnim.start();
        }
    }

    /**
     * @return Whether the inline play button (info_action_play) is shown, in which case the activity's FAB isn't
     */
    private boolean hasInlinePlayButton() {
        return binding != null && binding.infoActionPlay.getVisibility() == View.VISIBLE;
    }

    protected HostManager getHostManager() {
        return hostManager;
    }

    protected HostInfo getHostInfo() {
        return hostInfo;
    }

    /**
     * Call this when ready to provide the title, undertitle, details, description, etc.
     */
    @SuppressLint("StringFormatInvalid")
    protected void updateView(DataHolder dataHolder) {
        binding.mediaTitle.setText(dataHolder.getTitle());
        binding.mediaTitle.post(UIUtils.getMarqueeToggleableAction(binding.mediaTitle));
        binding.mediaUndertitle.setText(dataHolder.getUnderTitle());

        // Images
        DisplayMetrics displayMetrics = new DisplayMetrics();
        requireActivity().getWindowManager().getDefaultDisplay().getMetrics(displayMetrics);

        Resources resources = requireActivity().getResources();

        int posterWidth, posterHeight;
        if (dataHolder.getSquarePoster()) {
            posterWidth = resources.getDimensionPixelOffset(R.dimen.info_hero_poster_square_size);
            posterHeight = posterWidth;
        } else {
            posterWidth = resources.getDimensionPixelOffset(R.dimen.info_hero_poster_width);
            posterHeight = resources.getDimensionPixelOffset(R.dimen.info_hero_poster_height);
        }
        binding.poster.getLayoutParams().width = posterWidth;
        binding.poster.getLayoutParams().height = posterHeight;
        UIUtils.loadImageWithCharacterAvatar(getActivity(), hostManager,
                                             dataHolder.getPosterUrl(), dataHolder.getTitle(),
                                             binding.poster, posterWidth, posterHeight);

        int artHeight = resources.getDimensionPixelOffset(R.dimen.info_hero_art_height);
        // The hero may be collapsed (no art on a previous load), so don't rely on it being measured
        int artWidth = binding.mediaArt.getWidth();
        if (artWidth == 0) artWidth = binding.getRoot().getWidth();
        if (artWidth == 0) artWidth = displayMetrics.widthPixels;

        String heroArtUrl = TextUtils.isEmpty(dataHolder.getFanArtUrl()) ?
                            dataHolder.getPosterUrl() : dataHolder.getFanArtUrl();
        // Without art the hero would be an empty band above the poster: collapse it, so the poster and title
        // start just below the app bar. No art at all is known now (before the enter transition starts); an image
        // that fails to load collapses the hero once the load fails
        if (TextUtils.isEmpty(heroArtUrl)) setHeroArtShown(false);
        UIUtils.loadImageIntoImageview(hostManager, heroArtUrl, binding.mediaArt, artWidth, artHeight,
                                       new com.squareup.picasso.Callback() {
                                           @Override
                                           public void onSuccess() { setHeroArtShown(true); }

                                           @Override
                                           public void onError(Exception e) { setHeroArtShown(false); }
                                       });

        if (!TextUtils.isEmpty(dataHolder.getSearchTerms())) {
            binding.poster.setOnClickListener(v -> Utils.launchWebSearchForTerms(requireContext(), dataHolder.getSearchTerms()));
        }

        int sectionVisibility;
        // Description
        if (!TextUtils.isEmpty(dataHolder.getDescription())) {
            sectionVisibility = View.VISIBLE;

            final int iconCollapseResId = R.drawable.ic_round_expand_more_24;
            final int iconExpandResId = R.drawable.ic_round_expand_less_24;
            View.OnClickListener toggleDescription = v -> {
                binding.mediaDescription.toggle();
                binding.showAll.setImageResource(binding.mediaDescription.isExpanded() ? iconCollapseResId : iconExpandResId);
            };
            binding.mediaDescription.setOnClickListener(toggleDescription);
            binding.showAll.setOnClickListener(toggleDescription);
            binding.mediaDescription.setText(dataHolder.getDescription());
            // Expand interferes with transitions, so ignore it
//            if (expandDescription) {
//                binding.mediaDescription.expand();
//                binding.showAll.setImageResource(iconExpandResId);
//            }
        } else {
            sectionVisibility = View.GONE;
        }
        binding.mediaDescription.setVisibility(sectionVisibility);
        binding.showAll.setVisibility(sectionVisibility);
        binding.infoDescriptionHeader.setVisibility(sectionVisibility);
        binding.infoDescriptionCard.setVisibility(sectionVisibility);

        // Rating and details
        if (dataHolder.getRating() > 0) {
            sectionVisibility = View.VISIBLE;

            binding.rating.setText(String.format(Locale.getDefault(), "%01.01f", dataHolder.getRating()));
            if (dataHolder.getVotes() != null) {
                binding.ratingVotes.setText(String.format(getString(R.string.votes), dataHolder.getVotes()));
            }
        } else {
            sectionVisibility = View.GONE;
        }
        binding.rating.setVisibility(sectionVisibility);
        binding.ratingVotes.setVisibility(sectionVisibility);

        if (!TextUtils.isEmpty(dataHolder.getDetails())) {
            sectionVisibility = View.VISIBLE;
            binding.mediaDetailsRight.setText(dataHolder.getDetails());
        } else {
            sectionVisibility = View.GONE;
        }
        binding.mediaDetailsRight.setVisibility(sectionVisibility);

        startPostponedEnterTransition();
    }

    /**
     * Listener to set in the Download button. Setting this will add the button to the UI
     * @param listener Click listener to be called when user clicks the download button.
     * Use {@link #setDownloadButtonState(boolean)} to set the state of the button
     */
    protected void setOnDownloadClickListener(final View.OnClickListener listener) {
        binding.infoActionDownload.setVisibility(View.VISIBLE);
        binding.infoActionDownload.setOnClickListener(view -> {
            if (checkStoragePermission()) {
                if (Settings.allowedDownloadNetworkTypes(getActivity()) != 0) {
                    listener.onClick(view);
                } else {
                    UIUtils.showSnackbar(getView(), R.string.no_connection_type_selected);
                }
            }
        });
    }

    /**
     * Listener to set in the Stream button. Setting this will add the button to the UI
     * @param listener Click listener to call
     */
    protected void setOnStreamClickListener(View.OnClickListener listener) {
        binding.infoActionStream.setVisibility(View.VISIBLE);
        binding.infoActionStream.setOnClickListener(listener);
    }

    /**
     * Listener to set in the Queue button. Setting this will add the button to the UI
     * @param listener Click listener to call
     */
    protected void setOnQueueClickListener(View.OnClickListener listener) {
        binding.infoActionQueue.setVisibility(View.VISIBLE);
        binding.infoActionQueue.setOnClickListener(listener);
    }

    /**
     * Listener to set in the Watched button. Setting this will add the button to the UI
     * Use {@link #setWatchedButtonState(boolean)} to set the state of the button
     * @param listener Click listener to call
     */
    protected void setOnWatchedClickListener(final View.OnClickListener listener) {
        setupToggleButton(binding.infoActionWatched, listener);
    }

    /**
     * Listener to set in the Pin button. Setting this will add the button to the UI
     * Use {@link #setPinButtonState(boolean)} to set the state of the button
     * @param listener Click listener to call
     */
    protected void setOnPinClickedListener(final View.OnClickListener listener) {
        setupToggleButton(binding.infoActionPin, listener);
    }

    /**
     * Listener to set in the Enable button. Setting this will add the button to the UI
     * Use {@link #setEnableButtonState(boolean)} to set the state of the button
     * @param listener Click listener to call
     */
    protected void setOnEnableClickListener(final View.OnClickListener listener) {
        setupToggleButton(binding.infoActionEnable, listener);
    }

    private void setupToggleButton(final MaterialButton button, final View.OnClickListener listener) {
        button.setVisibility(View.VISIBLE);
        button.setTag(false);
        button.setOnClickListener(listener);
    }

    /**
     * Set the state of the Download button
     * @param state true if item has been downloaded, false otherwise
     */
    protected void setDownloadButtonState(boolean state) {
        setToggleButtonState(binding.infoActionDownload, state);
    }

    /**
     * Set the state of the Watched button
     * @param state true if item has been watched/listened too, false otherwise
     */
    protected void setWatchedButtonState(boolean state) {
        setActionLabel(binding.infoActionWatched, seenButtonLabels[state ? 1 : 0]);
        setToggleButtonState(binding.infoActionWatched, state);
    }

    /**
     * Set the state of the Pin button
     * @param state true if item has been pinned, false otherwise
     */
    protected void setPinButtonState(boolean state) {
        setActionLabel(binding.infoActionPin, pinButtonLabels[state ? 1 : 0]);
        setToggleButtonState(binding.infoActionPin, state);
    }

    /**
     * Set the state of the Enable button
     * @param state true if item has been enabled, false otherwise
     */
    protected void setEnableButtonState(boolean state) {
        setActionLabel(binding.infoActionEnable, enableButtonLabels[state ? 1 : 0]);
        setToggleButtonState(binding.infoActionEnable, state);
    }

    private void setToggleButtonState(MaterialButton button, boolean state) {
        button.setChecked(state);
        button.setTag(state);
    }

    private boolean checkStoragePermission() {
        // R or later (API Level 30+) doesn't need WRITE_EXTERNAL_STORAGE to write on the default external public dirs
        // Up until Q (API Level 29), we opt out of scoped storage and explicitly ask for `permission.WRITE_EXTERNAL_STORAGE`
        boolean hasStoragePermission =
                Utils.isROrLater() ||
                ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;

        if (!hasStoragePermission) {
            downloadFilesPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE);
            return false;
        }

        return true;
    }

    protected void setExpandDescription(boolean expandDescription) {
        this.expandDescription = expandDescription;
    }

    abstract protected AbstractFragment getAdditionalInfoFragment();

    /**
     * Called when the media action bar actions are available and
     * you can use {@link #setOnQueueClickListener(View.OnClickListener)},
     * {@link #setOnWatchedClickListener(View.OnClickListener)},
     * {@link #setOnDownloadClickListener(View.OnClickListener)},
     * {@link #setOnEnableClickListener(View.OnClickListener)},
     * and {@link #setOnPinClickedListener(View.OnClickListener)} to enable
     * one or more actions.
     * @return true if media action bar should be visible, false otherwise
     */
    abstract protected boolean setupInfoActionsBar();

    /**
     * Called to get the click listener to set on the FAB
     * Return null to disable the FAB
     * @return Click listener to set on the FAB, null to disable
     */
    abstract protected View.OnClickListener getFABClickListener();
}
