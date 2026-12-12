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

import org.xbmc.kore.ui.sections.file.MediaFileListFragment.FileLocation;

import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * How the Files list is shown: sorting, list style and filtering, all done on the phone so switching is instant.
 */
public final class FileListView {
    private FileListView() { }

    public static final String SORT_FILE = "file";
    public static final String SORT_TITLE = "title";
    public static final String SORT_ARTIST = "artist";
    public static final String SORT_DATE = "date";
    public static final String SORT_SIZE = "size";

    /** Title on top, artist | album below (the original layout) */
    public static final String STYLE_TITLE_ARTIST = "title_artist";
    /** Artist on top, title | album below */
    public static final String STYLE_ARTIST_TITLE = "artist_title";
    /** Just the file name */
    public static final String STYLE_FILENAME = "filename";

    private static final String DELIMITER = "  |  ";

    public static boolean isParent(FileLocation f) {
        return f != null && f.isDirectory && "..".equals(f.title);
    }

    /** Last path segment, without a trailing slash */
    public static String fileName(FileLocation f) {
        if (f.file == null) return f.title;
        String p = f.file;
        if (p.endsWith("/") || p.endsWith("\\")) p = p.substring(0, p.length() - 1);
        int slash = Math.max(p.lastIndexOf('/'), p.lastIndexOf('\\'));
        return slash >= 0 ? p.substring(slash + 1) : p;
    }

    /**
     * "Nightwish - Moondance.mp3" -> {"Nightwish", "Moondance"}; null when the name isn't "Artist - Title".
     * Used for files without tags, where Kodi only knows the file name.
     */
    static String[] artistTitleFromFileName(String fileName) {
        String name = withoutExtension(fileName);
        if (name == null) return null;
        // "Artist - Title", also with en/em dashes
        for (String separator : new String[] {" - ", " – ", " — "}) {
            int sep = name.indexOf(separator);
            if (sep > 0) return split(name, sep, separator.length());
        }
        // "ARTIST-Title": a bare hyphen only counts after an all-caps artist, so "Anti-Hero" stays one title
        int hyphen = name.indexOf('-');
        if (hyphen >= 2 && isAllCaps(name.substring(0, hyphen))) return split(name, hyphen, 1);
        return null;
    }

    private static String[] split(String name, int at, int separatorLength) {
        String artist = name.substring(0, at).trim();
        String title = name.substring(at + separatorLength).trim();
        return artist.isEmpty() || title.isEmpty() ? null : new String[] {artist, title};
    }

