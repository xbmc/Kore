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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.IntNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.databind.node.TextNode;

import org.xbmc.kore.ui.generic.KodiImagePicker;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class LibraryTextTest {
    @Test
    public void displaysListsAndNumbers() {
        ArrayNode genres = new ObjectMapper().createArrayNode().add("Rock").add("").add("Metal");
        assertEquals("Rock / Metal", LibraryText.display(genres, false));
        assertEquals("", LibraryText.display(new IntNode(0), true));
        assertEquals("", LibraryText.display(new IntNode(-1), true));
        assertEquals("2004", LibraryText.display(new IntNode(2004), true));
        assertEquals("0", LibraryText.display(new TextNode("0"), false));
        assertEquals("", LibraryText.display(MissingNode.getInstance(), false));
        assertEquals("", LibraryText.display(null, false));
    }

    @Test
    public void splitsListsLikeKodi() {
        assertEquals(Arrays.asList("Rock", "Metal", "Symphonic metal"),
                     LibraryText.splitList("Rock / Metal; Symphonic metal"));
        assertEquals(Collections.singletonList("AC/DC"), LibraryText.splitList("AC/DC"));
        assertEquals(Collections.emptyList(), LibraryText.splitList("  "));
        assertEquals(Collections.emptyList(), LibraryText.splitList(null));
    }

    @Test
    public void joinsWithoutDanglingSeparators() {
        assertEquals("Xaltiria", LibraryText.joinNonEmpty(" | ", "Xaltiria", ""));
        assertEquals("Xaltiria", LibraryText.joinNonEmpty(" | ", "Xaltiria", null));
        assertEquals("Album", LibraryText.joinNonEmpty(" | ", " ", "Album"));
        assertEquals("Last Siren | In the Shadows", LibraryText.joinNonEmpty(" | ", "Last Siren", "In the Shadows"));
        assertEquals("", LibraryText.joinNonEmpty(" | ", "null", ""));
    }

    @Test
    public void parentFolders() {
        assertEquals("smb://nas/media/", KodiImagePicker.parentOf("smb://nas/media/Films/"));
        assertEquals("smb://nas/", KodiImagePicker.parentOf("smb://nas/media"));
        assertNull(KodiImagePicker.parentOf("smb://nas/"));
        assertEquals("C:\\Media\\", KodiImagePicker.parentOf("C:\\Media\\Films\\"));
        assertEquals("/storage/", KodiImagePicker.parentOf("/storage/music/"));
        assertNull(KodiImagePicker.parentOf(null));
    }

    @Test
    public void imageFiles() {
        assertTrue(KodiImagePicker.isImage("smb://nas/Films/cover.JPG"));
        assertTrue(KodiImagePicker.isImage("/x/folder.webp"));
        assertFalse(KodiImagePicker.isImage("/x/film.mkv"));
    }
}
