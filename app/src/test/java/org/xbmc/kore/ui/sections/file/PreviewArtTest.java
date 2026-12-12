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
package org.xbmc.kore.ui.sections.file;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.xbmc.kore.Settings;
import org.xbmc.kore.utils.KodiImageUrl;

import org.junit.Test;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class PreviewArtTest {
    private static final String VIDEO = "/media/KitchenMedia/Wideo/CREMATORY - Kommt näher.mkv";
    private static final String OWN_THUMB = "/media/KitchenMedia/Wideo/CREMATORY - Kommt näher-thumb.jpg";

    @Test
    public void decodesKodiUrls() {
        assertEquals(OWN_THUMB, PreviewArt.decode(KodiImageUrl.encode(OWN_THUMB)));
        assertEquals("a+b c", PreviewArt.decode("a+b%20c"));
        assertEquals("100%", PreviewArt.decode("100%"));
    }

    @Test
    public void ownPictureIsRecognised() {
        assertTrue(PreviewArt.isOwnPicture(VIDEO, KodiImageUrl.fromFile(OWN_THUMB, KodiImageUrl.TYPE_PICTURE)));
        assertTrue(PreviewArt.isOwnPicture(VIDEO, KodiImageUrl.fromFile(VIDEO, KodiImageUrl.TYPE_VIDEO)));
        // An artist photo shared by many videos isn't
        assertFalse(PreviewArt.isOwnPicture(VIDEO, KodiImageUrl.fromFile("/media/artists/Crematory/thumb.jpg",
                                                                         KodiImageUrl.TYPE_PICTURE)));
        // Nor is another video's picture that merely starts the same
        assertFalse(PreviewArt.isOwnPicture(VIDEO, KodiImageUrl.fromFile(
                "/media/KitchenMedia/Wideo/CREMATORY - Kommt näher live-thumb.jpg", KodiImageUrl.TYPE_PICTURE)));
        assertFalse(PreviewArt.isOwnPicture(VIDEO, "http://example.com/x.jpg"));
    }

    @Test
    public void picksByMode() {
        String own = KodiImageUrl.fromFile(OWN_THUMB, KodiImageUrl.TYPE_PICTURE);
        String shared = KodiImageUrl.fromFile("/media/artists/Crematory/thumb.jpg", KodiImageUrl.TYPE_PICTURE);
        String frame = KodiImageUrl.fromFile(VIDEO, KodiImageUrl.TYPE_VIDEO);
        assertEquals(own, PreviewArt.forVideo(VIDEO, own, Settings.PREVIEWS_OWN));
        assertEquals(frame, PreviewArt.forVideo(VIDEO, shared, Settings.PREVIEWS_OWN));
        assertEquals(frame, PreviewArt.forVideo(VIDEO, "", Settings.PREVIEWS_OWN));
        assertEquals(frame, PreviewArt.forVideo(VIDEO, own, Settings.PREVIEWS_FRAME));
        assertEquals(shared, PreviewArt.forVideo(VIDEO, shared, Settings.PREVIEWS_ARTWORK));
        assertEquals(frame, PreviewArt.forVideo(VIDEO, "", Settings.PREVIEWS_ARTWORK));
        assertEquals("", PreviewArt.forVideo(VIDEO, "", Settings.PREVIEWS_OFF));
    }

    @Test
    public void findsOwnPictureInFolder() {
        Map<String, String> pictures = new HashMap<>();
        for (String p : new String[] {
                "/media/KitchenMedia/Wideo/CREMATORY - Kommt näher-poster.jpg",
                "/media/KitchenMedia/Wideo/CREMATORY - Kommt näher-thumb.jpg",
                "/media/KitchenMedia/Wideo/CREMATORY - Revolution-fanart.jpg"}) {
            pictures.put(p.toLowerCase(Locale.ROOT), p);
        }
        // -thumb wins over -poster
        assertEquals(OWN_THUMB, PreviewArt.findOwn(VIDEO, pictures));
        // Only a fanart isn't a picture for the list
        assertNull(PreviewArt.findOwn("/media/KitchenMedia/Wideo/CREMATORY - Revolution.mkv", pictures));
        // Letter case doesn't matter
        assertEquals(OWN_THUMB, PreviewArt.findOwn("/media/kitchenmedia/wideo/crematory - kommt näher.MKV", pictures));
    }
}
