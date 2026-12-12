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
package org.xbmc.kore.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class KodiImageUrlTest {

    // Same cases as Kodi's own xbmc/imagefiles/test/TestImageFileURL.cpp
    @Test
    public void matchesKodiFormat() {
        assertEquals("image://%2fpath%2fto%2fimage%2ffile.jpg/",
                     KodiImageUrl.fromFile("/path/to/image/file.jpg", KodiImageUrl.TYPE_PICTURE));
        assertEquals("image://video@%2fpath%2fto%2fvideo%2ffile.mkv/",
                     KodiImageUrl.fromFile("/path/to/video/file.mkv", KodiImageUrl.TYPE_VIDEO));
        assertEquals("image://music@%2fpath%2fto%2fmusic%2ffile.mp3/",
                     KodiImageUrl.fromFile("/path/to/music/file.mp3", KodiImageUrl.TYPE_MUSIC));
        assertEquals("image://%2fpath%2fto%2fimage%2ffile.jpg/",
                     KodiImageUrl.fromFile("image://%2fpath%2fto%2fimage%2ffile.jpg/", KodiImageUrl.TYPE_PICTURE));
    }

    @Test
    public void encodesNetworkPathsAndUnicode() {
        assertEquals("image://video@nfs%3a%2f%2f192.168.0.10%2fmedia%2fIRON%20HEAD%20-%20Robi%c4%99%20Swoje.mp4/",
                     KodiImageUrl.fromFile("nfs://192.168.0.10/media/IRON HEAD - Robię Swoje.mp4", KodiImageUrl.TYPE_VIDEO));
        assertEquals("KATRA%20-%20Tiet%c3%a4j%c3%a4_(live)!.mp4",
                     KodiImageUrl.encode("KATRA - Tietäjä_(live)!.mp4"));
    }

    @Test
    public void picksTypeFromMimeTypeThenTab() {
        assertEquals(KodiImageUrl.TYPE_VIDEO, KodiImageUrl.typeFor("video/mp4", "music"));
        assertEquals(KodiImageUrl.TYPE_MUSIC, KodiImageUrl.typeFor("audio/flac", "video"));
        assertEquals(KodiImageUrl.TYPE_PICTURE, KodiImageUrl.typeFor("image/jpeg", "video"));
        assertEquals(KodiImageUrl.TYPE_VIDEO, KodiImageUrl.typeFor(null, "video"));
        assertEquals(KodiImageUrl.TYPE_MUSIC, KodiImageUrl.typeFor("", "music"));
        assertNull(KodiImageUrl.typeFor("application/octet-stream", "files"));
        assertNull(KodiImageUrl.fromFile("/x.mkv", null));
        assertNull(KodiImageUrl.fromFile(null, KodiImageUrl.TYPE_VIDEO));
    }
}
