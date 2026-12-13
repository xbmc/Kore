/*
 * Copyright 2015 Synced Synapse. All rights reserved.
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
package org.xbmc.kore.ui.sections.hosts;

import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.URLSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.core.text.HtmlCompat;
import androidx.core.view.WindowInsetsCompat;

import org.xbmc.kore.R;
import org.xbmc.kore.utils.UIUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Shared presentation helpers for the host wizard pages (add host wizard and edit host)
 */
final class HostsWizardUi {

    /** Two or more consecutive line breaks separate the paragraphs of the wizard messages */
    private static final Pattern PARAGRAPH_BREAK =
            Pattern.compile("(?:\\s*<br\\s*/?>\\s*){2,}", Pattern.CASE_INSENSITIVE);
    /** Line breaks left at the start or end of a paragraph */
    private static final Pattern EDGE_BREAKS =
            Pattern.compile("^(?:\\s*<br\\s*/?>)+|(?:<br\\s*/?>\\s*)+$", Pattern.CASE_INSENSITIVE);

    private HostsWizardUi() { }

    /**
     * Draws a wizard page edge-to-edge. The activities hosting the wizard pages handle window insets
     * themselves (see {@link org.xbmc.kore.ui.BaseActivity#handlesWindowInsets()}), so this:
     * <ul>
     *     <li>pads the page root by the side insets and by the navigation bar or keyboard at the bottom,
     *     whichever is taller, keeping the action buttons and the focused field reachable</li>
     *     <li>pads the scrolling content by the status bar, so it starts below it but scrolls behind it</li>
     * </ul>
     * @param root Page root
     * @param scrollView Scrolling content of the page
     */
    static void applyWindowInsets(View root, View scrollView) {
        final int systemInsetTypes = WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout();
        UIUtils.applyInsetsAsPadding(root, systemInsetTypes | WindowInsetsCompat.Type.ime(),
                                     true, false, true, true);
        UIUtils.applyInsetsAsPadding(scrollView, systemInsetTypes, false, true, false, false);
    }

    /**
     * Shows a wizard message (HTML markup, as in the wizard_* strings) broken into readable parts: the first
     * paragraph goes in the lead text view, the middle paragraphs (the instruction steps) in tonal cards and
     * the last paragraph as a closing note under them. Messages with a single paragraph only use the lead.
     * @param lead Lead text view
     * @param steps Container for the step cards and closing note
     * @param html Message, with paragraphs separated by two or more line breaks
     */
    static void setMessage(TextView lead, ViewGroup steps, String html) {
        List<CharSequence> paragraphs = splitParagraphs(html);
        steps.removeAllViews();

        lead.setText(paragraphs.isEmpty() ? null : paragraphs.get(0));
        lead.setMovementMethod(LinkMovementMethod.getInstance());

        int count = paragraphs.size();
        LayoutInflater inflater = LayoutInflater.from(steps.getContext());
        for (int i = 1; i < count; i++) {
            TextView textView;
            if (i == count - 1) {
                textView = (TextView) inflater.inflate(R.layout.hosts_wizard_note, steps, false);
                steps.addView(textView);
            } else {
                View card = inflater.inflate(R.layout.hosts_wizard_step, steps, false);
                textView = card.findViewById(R.id.hosts_wizard_step_text);
                steps.addView(card);
            }
            CharSequence text = paragraphs.get(i);
            textView.setText(text);
            if (hasLinks(text)) textView.setMovementMethod(LinkMovementMethod.getInstance());
        }
        steps.setVisibility(count > 1 ? View.VISIBLE : View.GONE);
    }

    private static List<CharSequence> splitParagraphs(String html) {
        List<CharSequence> paragraphs = new ArrayList<>();
        if (html == null) return paragraphs;
        for (String part : PARAGRAPH_BREAK.split(html.trim())) {
            String cleaned = EDGE_BREAKS.matcher(part.trim()).replaceAll("");
            CharSequence text = trim(HtmlCompat.fromHtml(cleaned, HtmlCompat.FROM_HTML_MODE_LEGACY));
            if (text.length() > 0) paragraphs.add(text);
        }
        return paragraphs;
    }

    private static CharSequence trim(CharSequence text) {
        int start = 0, end = text.length();
        while (start < end && Character.isWhitespace(text.charAt(start))) start++;
        while (end > start && Character.isWhitespace(text.charAt(end - 1))) end--;
        return text.subSequence(start, end);
    }

    private static boolean hasLinks(CharSequence text) {
        return (text instanceof Spanned) &&
               ((Spanned) text).getSpans(0, text.length(), URLSpan.class).length > 0;
    }
}
