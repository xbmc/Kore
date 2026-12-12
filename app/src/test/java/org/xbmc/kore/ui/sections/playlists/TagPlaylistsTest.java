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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

public class TagPlaylistsTest {
    @Test
    public void tagNames() {
        assertEquals("Playlist: Kitchen evening", TagPlaylists.tagFor(" Kitchen evening "));
        assertEquals("Kitchen evening", TagPlaylists.nameOf("Playlist: Kitchen evening"));
        assertTrue(TagPlaylists.isPlaylistTag("Playlist: x"));
        assertFalse(TagPlaylists.isPlaylistTag("Playlist: "));
        assertFalse(TagPlaylists.isPlaylistTag("Symphonic metal"));
        assertFalse(TagPlaylists.isPlaylistTag(null));
    }

    @Test
    public void playlistChangesKeepOtherTags() {
        List<String> current = Arrays.asList("Symphonic metal", "Playlist: Old", "Live");
        List<String> result = TagPlaylists.withPlaylists(current,
                new LinkedHashSet<>(Arrays.asList("Kitchen", "Morning")));
        assertEquals(Arrays.asList("Symphonic metal", "Live", "Playlist: Kitchen", "Playlist: Morning"), result);
        assertEquals(Arrays.asList("Symphonic metal", "Live"),
                     TagPlaylists.withPlaylists(current, Collections.emptySet()));
    }

    @Test
    public void onlyMusicVideosAndFilms() {
        assertTrue(TagPlaylists.supports("musicvideo"));
        assertTrue(TagPlaylists.supports("movie"));
        assertFalse(TagPlaylists.supports("episode"));
        assertFalse(TagPlaylists.supports("song"));
        assertFalse(TagPlaylists.supports(null));
    }
}