    /** At least two letters, none of them lower case */
    private static boolean isAllCaps(String s) {
        int letters = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetter(c)) {
                if (Character.isLowerCase(c)) return false;
                letters++;
            }
        }
        return letters >= 2;
    }

    /** "Song.mp3" -> "Song" (only short extensions, so "Mr. Brightside" stays whole) */
    static String withoutExtension(String fileName) {
        if (fileName == null) return null;
        int dot = fileName.lastIndexOf('.');
        return dot > 0 && fileName.length() - dot <= 6 ? fileName.substring(0, dot) : fileName;
    }

    /** Artist tag, or the artist part of an "Artist - Title" file name; null if neither */
    static String effectiveArtist(FileLocation f) {
        if (notEmpty(f.artist)) return f.artist;
        if (f.isDirectory) return null;
        String[] parsed = artistTitleFromFileName(fileName(f));
        return parsed == null ? null : parsed[0];
    }

    /** Title tag, or the title part of an "Artist - Title" file name, or Kodi's label */
    static String effectiveTitle(FileLocation f) {
        String name = fileName(f);
        boolean realTitle = notEmpty(f.rawTitle) && !f.rawTitle.equals(name);
        if (realTitle || f.isDirectory) return notEmpty(f.rawTitle) ? f.rawTitle : (f.title == null ? "" : f.title);
        String[] parsed = artistTitleFromFileName(name);
        if (parsed != null) return parsed[1];
        return notEmpty(f.rawTitle) ? f.rawTitle : (f.title == null ? "" : f.title);
    }

    public static String displayTitle(FileLocation f, String style) {
        if (f.isDirectory || isParent(f)) return f.title;
        if (STYLE_FILENAME.equals(style)) return fileName(f);
        if (STYLE_ARTIST_TITLE.equals(style)) {
            String artist = effectiveArtist(f);
            if (notEmpty(artist)) return artist;
        }
        return f.title;
    }

    public static String displayDetails(FileLocation f, String style) {
        if (f.isDirectory) return f.details;
        if (STYLE_FILENAME.equals(style)) return null;
        if (STYLE_ARTIST_TITLE.equals(style) && notEmpty(effectiveArtist(f))) {
            String title = effectiveTitle(f);
            return notEmpty(f.album) ? title + DELIMITER + f.album : title;
        }
        return f.details;
    }

    public static boolean isTextSort(String sort) {
        return SORT_FILE.equals(sort) || SORT_TITLE.equals(sort) || SORT_ARTIST.equals(sort);
    }

    /** The text the list is sorted (and letter-indexed) by */
    public static String sortKey(FileLocation f, String sort) {
        if (f.isDirectory) return f.title == null ? "" : f.title;
        switch (sort) {
            case SORT_TITLE:
                return effectiveTitle(f);
            case SORT_ARTIST: {
                // No artist anywhere (tags or file name): sort by the file name, rather than piling up under "#"
                String artist = effectiveArtist(f);
                return notEmpty(artist) ? artist : withoutExtension(fileName(f)).trim();
            }
            case SORT_FILE:
            default:
                return fileName(f);
        }
    }

    /**
     * @param sortItems Whether to sort at all (sources keep Kodi's order)
     * @return The list to show: ".." first, then directories, then files, filtered by query
     */
    public static List<FileLocation> apply(List<FileLocation> items, boolean sortItems, final String sort,
                                           final boolean descending, String query, String style) {
        return apply(items, sortItems, sort, descending, query, style, true);
    }

    /**
     * @param foldersFirst False to sort folders together with the files (by name, or date when sorting by date)
     */
    public static List<FileLocation> apply(List<FileLocation> items, boolean sortItems, final String sort,
                                           final boolean descending, String query, String style,
                                           boolean foldersFirst) {
        List<FileLocation> result = new ArrayList<>();
        if (items == null) return result;

        String q = normalize(query);
        List<FileLocation> dirs = new ArrayList<>();
        List<FileLocation> files = new ArrayList<>();
        FileLocation parent = null;
        for (FileLocation f : items) {
            if (isParent(f)) {
                parent = f;
                continue;
            }
            if (!q.isEmpty() && !matches(f, q, style)) continue;
            if (f.isDirectory && foldersFirst) dirs.add(f); else files.add(f);
        }

        if (sortItems) {
            final Collator collator = Collator.getInstance();
            collator.setStrength(Collator.PRIMARY);
            Comparator<FileLocation> byText = (a, b) -> {
                String ka = sortKey(a, sort), kb = sortKey(b, sort);
                // Files without an artist go last when sorting by artist (folders sort by their name)
                if (SORT_ARTIST.equals(sort)) {
                    boolean noArtistA = !a.isDirectory && ka.isEmpty();
                    boolean noArtistB = !b.isDirectory && kb.isEmpty();
                    if (noArtistA != noArtistB) return noArtistA ? 1 : -1;
                }
                int c = collator.compare(ka, kb);
                if (c == 0) c = collator.compare(fileName(a), fileName(b));
                return c;
            };
            Comparator<FileLocation> comparator;
            if (SORT_DATE.equals(sort)) {
                comparator = (a, b) -> {
                    String da = a.modifiedFull == null ? "" : a.modifiedFull;
                    String db = b.modifiedFull == null ? "" : b.modifiedFull;
                    int c = da.compareTo(db);
                    return c != 0 ? c : byText.compare(a, b);
                };
            } else if (SORT_SIZE.equals(sort)) {
                comparator = (a, b) -> {
                    int c = Long.compare(a.sizeBytes, b.sizeBytes);
                    return c != 0 ? c : byText.compare(a, b);
                };
            } else {
                comparator = byText;
            }
            final Comparator<FileLocation> dirComparator = (a, b) -> collator.compare(a.title == null ? "" : a.title,
                                                                                      b.title == null ? "" : b.title);
            Collections.sort(dirs, descending ? Collections.reverseOrder(dirComparator) : dirComparator);
            Collections.sort(files, descending ? Collections.reverseOrder(comparator) : comparator);
        }

        if (parent != null) result.add(parent);
        result.addAll(dirs);
        result.addAll(files);
        return result;
    }

    private static boolean matches(FileLocation f, String normalizedQuery, String style) {
        return normalize(f.title).contains(normalizedQuery) ||
               normalize(f.details).contains(normalizedQuery) ||
               normalize(fileName(f)).contains(normalizedQuery) ||
               normalize(f.artist).contains(normalizedQuery) ||
               normalize(f.album).contains(normalizedQuery) ||
               normalize(displayTitle(f, style)).contains(normalizedQuery);
    }

    /**
     * Letter index of the shown list: first letter of each sort key ("#" for digits and symbols), in list order,
     * each letter once, with the position of its first item. Built from the files only (folders are listed on
     * top, mixing their letters in put e.g. an "X" folder's letter between A and B); from the folders when
     * there are no files.
     */
    public static void letters(List<FileLocation> shown, String sort, List<String> outLetters, List<Integer> outPositions) {
        letters(shown, sort, true, outLetters, outPositions, new ArrayList<>());
    }

    /**
     * @param foldersFirst Whether folders are listed on top (see {@link #apply}). Then, if there are folders and
     *                     files, the index has two groups: the folders' letters, then the files' letters
     * @param outIsFolder For each letter, whether it belongs to the folders group
     */
    public static void letters(List<FileLocation> shown, String sort, boolean foldersFirst,
                               List<String> outLetters, List<Integer> outPositions, List<Boolean> outIsFolder) {
        outLetters.clear();
        outPositions.clear();
        outIsFolder.clear();
        if (!isTextSort(sort)) return;
        boolean hasFiles = false, hasFolders = false;
        for (FileLocation f : shown) {
            if (isParent(f)) continue;
            if (f.isDirectory) hasFolders = true; else hasFiles = true;
        }
        boolean twoGroups = foldersFirst && hasFiles && hasFolders;
        Set<String> seenFolders = new HashSet<>();
        Set<String> seenFiles = new HashSet<>();
        for (int i = 0; i < shown.size(); i++) {
            FileLocation f = shown.get(i);
            if (isParent(f)) continue;
            boolean folderGroup = twoGroups && f.isDirectory;
            String letter = letterOf(sortKey(f, sort));
            if ((folderGroup ? seenFolders : seenFiles).add(letter)) {
                outLetters.add(letter);
                outPositions.add(i);
                outIsFolder.add(folderGroup);
            }
        }
    }

    /** First letter, upper case and without diacritics; "#" for digits, symbols and empty keys */
    static String letterOf(String key) {
        String n = normalize(key).trim();
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (c >= 'a' && c <= 'z') return String.valueOf(Character.toUpperCase(c));
            if (Character.isLetter(c)) return String.valueOf(c).toUpperCase(Locale.ROOT);
            if (Character.isLetterOrDigit(c)) return "#";
        }
        return "#";
    }

    /** Lower case, diacritics removed (also ł/Ł, which Unicode doesn't decompose) */
    static String normalize(String s) {
        if (s == null || s.isEmpty()) return "";
        String lower = s.toLowerCase(Locale.ROOT).replace('ł', 'l').replace('ß', 's');
        return Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    private static boolean notEmpty(String s) {
        return s != null && !s.trim().isEmpty();
    }
}
