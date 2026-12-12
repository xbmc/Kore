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

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/**
 * How library fields are shown in the editor and sent back to Kodi. Pure Java, so it's unit tested.
 */
public final class LibraryText {
    private LibraryText() { }

    /** Kodi's own separator for lists (genres, artists); a plain "/" would split "AC/DC" */
    public static final String LIST_SEPARATOR = " / ";

    /**
     * A field's value as shown in the editor: lists joined with " / ", Kodi's "not set" numbers (0, -1) empty
     */
    public static String display(JsonNode value, boolean number) {
        if (value == null || value.isMissingNode() || value.isNull()) return "";
        if (value.isArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonNode v : value) {
                String s = v.asText("");
                if (s.isEmpty()) continue;
                if (sb.length() > 0) sb.append(LIST_SEPARATOR);
                sb.append(s);
            }
            return sb.toString();
        }
        String s = value.asText("");
        if (number && (s.equals("0") || s.equals("-1"))) return "";
        return s;
    }

    /** "Rock / Metal; Symphonic metal" -> [Rock, Metal, Symphonic metal]; "AC/DC" stays one */
    public static List<String> splitList(String text) {
        List<String> parts = new ArrayList<>();
        if (text == null) return parts;
        for (String p : text.split("\\s+/\\s+|;")) {
            String t = p.trim();
            if (!t.isEmpty()) parts.add(t);
        }
        return parts;
    }

    /** "Artist | Album", leaving out empty parts (and "null"), so there's no dangling separator */
    public static String joinNonEmpty(String separator, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.trim().isEmpty() || p.equals("null")) continue;
            if (sb.length() > 0) sb.append(separator);
            sb.append(p);
        }
        return sb.toString();
    }
}
