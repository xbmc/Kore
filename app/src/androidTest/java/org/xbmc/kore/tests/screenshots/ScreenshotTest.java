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

package org.xbmc.kore.tests.screenshots;

import static androidx.test.espresso.Espresso.onIdle;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.typeText;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isRoot;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;
import static org.xbmc.kore.testutils.TestUtils.createMusicItem;
import static org.xbmc.kore.testutils.TestUtils.createVideoItem;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.AutoCompleteTextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.espresso.contrib.RecyclerViewActions;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.rule.ActivityTestRule;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.tabs.TabLayout;

import org.hamcrest.Matcher;
import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TestName;
import org.xbmc.kore.R;
import org.xbmc.kore.Settings;
import org.xbmc.kore.testhelpers.EspressoTestUtils;
import org.xbmc.kore.testhelpers.Utils;
import org.xbmc.kore.testhelpers.action.ViewActions;
import org.xbmc.kore.tests.ui.AbstractTestClass;
import org.xbmc.kore.testutils.tcpserver.handlers.jsonrpc.response.methods.Playlist;
import org.xbmc.kore.ui.generic.VolumeControllerDialogFragmentListener;
import org.xbmc.kore.ui.sections.addon.AddonsActivity;
import org.xbmc.kore.ui.sections.audio.MusicActivity;
import org.xbmc.kore.ui.sections.favourites.FavouritesActivity;
import org.xbmc.kore.ui.sections.file.FileActivity;
import org.xbmc.kore.ui.sections.hosts.AddHostActivity;
import org.xbmc.kore.ui.sections.hosts.AddHostFragmentFinish;
import org.xbmc.kore.ui.sections.hosts.HostManagerActivity;
import org.xbmc.kore.ui.sections.remote.RemoteActivity;
import org.xbmc.kore.ui.sections.settings.SettingsActivity;
import org.xbmc.kore.ui.sections.video.MoviesActivity;
import org.xbmc.kore.ui.sections.video.PVRActivity;
import org.xbmc.kore.ui.sections.video.TVShowsActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Captures a PNG of every main screen, populated with the mock server and database fixtures, once per theme
 * variant. This is not a regular test: it is excluded from the default Gradle run (see app/build.gradle), skipped
 * unless the runner argument {@code screenshots=true} is given, and run as described in
 * app/src/androidTest/README.md. Run each variant in its own process: in a single process the second variant may
 * stay disconnected from the mock server.
 * <p>
 * Images are written to {@code <external files dir of the app>/screenshots/<variant>/}, i.e.
 * {@code /sdcard/Android/data/org.xbmc.kore.debug/files/screenshots/}.
 */
public class ScreenshotTest extends AbstractTestClass<RemoteActivity> {
    private static final String TAG = "KoreScreenshots";
    private static final int PLAYLIST_SIZE = 10;

    private String variant;
    private final List<String> failures = new ArrayList<>();
    private File outputDir;
    private int shot;

    /** Used to pick the theme variant before {@link #setUp()} relaunches the activity */
    @Rule
    public TestName testName = new TestName();

    @Rule
    public ActivityTestRule<RemoteActivity> activityRule = new ActivityTestRule<>(RemoteActivity.class, false, false);

    @Override
    protected ActivityTestRule<RemoteActivity> getActivityTestRule() {
        return activityRule;
    }

    @Override
    protected void setSharedPreferences(Context context) {
        variant = testName.getMethodName().equals("light") ? Settings.THEME_VARIANT_LIGHT : Settings.THEME_VARIANT_DARK;
        PreferenceManager.getDefaultSharedPreferences(context)
                         .edit()
                         .putString(Settings.KEY_PREF_THEME_VARIANT, variant)
                         .commit();
    }

