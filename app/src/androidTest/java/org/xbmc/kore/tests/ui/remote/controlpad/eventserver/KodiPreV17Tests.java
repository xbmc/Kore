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

package org.xbmc.kore.tests.ui.remote.controlpad.eventserver;

import android.content.Context;

import androidx.test.rule.ActivityTestRule;

import org.junit.After;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.xbmc.kore.host.HostInfo;
import org.xbmc.kore.jsonrpc.method.Input;
import org.xbmc.kore.testhelpers.Utils;
import org.xbmc.kore.tests.ui.AbstractTestClass;
import org.xbmc.kore.tests.ui.remote.RemoteTestRule;
import org.xbmc.kore.testutils.eventserver.MockEventServer;
import org.xbmc.kore.ui.sections.remote.RemoteActivity;

import static junit.framework.Assert.assertTrue;

public class KodiPreV17Tests extends AbstractTestClass<RemoteActivity> {
    private static MockEventServer mockEventServer;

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
        Utils.setUseEventServerPreference(context, true);
    }

    @BeforeClass
    public static void setupEventServer() {
        mockEventServer = new MockEventServer();
        mockEventServer.setListenPort(HostInfo.DEFAULT_EVENT_SERVER_PORT);
        mockEventServer.start();
    }

    @Override
    public void setUp() throws Throwable {
        setKodiMajorVersion(HostInfo.KODI_V16_JARVIS);
        super.setUp();
    }

    @After
    public void resetState() {
        mockEventServer.reset();
    }

    @AfterClass
    public static void cleanup() {
        mockEventServer.shutdown();
    }

    @Test
    public void infoLongClickTest() {
        remote.holdInfo();

        String actionReceived = getInputHandler().getAction();
        assertTrue(actionReceived != null);
        assertTrue(actionReceived.contentEquals(Input.ExecuteAction.CODECINFO));
    }
}
