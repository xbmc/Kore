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
import android.os.Handler;
import android.os.Looper;
import android.widget.ScrollView;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.xbmc.kore.R;
import org.xbmc.kore.host.HostManager;

/**
 * The technical details card in a dialog, refreshed every 2 s while it's open.
 * Opened from the ⋮ menu of the playback controls, so there's no need to switch screens.
 */
public final class TechDetailsDialog {
    private static final int REFRESH_MS = 2000;

    private TechDetailsDialog() { }

    public static void show(Context context) {
        final TechDetailsView detailsView = new TechDetailsView(context);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(detailsView);

        final AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setView(scroll)
                .setPositiveButton(R.string.close, null)
                .create();

        final Handler handler = new Handler(Looper.getMainLooper());
        final TechDetails techDetails = new TechDetails(context);
        final HostManager hostManager = HostManager.getInstance(context);
        final Runnable refresh = new Runnable() {
            @Override
            public void run() {
                if (!dialog.isShowing()) return;
                techDetails.load(hostManager.getConnection(), handler, sections -> {
                    if (dialog.isShowing()) detailsView.setSections(sections);
                });
                handler.postDelayed(this, REFRESH_MS);
            }
        };
        dialog.setOnShowListener(d -> handler.post(refresh));
        dialog.setOnDismissListener(d -> handler.removeCallbacks(refresh));
        dialog.show();
    }
}