    @Override
    public void setUp() throws Throwable {
        // Skipped unless explicitly requested, e.g. when the whole suite is run with am instrument
        assumeTrue("Run with the runner argument screenshots=true",
                   "true".equals(InstrumentationRegistry.getArguments().getString("screenshots")));

        // Something playing, and a queue, so the remote screens are populated
        int itemId = 0;
        getPlaylistHandler().reset();
        for (int i = 0; i < PLAYLIST_SIZE; i++) {
            getPlaylistHandler().addItemToPlaylist(Playlist.playlistID.AUDIO, createMusicItem(i, itemId++), false);
            getPlaylistHandler().addItemToPlaylist(Playlist.playlistID.VIDEO, createVideoItem(i, itemId++), false);
        }
        getPlayerHandler().reset();
        getPlayerHandler().setPlaylists(getPlaylistHandler().getPlaylists());
        getPlayerHandler().startPlay(Playlist.playlistID.AUDIO, 0);

        super.setUp();

        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        outputDir = new File(context.getExternalFilesDir(null), "screenshots/" + variant);
        //noinspection ResultOfMethodCallIgnored
        outputDir.mkdirs();
        File[] old = outputDir.listFiles();
        if (old != null) for (File f : old) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    // One test per variant, so that each runs in a fresh process when using the test orchestrator

    @Test
    public void dark() {
        captureAllScreens();
    }

    @Test
    public void light() {
        captureAllScreens();
    }

    private void captureAllScreens() {
        // Remote
        shoot("remote_remote", () -> openRemoteTab(R.string.remote));
        shoot("remote_now_playing", () -> openRemoteTab(R.string.now_playing));
        shoot("remote_queue", () -> {
            openRemoteTab(R.string.playlist);
            waitForView(R.id.playlist_item_title);
        });
        shoot("navigation_drawer", () -> Utils.openDrawer(activityRule));
        step("close drawer", () -> Utils.closeDrawer(getActivity()));

        // Movies
        Activity movies = start(MoviesActivity.class);
        shoot("movies_list", () -> waitForView(R.id.list));
        shoot("movie_details", () -> {
            clickFirstListItem();
            waitForView(R.id.media_title);
        });
        finish(movies);

        // TV shows
        Activity tvShows = start(TVShowsActivity.class);
        shoot("tvshows_list", () -> waitForView(R.id.list));
        shoot("tvshow_details", () -> {
            clickFirstListItem();
            waitForView(R.id.media_title);
        });
        shoot("tvshow_episode_list", () -> {
            // nestedScrollTo only brings the seasons into the scroll view, whose bottom is behind the collapsed now
            // playing panel, so the click could land on the panel. Scroll them to the top of the page instead
            onView(withId(R.id.seasons_title)).perform(scrollToTop());
            onView(withId(R.id.seasons_list)).perform(click());
            waitForView(R.id.list);
        });
        finish(tvShows);

        // Music
        Activity music = start(MusicActivity.class);
        shoot("music_artists", () -> {
            EspressoTestUtils.clickArtistsTab();
            waitForView(R.id.list);
        });
        shoot("music_albums", () -> {
            EspressoTestUtils.clickAlbumsTab();
            waitForView(R.id.list);
        });
        shoot("music_songs", () -> {
            EspressoTestUtils.clickTab(R.string.songs);
            waitForView(R.id.list);
        });
        shoot("album_details", () -> {
            EspressoTestUtils.clickAlbumsTab();
            clickFirstListItem();
            waitForView(R.id.media_title);
        });
        finish(music);

        // Add-ons
        Activity addons = start(AddonsActivity.class);
        shoot("addons_list", () -> waitForView(R.id.list));
        shoot("addon_details", () -> {
            clickFirstListItem();
            waitForView(R.id.media_title);
        });
        finish(addons);

        // Media sources from FilesHandler
        Activity files = start(FileActivity.class);
        shoot("files", () -> waitForView(R.id.title));
        finish(files);

        // The mock server has no PVR or favourites handlers: these show their empty state
        Activity pvr = start(PVRActivity.class);
        shoot("pvr", () -> {});
        finish(pvr);
        Activity favourites = start(FavouritesActivity.class);
        shoot("favourites", () -> {});
        finish(favourites);

        Activity settings = start(SettingsActivity.class);
        shoot("settings", () -> {});
        finish(settings);

        Activity hostManager = start(HostManagerActivity.class);
        shoot("host_manager", () -> {});
        finish(hostManager);

        // Host wizard. Pages are reached through the activity callbacks, so no real Kodi is needed
        AddHostActivity wizard = (AddHostActivity) start(AddHostActivity.class);
        shoot("host_wizard_1_welcome", () -> {});
        shoot("host_wizard_2_search", () -> onMain(wizard::onAddHostWelcomeNext));
        shoot("host_wizard_3_manual", () -> onMain(wizard::onAddHostZeroconfNoHost));
        shoot("host_wizard_4_finish", () -> onMain(
                () -> wizard.getSupportFragmentManager()
                            .beginTransaction()
                            .replace(R.id.fragment_container, new AddHostFragmentFinish())
                            .commitNow()));
        finish(wizard);

        // Additional states, appended so the numbering of the screens above stays stable
        Activity moviesStates = start(MoviesActivity.class);
        shoot("now_playing_panel_expanded", () -> {
            waitForView(R.id.list);
            waitForView(R.id.now_playing_panel);
            setNowPlayingPanelState(moviesStates, BottomSheetBehavior.STATE_EXPANDED);
        });
        step("collapse now playing panel",
             () -> setNowPlayingPanelState(moviesStates, BottomSheetBehavior.STATE_COLLAPSED));
        shoot("movies_search_keyboard", () -> {
            EspressoTestUtils.clickMenuItem(moviesStates, moviesStates.getString(R.string.action_search),
                                            R.id.action_search);
            // No closeSoftKeyboard: the keyboard stays open over the results
            onView(isAssignableFrom(AutoCompleteTextView.class)).perform(click(), typeText("the"));
        });
        shoot("movies_search_empty", () -> onView(isAssignableFrom(AutoCompleteTextView.class))
                .perform(replaceText("zzzzzzzz"), closeSoftKeyboard()));
        finish(moviesStates);

        // The dialog dismisses itself after two seconds, so capture it without the usual settle delay
        shoot("volume_dialog", () -> onMain(
                () -> new VolumeControllerDialogFragmentListener()
                        .show(((AppCompatActivity) currentActivity()).getSupportFragmentManager(),
                              VolumeControllerDialogFragmentListener.class.getName())), 500);
        step("wait for volume dialog dismissal", () -> SystemClock.sleep(2500));

        // Remote tabs in landscape
        step("rotate to landscape", () -> onMain(
                () -> currentActivity().setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)));
        // The remote was left on the queue page, so this also checks that the recreated activity's tabs and pager
        // agree on the restored page
        shoot("remote_remote_landscape", () -> {
            SystemClock.sleep(1000);
            openRemoteTab(R.string.remote);
            checkRemotePage(1);
            waitForView(R.id.remote);
        });
        shoot("remote_now_playing_landscape", () -> {
            openRemoteTab(R.string.now_playing);
            checkRemotePage(0);
        });
        shoot("remote_queue_landscape", () -> {
            openRemoteTab(R.string.playlist);
            checkRemotePage(2);
            waitForView(R.id.playlist_item_title);
        });
        step("restore orientation", () -> onMain(
                () -> currentActivity().setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)));

