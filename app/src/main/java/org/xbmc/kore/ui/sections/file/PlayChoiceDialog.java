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

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.xbmc.kore.R;

/**
 * Dialog shown when a media file (or "play all") is tapped in the Files section, so an accidental tap
 * doesn't wipe the current playlist. Tapping outside, Back or the X closes it without doing anything.
 */
public final class PlayChoiceDialog {

    public interface Listener {
        /** Append to the end of the playlist */
        void onQueue();
        /** Insert right after what's playing now. Never called for folder dialogs */
        void onPlayNext();
        /** Replace the playlist and play now */
        void onPlayNow();
    }

    private final AlertDialog dialog;
    private final TextView subtitle;
    private String detail;
    private String nowPlaying;
    private String playlistInfo;

    private PlayChoiceDialog(AlertDialog dialog, TextView subtitle) {
        this.dialog = dialog;
        this.subtitle = subtitle;
    }

    /**
     * Shows the dialog for a single file: Add to queue / Play next / Play now (replaces playlist)
     */
    public static PlayChoiceDialog showForFile(@NonNull Context context, CharSequence title,
                                               @NonNull Listener listener) {
        return show(context, title, false, listener);
    }

    /**
     * Shows the dialog for a whole folder: Add all to queue / Play all now (replaces playlist)
     */
    public static PlayChoiceDialog showForFolder(@NonNull Context context, CharSequence title,
                                                 @NonNull Listener listener) {
        return show(context, title, true, listener);
    }

    private static PlayChoiceDialog show(Context context, CharSequence title, boolean folder, Listener listener) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context);
        View view = LayoutInflater.from(builder.getContext()).inflate(R.layout.dialog_play_choice, null);

        TextView titleView = view.findViewById(R.id.dialog_title);
        TextView subtitleView = view.findViewById(R.id.dialog_subtitle);
        MaterialButton queue = view.findViewById(R.id.dialog_queue);
        MaterialButton playNext = view.findViewById(R.id.dialog_play_next);
        MaterialButton playNow = view.findViewById(R.id.dialog_play_now);

        titleView.setText(title);
        if (folder) {
            queue.setText(R.string.action_queue_all);
            playNext.setVisibility(View.GONE);
            playNow.setText(R.string.action_play_all_replace);
        }

        AlertDialog dialog = builder.setView(view).create();
        dialog.setCanceledOnTouchOutside(true);

        view.findViewById(R.id.dialog_close).setOnClickListener(v -> dialog.cancel());
        queue.setOnClickListener(v -> {
            dialog.dismiss();
            listener.onQueue();
        });
        playNext.setOnClickListener(v -> {
            dialog.dismiss();
            listener.onPlayNext();
        });
        playNow.setOnClickListener(v -> {
            dialog.dismiss();
            listener.onPlayNow();
        });

        dialog.show();
        return new PlayChoiceDialog(dialog, subtitleView);
    }

    public boolean isShowing() {
        return dialog.isShowing();
    }

    /** Extra line right under the title (e.g. the number of files in a folder). Null to hide */
    public void setDetail(@Nullable String detail) {
        this.detail = detail;
        updateSubtitle();
    }

    /** What's currently playing on Kodi, shown under the title. Null to hide */
    public void setNowPlaying(@Nullable String nowPlaying) {
        this.nowPlaying = nowPlaying;
        updateSubtitle();
    }

    /** Short description of the target playlist (e.g. "12 items in playlist"). Null to hide */
    public void setPlaylistInfo(@Nullable String playlistInfo) {
        this.playlistInfo = playlistInfo;
        updateSubtitle();
    }

    private void updateSubtitle() {
        StringBuilder sb = new StringBuilder();
        if (!TextUtils.isEmpty(detail)) {
            sb.append(detail);
        }
        if (!TextUtils.isEmpty(nowPlaying)) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(subtitle.getContext().getString(R.string.now_playing_with_title, nowPlaying));
        }
        if (!TextUtils.isEmpty(playlistInfo)) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(playlistInfo);
        }
        subtitle.setText(sb);
        subtitle.setVisibility(sb.length() > 0 ? View.VISIBLE : View.GONE);
    }
}
