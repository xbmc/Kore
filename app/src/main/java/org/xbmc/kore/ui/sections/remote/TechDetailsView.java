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

import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.AttrRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.TextViewCompat;

import org.xbmc.kore.R;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Card listing {@link TechDetails} sections as label / value rows. Values are updated in place on refresh,
 * the rows are only rebuilt when the set of rows changes, so periodic refreshes don't flicker.
 */
public class TechDetailsView extends LinearLayout {

    private final Map<String, TextView> valueViews = new HashMap<>();
    private List<String> currentKeys = new ArrayList<>();

    public TechDetailsView(Context context) {
        this(context, null);
    }

    public TechDetailsView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
    }

    public void setSections(@NonNull List<TechDetails.Section> sections) {
        List<String> keys = new ArrayList<>();
        for (TechDetails.Section section : sections) {
            keys.add("#" + section.title);
            for (TechDetails.Row row : section.rows) keys.add(row.key);
        }

        if (!keys.equals(currentKeys)) {
            rebuild(sections);
            currentKeys = keys;
        } else {
            for (TechDetails.Section section : sections) {
                for (TechDetails.Row row : section.rows) {
                    TextView value = valueViews.get(row.key);
                    if (value != null && !row.value.contentEquals(value.getText())) value.setText(row.value);
                }
            }
        }
        setVisibility(sections.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void rebuild(List<TechDetails.Section> sections) {
        removeAllViews();
        valueViews.clear();
        int padding = dp(16);
        int smallPadding = dp(4);

        TextView title = new TextView(getContext());
        applyTextAppearance(title, R.attr.textAppearanceTitleMedium);
        title.setTextColor(resolveColor(R.attr.colorOnSurface));
        title.setText(R.string.tech_title);
        title.setPadding(padding, padding, padding, 0);
        addView(title);

        for (TechDetails.Section section : sections) {
            TextView header = new TextView(getContext());
            applyTextAppearance(header, R.attr.textAppearanceLabelLarge);
            header.setTextColor(resolveColor(R.attr.colorPrimary));
            header.setText(section.title);
            header.setPadding(padding, dp(12), padding, smallPadding);
            addView(header);

            for (TechDetails.Row row : section.rows) {
                LinearLayout line = new LinearLayout(getContext());
                line.setOrientation(HORIZONTAL);
                line.setPadding(padding, smallPadding / 2, padding, smallPadding / 2);

                TextView label = new TextView(getContext());
                applyTextAppearance(label, R.attr.textAppearanceBodyMedium);
                label.setTextColor(resolveColor(R.attr.colorOnSurfaceVariant));
                label.setText(row.label);
                line.addView(label, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 2f));

                TextView value = new TextView(getContext());
                applyTextAppearance(value, R.attr.textAppearanceBodyMedium);
                value.setTextColor(resolveColor(R.attr.colorOnSurface));
                value.setText(row.value);
                value.setTextIsSelectable(true);
                value.setGravity(Gravity.END);
                LayoutParams valueParams = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 3f);
                valueParams.setMarginStart(dp(8));
                line.addView(value, valueParams);

                valueViews.put(row.key, value);
                addView(line);
            }
        }

        View bottom = new View(getContext());
        addView(bottom, new LayoutParams(LayoutParams.MATCH_PARENT, padding));
    }

    private void applyTextAppearance(TextView view, @AttrRes int attr) {
        int style = resolveStyle(attr);
        if (style != 0) TextViewCompat.setTextAppearance(view, style);
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    private int resolveStyle(@AttrRes int attr) {
        TypedValue tv = new TypedValue();
        return getContext().getTheme().resolveAttribute(attr, tv, true) ? tv.resourceId : 0;
    }

    private int resolveColor(@AttrRes int attr) {
        TypedValue tv = new TypedValue();
        if (!getContext().getTheme().resolveAttribute(attr, tv, true)) return 0xFFFFFFFF;
        return tv.resourceId != 0 ? getContext().getColor(tv.resourceId) : tv.data;
    }
}