        assertTrue("Screens that could not be captured: " + failures, failures.isEmpty());
    }

    private interface Step {
        void run() throws Throwable;
    }

    /** Runs the step and saves a screenshot, recording a failure instead of aborting the remaining screens */
    private void shoot(String name, Step step) {
        shoot(name, step, -1);
    }

    /**
     * Like {@link #shoot(String, Step)}, waiting the given time instead of the usual {@link #settle()}, for
     * transient UI. A negative delay settles as usual
     */
    private void shoot(String name, Step step, long delayMillis) {
        int number = ++shot;
        try {
            step.run();
            if (delayMillis < 0) {
                settle();
            } else {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                SystemClock.sleep(delayMillis);
            }
            Bitmap bitmap = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            File file = new File(outputDir, String.format("%02d_%s.png", number, name));
            try (FileOutputStream out = new FileOutputStream(file)) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
            Log.i(TAG, "Saved " + file);
        } catch (Throwable t) {
            Log.e(TAG, "Failed to capture " + name, t);
            failures.add(name + " (" + t.getClass().getSimpleName() + ")");
        }
    }

    private void step(String name, Step step) {
        try {
            step.run();
        } catch (Throwable t) {
            Log.e(TAG, "Failed: " + name, t);
            failures.add(name + " (" + t.getClass().getSimpleName() + ")");
        }
    }

    /** Waits for the UI thread and pending loaders, then lets images and transitions finish drawing */
    private static void settle() {
        onIdle();
        SystemClock.sleep(1500);
        onIdle();
    }

    private Activity start(Class<? extends AppCompatActivity> activityClass) {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Intent intent = new Intent(instrumentation.getTargetContext(), activityClass)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return instrumentation.startActivitySync(intent);
    }

    private static void finish(Activity activity) {
        onMain(activity::finish);
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }

    private static void onMain(Runnable runnable) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(runnable);
    }

    /** The resumed activity, which may be a new instance after a configuration change */
    private static Activity currentActivity() {
        Collection<Activity> resumed =
                ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED);
        return resumed.iterator().next();
    }

    private static void setNowPlayingPanelState(Activity activity, int state) {
        onMain(() -> BottomSheetBehavior.from(activity.findViewById(R.id.now_playing_panel)).setState(state));
    }

    private static void openRemoteTab(int title) {
        onView(allOf(isDescendantOfA(withId(R.id.remote_tabs)), withText(title))).perform(click());
    }

    /** Checks that the remote's selected tab and visible page are both the given page */
    private static void checkRemotePage(int page) {
        int[] tabAndPage = new int[2];
        onMain(() -> {
            Activity activity = currentActivity();
            tabAndPage[0] = ((TabLayout) activity.findViewById(R.id.remote_tabs)).getSelectedTabPosition();
            tabAndPage[1] = ((ViewPager2) activity.findViewById(R.id.pager)).getCurrentItem();
        });
        if (tabAndPage[0] != page || tabAndPage[1] != page)
            throw new AssertionError("Expected remote page " + page + ", got tab " + tabAndPage[0] +
                                     " and page " + tabAndPage[1]);
    }

    private static void waitForView(int id) {
        onView(isRoot()).perform(ViewActions.waitForView(id, View::isShown, 10000));
    }

    /** Scrolls the enclosing NestedScrollView so that the view is at its top */
    private static ViewAction scrollToTop() {
        return new ViewAction() {
            @Override
            public Matcher<View> getConstraints() {
                return isDescendantOfA(isAssignableFrom(NestedScrollView.class));
            }

            @Override
            public String getDescription() {
                return "scroll the enclosing NestedScrollView so the view is at its top";
            }

            @Override
            public void perform(UiController uiController, View view) {
                View parent = (View) view.getParent();
                while (!(parent instanceof NestedScrollView)) parent = (View) parent.getParent();
                NestedScrollView scrollView = (NestedScrollView) parent;
                int[] viewLocation = new int[2], scrollViewLocation = new int[2];
                view.getLocationInWindow(viewLocation);
                scrollView.getLocationInWindow(scrollViewLocation);
                scrollView.scrollBy(0, viewLocation[1] - scrollViewLocation[1]);
                uiController.loopMainThreadUntilIdle();
            }
        };
    }

    private static void clickFirstListItem() {
        waitForView(R.id.list);
        onView(allOf(withId(R.id.list), isDisplayed()))
                .perform(RecyclerViewActions.actionOnItemAtPosition(0, click()));
    }
}
