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

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure formatting helpers for {@link TechDetails}, kept free of Android classes so they're unit-testable
 */
final class TechFormat {
    private TechFormat() { }

    private static final Pattern LEADING_NUMBER = Pattern.compile("^\\s*([0-9][0-9.,\\s]*)");

    static boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }

    /** Empty, or starts with a number that's zero ("0", "0.000", "0.0 Mbps", "0 kbps"). Text like "h264" isn't zero */
    static boolean isZero(String s) {
        if (isEmpty(s)) return true;
        Matcher m = LEADING_NUMBER.matcher(s);
        if (!m.find()) return false;
        String digits = m.group(1).replaceAll("[^0-9]", "");
        return digits.replace("0", "").isEmpty();
    }

    static String firstNonEmpty(String a, String b) {
        return !isEmpty(a) ? a : !isEmpty(b) ? b : null;
    }

    static String firstNonZero(String a, String b) {
        return !isZero(a) ? a : !isZero(b) ? b : null;
    }

    static String upper(String s) {
        return isEmpty(s) ? null : s.toUpperCase(Locale.ROOT);
    }

    /** "1,920" x "1,080" + "1080" -> "1920 × 1080 (1080p)" */
    static String resolution(String width, String height, String kodiRes) {
        String w = width == null ? "" : width.replaceAll("[^0-9]", "");
        String h = height == null ? "" : height.replaceAll("[^0-9]", "");
        String res = isEmpty(kodiRes) ? null : (kodiRes.matches("[0-9]+") ? kodiRes + "p" : kodiRes.toUpperCase(Locale.ROOT));
        if (!isZero(w) && !isZero(h)) {
            return w + " × " + h + (res != null ? " (" + res + ")" : "");
        }
        return res;
    }

    /** "6" -> "6 (5.1)" */
    static String channels(String count) {
        if (isZero(count)) return null;
        String layout;
        switch (count.trim()) {
            case "1": layout = "mono"; break;
            case "2": layout = "2.0"; break;
            case "3": layout = "2.1"; break;
            case "6": layout = "5.1"; break;
            case "8": layout = "7.1"; break;
            default: layout = null;
        }
        return layout == null ? count : count + " (" + layout + ")";
    }

    /** smb://user:password@server/share -> smb://server/share, so passwords never end up on screen */
    static String stripCredentials(String path) {
        if (isEmpty(path)) return path;
        return path.replaceFirst("^([a-zA-Z][a-zA-Z0-9+.-]*://)[^/@]*@", "$1");
    }

    /** Video width -> resolution label, the way Kodi buckets it: "SD", "720p", "1080p", "4K", "8K" */
    static String resolutionLabel(int width) {
        if (width <= 0) return null;
        if (width <= 720) return "SD";
        if (width <= 1280) return "720p";
        if (width <= 1920) return "1080p";
        if (width <= 4096) return "4K";
        return "8K";
    }
}
