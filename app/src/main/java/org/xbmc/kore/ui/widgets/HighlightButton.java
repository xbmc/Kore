/*
 * Copyright 2017 Martijn Brekhof. All rights reserved.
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
package org.xbmc.kore.ui.widgets;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.AppCompatImageButton;

import com.google.android.material.color.MaterialColors;

import org.xbmc.kore.R;

/**
 * Image button with a toggled (highlighted) state, e.g. mute, shuffle, repeat or subtitles.
 * The highlighted state follows the Material 3 toggle icon button: a colorSecondaryContainer circular container
 * (40dp, centred, so it doesn't stretch when the button is laid out with weights) behind a
 * colorOnSecondaryContainer icon. When not highlighted the button keeps its style's look.
 */
public class HighlightButton extends AppCompatImageButton {
    public static int DEFAULT_HIGHLIGHT_COLOR = R.attr.colorOnSecondaryContainer;
    public static int DEFAULT_HIGHLIGHT_CONTAINER_COLOR = R.attr.colorSecondaryContainer;

    private int highlightColor;
    private final Paint containerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float containerRadius;

    private boolean highlight;

    public HighlightButton(Context context) {
        super(context);
        setStyle(context);
    }

    public HighlightButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        setStyle(context);
    }

    public HighlightButton(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        setStyle(context);
    }

    public void setHighlight(boolean highlight) {
        if (highlight) {
            setColorFilter(highlightColor);
        } else {
            clearColorFilter();
        }
        if (this.highlight != highlight) {
            this.highlight = highlight;
            invalidate();
        }
    }

    public boolean isHighlighted() {
        return highlight;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (highlight) {
            float radius = Math.min(containerRadius, Math.min(getWidth(), getHeight()) / 2f);
            canvas.drawCircle(getWidth() / 2f, getHeight() / 2f, radius, containerPaint);
        }
        super.onDraw(canvas);
    }

    private void setStyle(Context context) {
        highlightColor = MaterialColors.getColor(context, DEFAULT_HIGHLIGHT_COLOR, Color.WHITE);
        containerPaint.setStyle(Paint.Style.FILL);
        containerPaint.setColor(MaterialColors.getColor(context, DEFAULT_HIGHLIGHT_CONTAINER_COLOR, Color.TRANSPARENT));
        containerRadius = context.getResources().getDimension(R.dimen.playing_icon_button_container) / 2f;
    }
}
