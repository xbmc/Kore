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
package org.xbmc.kore.ui.sections.remote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TechFormatTest {

    @Test
    public void zeroDetection() {
        assertTrue(TechFormat.isZero(null));
        assertTrue(TechFormat.isZero(""));
        assertTrue(TechFormat.isZero("0.000"));
        assertTrue(TechFormat.isZero("0.0 Mbps"));
        assertTrue(TechFormat.isZero("0 kbps"));
        assertFalse(TechFormat.isZero("h264"));
        assertFalse(TechFormat.isZero("23.976"));
        assertFalse(TechFormat.isZero("1,920"));
        assertFalse(TechFormat.isZero("12.3 Mbps"));
    }

    @Test
    public void resolution() {
        assertEquals("1920 × 1080 (1080p)", TechFormat.resolution("1,920", "1,080", "1080"));
        assertEquals("3840 × 2160 (4K)", TechFormat.resolution("3840", "2160", "4k"));
        assertEquals("720p", TechFormat.resolution("0", "0", "720"));
        assertNull(TechFormat.resolution("", "", ""));
    }

    @Test
    public void channels() {
        assertEquals("6 (5.1)", TechFormat.channels("6"));
        assertEquals("2 (2.0)", TechFormat.channels("2"));
        assertEquals("4", TechFormat.channels("4"));
        assertNull(TechFormat.channels("0"));
    }

    @Test
    public void credentialsNeverShown() {
        assertEquals("smb://nas/media/x.mp4", TechFormat.stripCredentials("smb://user:secret@nas/media/x.mp4"));
        assertEquals("nfs://192.168.0.5/v/a.mkv", TechFormat.stripCredentials("nfs://192.168.0.5/v/a.mkv"));
        assertEquals("/storage/x.mp4", TechFormat.stripCredentials("/storage/x.mp4"));
    }

    @Test
    public void resolutionLabel() {
        assertEquals("1080p", TechFormat.resolutionLabel(1920));
        assertEquals("720p", TechFormat.resolutionLabel(1280));
        assertEquals("4K", TechFormat.resolutionLabel(3840));
        assertEquals("SD", TechFormat.resolutionLabel(640));
        assertNull(TechFormat.resolutionLabel(0));
    }
}
