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
package org.xbmc.kore.ui.widgets;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import androidx.annotation.AttrRes;
import androidx.annotation.NonNull;

import org.xbmc.kore.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Vertical A–Z strip for jumping through long lists: touch or drag over a letter to jump to the first item
 * starting with it. Only the letters present in the list are shown.
 */
public class LetterIndexBar extends View {

    public interface Listener {
        /**
         * @param index Index of the letter (as given to {@link #setLetters})
         * @param touching False once the finger lifts
         */
        void onLetter(int index, boolean touching);
    }

    private final List<String> letters = new ArrayList<>();
    private final List<Boolean> folderFlags = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int normalColor;
    private final int folderColor;
    private final int activeColor;
    private final float maxTextSize;
    private int activeIndex = -1;
    private Listener listener;

    public LetterIndexBar(Context context) {
        super(context);
        normalColor = resolveColor(context, R.attr.colorOnSurfaceVariant);
        folderColor = resolveColor(context, R.attr.colorTertiary);
        activeColor = resolveColor(context, R.attr.colorPrimary);
        dividerPaint.setColor(normalColor);
        dividerPaint.setAlpha(110);
        dividerPaint.setStrokeWidth(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1, getResources().getDisplayMetrics()));
        maxTextSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12, getResources().getDisplayMetrics());
        paint.setTextAlign(Paint.Align.CENTER);
        int vertical = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 8, getResources().getDisplayMetrics());
        setPadding(0, vertical, 0, vertical);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setLetters(List<String> newLetters) {
        setLetters(newLetters, null);
    }

    /**
     * @param isFolder Per letter, whether it belongs to the folders group (drawn in another colour, with a divider
     *                 before the files group). Null when there's a single group
     */
    public void setLetters(List<String> newLetters, List<Boolean> isFolder) {
        letters.clear();
        letters.addAll(newLetters);
        folderFlags.clear();
        for (int i = 0; i < newLetters.size(); i++) {
            folderFlags.add(isFolder != null && i < isFolder.size() && Boolean.TRUE.equals(isFolder.get(i)));
        }
        activeIndex = -1;
        invalidate();
    }

    public boolean isFolderLetter(int index) {
        return index >= 0 && index < folderFlags.size() && folderFlags.get(index);
    }

    public int getLetterCount() {
        return letters.size();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (letters.isEmpty()) return;
        float top = getPaddingTop();
        float cell = (getHeight() - getPaddingTop() - getPaddingBottom()) / (float) letters.size();
        paint.setTextSize(Math.min(maxTextSize, cell * 0.85f));
        float x = getWidth() / 2f;
        Paint.FontMetrics fm = paint.getFontMetrics();
        float baselineOffset = -(fm.ascent + fm.descent) / 2f;
        for (int i = 0; i < letters.size(); i++) {
            boolean active = i == activeIndex;
            boolean folder = isFolderLetter(i);
            paint.setColor(active ? activeColor : folder ? folderColor : normalColor);
            paint.setTypeface(active || folder ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            canvas.drawText(letters.get(i), x, top + cell * i + cell / 2f + baselineOffset, paint);
            // Divider between the folders group and the files group
            if (folder && i + 1 < letters.size() && !isFolderLetter(i + 1)) {
                float y = top + cell * (i + 1);
                canvas.drawLine(getWidth() * 0.25f, y, getWidth() * 0.75f, y, dividerPaint);
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (letters.isEmpty()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                // fall through
            case MotionEvent.ACTION_MOVE: {
                float cell = (getHeight() - getPaddingTop() - getPaddingBottom()) / (float) letters.size();
                int index = (int) ((event.getY() - getPaddingTop()) / cell);
                index = Math.max(0, Math.min(letters.size() - 1, index));
                if (index != activeIndex) {
                    activeIndex = index;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    invalidate();
                    if (listener != null) listener.onLetter(index, true);
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                getParent().requestDisallowInterceptTouchEvent(false);
                if (listener != null && activeIndex >= 0) listener.onLetter(activeIndex, false);
                activeIndex = -1;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    private static int resolveColor(Context context, @AttrRes int attr) {
        TypedValue tv = new TypedValue();
        if (!context.getTheme().resolveAttribute(attr, tv, true)) return 0xFF888888;
        return tv.resourceId != 0 ? context.getColor(tv.resourceId) : tv.data;
    }
}
