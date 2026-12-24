/*
 * Copyright 2017 Martijn Brekhof. All rights reserved.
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

package org.xbmc.kore.tests.ui.remote.touchpad.http;

import android.content.Context;

import androidx.test.rule.ActivityTestRule;

import org.junit.Rule;
import org.junit.Test;
import org.xbmc.kore.R;
import org.xbmc.kore.host.HostInfo;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.method.Input;
import org.xbmc.kore.jsonrpc.method.Player;
import org.xbmc.kore.testhelpers.TestUtils;
import org.xbmc.kore.testhelpers.Utils;
import org.xbmc.kore.tests.ui.AbstractTestClass;
import org.xbmc.kore.tests.ui.remote.RemoteTestRule;
import org.xbmc.kore.testutils.tcpserver.handlers.jsonrpc.response.methods.Playlist;
import org.xbmc.kore.ui.sections.remote.RemoteActivity;

import static org.junit.Assert.assertNull;
import static org.xbmc.kore.testutils.TestUtils.createVideoItem;


public class TouchpadTests extends AbstractTestClass<RemoteActivity> {
    @Rule
    public RemoteTestRule remote = new RemoteTestRule();

    @Rule
    public ActivityTestRule<RemoteActivity> remoteActivityActivityTestRule =
            new ActivityTestRule<>(RemoteActivity.class, false, false);

    @Override
    protected ActivityTestRule<RemoteActivity> getActivityTestRule() {
        return remoteActivityActivityTestRule;
    }

    @Override
    protected void setSharedPreferences(Context context) {
        Utils.setUseEventServerPreference(context, false);
        Utils.setUseTouchpadPreference(context, true);
    }

    @Override
    public void setUp() throws Throwable {
        setKodiMajorVersion(HostInfo.KODI_V17_KRYPTON);
        super.setUp();
    }

    @Test
    public void twoFingerSwipeSeeksDuringPlayback() {
        getPlaylistHandler().reset();
        getPlaylistHandler().addItemToPlaylist(Playlist.playlistID.VIDEO, createVideoItem(0, 1), false);
        getPlayerHandler().setPlaylists(getPlaylistHandler().getPlaylists());
        getPlayerHandler().startPlay(Playlist.playlistID.VIDEO, 0);
        remote.waitForPlayback(getActivity());
        remote.seek(true);
        remote.waitForSeek(Player.Seek.FORWARD);
        remote.seek(false);
        remote.waitForSeek(Player.Seek.BACKWARD);
        assertNull(getInputHandler().getMethodName());
    }

    @Test
    public void leftSwipeTest() {
        remote.swipe(-1, 0);

        TestUtils.testHTTPEvent(Input.Left.METHOD_NAME, null);
    }

    @Test
    public void rightSwipeTest() {
        remote.swipe(1, 0);

        TestUtils.testHTTPEvent(Input.Right.METHOD_NAME, null);
    }

    @Test
    public void upSwipeTest() {
        remote.swipe(0, -1);

        TestUtils.testHTTPEvent(Input.Up.METHOD_NAME, null);
    }

    @Test
    public void downSwipeTest() {
        remote.swipe(0, 1);

        TestUtils.testHTTPEvent(Input.Down.METHOD_NAME, null);
    }

    @Test
    public void tapSelectTest() {
        remote.tap();

        TestUtils.testHTTPEvent(Input.Select.METHOD_NAME, null);
    }

    @Test
    public void contextTest() {
        remote.contextMenu();

        TestUtils.testHTTPEvent(Input.ExecuteAction.METHOD_NAME, Input.ExecuteAction.CONTEXTMENU);
    }

    @Test
    public void infoTest() {
        HostManager.getInstance(getActivity()).getHostInfo().setKodiVersionMajor(17);

        remote.click(R.string.info);

        TestUtils.testHTTPEvent(Input.ExecuteAction.METHOD_NAME, Input.ExecuteAction.INFO);
    }

    @Test
    public void infoLongClickTest() {
        remote.holdInfo();

        TestUtils.testHTTPEvent(Input.ExecuteAction.METHOD_NAME, Input.ExecuteAction.PLAYERPROCESSINFO);
    }

    @Test
    public void osdTest() {
        remote.click(R.string.osd);

        TestUtils.testHTTPEvent(Input.ExecuteAction.METHOD_NAME, Input.ExecuteAction.OSD);
    }

    @Test
    public void backTest() {
        remote.click(R.string.back);

        TestUtils.testHTTPEvent(Input.Back.METHOD_NAME, null);
    }
}
