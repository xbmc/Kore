package org.xbmc.kore.ui.widgets;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;

import com.google.android.material.color.MaterialColors;

import org.xbmc.kore.R;
import org.xbmc.kore.databinding.MediaPlaybackBarBinding;
import org.xbmc.kore.host.HostConnection;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.method.Player;
import org.xbmc.kore.jsonrpc.type.GlobalType;
import org.xbmc.kore.jsonrpc.type.PlayerType;
import org.xbmc.kore.utils.LogUtils;
import org.xbmc.kore.utils.UIUtils;

/**
 * This presents a row of buttons that allow for media control
 * The buttons are (in order) previous, rewind, play/pause, forward, next
 * Include this in a layout and the buttons work as expected, sending each command to Kodi without further processing.
 * During playback this view needs to be manually updated, by calling {@link MediaPlaybackBar#setPlaybackState}
 * when the playback state changes on Kodi. This view could be auto-suficient by subscribing to
 * {@link org.xbmc.kore.host.HostConnectionObserver} and keeping itself updated when the state changes, but given
 * that clients of this view are most likely already subscribers of that, this prevents the proliferation of observers
 */
public class MediaPlaybackBar extends LinearLayout {
    private static final String TAG = LogUtils.makeLogTag(MediaPlaybackBar.class);

    private static final int VIEW_MODE_FULL = 0,
            VIEW_MODE_NO_STOP_BUTTON = 1,
            VIEW_MODE_SINGLE_MOVEMENT_BUTTONS = 2;

    HostConnection connection;
    MediaPlaybackBarBinding binding;
    int activePlayerId = -1;
    String activePlayerType = PlayerType.GetActivePlayersReturnType.VIDEO;
    int viewMode;

    // Large filled play/pause button (Material 3 media player look). Used in the full layouts (Now playing tab,
    // now playing panel); the compact single movement layout (remote tab) keeps the standard icon buttons
    private boolean playButtonEmphasized = false;
    private ViewGroup.LayoutParams originalPlayLayoutParams;
    private Drawable originalPlayBackground;
    private ColorStateList originalPlayTint;
    private ImageView.ScaleType originalPlayScaleType;
    private int[] originalPlayPadding;
    private int originalGravity;

    public MediaPlaybackBar(Context context) {
        this(context, null);
    }

    public MediaPlaybackBar(Context context, AttributeSet attributeSet) {
        this(context, attributeSet, 0);
    }

    public MediaPlaybackBar(Context context, AttributeSet attributeSet, int defStyle) {
        super(context, attributeSet, defStyle);
        if (isInEditMode()) return;

        TypedArray a = context.getTheme().obtainStyledAttributes(attributeSet, R.styleable.MediaPlaybackBar, 0, 0);
        try {
            viewMode = a.getInt(R.styleable.MediaPlaybackBar_view_mode, VIEW_MODE_FULL);
        } finally {
            a.recycle();
        }
        initializeView(context);
        updateViewMode();
        updatePlayButtonStyle();
    }

    private void initializeView(Context context) {
        LayoutInflater inflater = (LayoutInflater) context.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
        binding = MediaPlaybackBarBinding.inflate(inflater, this);

        connection = HostManager.getInstance(context).getConnection();
        binding.play.setOnClickListener(v -> {
            new Player.PlayPause(activePlayerId)
                    .execute(connection, null, null);
        });
        binding.stop.setOnClickListener(v -> {
            new Player.Stop(activePlayerId)
                    .execute(connection, null, null);
        });
        binding.fastForward.setOnClickListener(v -> {
            new Player.SetSpeed(activePlayerId, GlobalType.IncrementDecrement.INCREMENT)
                    .execute(connection, null, null);
        });
        binding.rewind.setOnClickListener(v -> {
            new Player.SetSpeed(activePlayerId, GlobalType.IncrementDecrement.DECREMENT)
                    .execute(connection, null, null);
        });
        binding.previous.setOnClickListener(v -> {
            new Player.GoTo(activePlayerId, Player.GoTo.PREVIOUS)
                    .execute(connection, null, null);
        });
        binding.next.setOnClickListener(v -> {
            new Player.GoTo(activePlayerId, Player.GoTo.NEXT)
                    .execute(connection, null, null);
        });
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        binding = null;
    }

    public int getViewMode() { return viewMode; }

    public void setViewMode(int viewMode) {
        this.viewMode = viewMode;
        updateViewMode();
        updatePlayButtonStyle();
        invalidate();
        requestLayout();
    }

    private void updateViewMode() {
        binding.stop.setVisibility(View.VISIBLE);
        binding.next.setVisibility(View.VISIBLE);
        binding.previous.setVisibility(View.VISIBLE);
        binding.fastForward.setVisibility(View.VISIBLE);
        binding.rewind.setVisibility(View.VISIBLE);

        if (viewMode == VIEW_MODE_NO_STOP_BUTTON) {
            binding.stop.setVisibility(View.GONE);
        } else if (viewMode == VIEW_MODE_SINGLE_MOVEMENT_BUTTONS) {
            if (activePlayerType.equals(PlayerType.GetActivePlayersReturnType.VIDEO)) {
                binding.next.setVisibility(View.GONE);
                binding.previous.setVisibility(View.GONE);
            } else {
                binding.fastForward.setVisibility(View.GONE);
                binding.rewind.setVisibility(View.GONE);
            }
        }
    }

    /**
     * In the full view modes the play/pause button is shown as a large filled (colorPrimary) circular icon button,
     * flanked by the standard icon buttons. In the single movement buttons mode (used in the compact remote media
     * card) all buttons keep the standard icon button look
     */
    private void updatePlayButtonStyle() {
        boolean emphasize = viewMode != VIEW_MODE_SINGLE_MOVEMENT_BUTTONS;
        if (emphasize == playButtonEmphasized) return;
        playButtonEmphasized = emphasize;

        ImageView play = binding.play;
        if (emphasize) {
            originalPlayLayoutParams = new LinearLayout.LayoutParams((LinearLayout.LayoutParams) play.getLayoutParams());
            originalPlayBackground = play.getBackground();
            originalPlayTint = play.getImageTintList();
            originalPlayScaleType = play.getScaleType();
            originalPlayPadding = new int[] {play.getPaddingStart(), play.getPaddingTop(),
                                             play.getPaddingEnd(), play.getPaddingBottom()};
            originalGravity = getGravity();

            Resources resources = getResources();
            int size = resources.getDimensionPixelSize(R.dimen.playing_play_button_size);
            int margin = resources.getDimensionPixelSize(R.dimen.playing_play_button_margin);
            int iconPadding = resources.getDimensionPixelSize(R.dimen.playing_play_button_icon_padding);

            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(size, size, 0);
            layoutParams.gravity = Gravity.CENTER_VERTICAL;
            layoutParams.setMarginStart(margin);
            layoutParams.setMarginEnd(margin);
            play.setLayoutParams(layoutParams);
            play.setBackgroundResource(R.drawable.playing_button_filled_background);
            play.setImageTintList(ColorStateList.valueOf(
                    MaterialColors.getColor(play, com.google.android.material.R.attr.colorOnPrimary)));
            play.setScaleType(ImageView.ScaleType.FIT_CENTER);
            play.setPaddingRelative(iconPadding, iconPadding, iconPadding, iconPadding);
            setGravity(Gravity.CENTER_VERTICAL);
        } else if (originalPlayLayoutParams != null) {
            play.setLayoutParams(originalPlayLayoutParams);
            play.setBackground(originalPlayBackground);
            play.setImageTintList(originalPlayTint);
            play.setScaleType(originalPlayScaleType);
            play.setPaddingRelative(originalPlayPadding[0], originalPlayPadding[1],
                                    originalPlayPadding[2], originalPlayPadding[3]);
            setGravity(originalGravity);
        }
    }

    /**
     * Update the playback state. This needs to be called when the playback state of Kodi changes
     * @param getActivePlayersResult Current active player id
     * @param speed Playback speed
     */
    public void setPlaybackState(PlayerType.GetActivePlayersReturnType getActivePlayersResult, int speed) {
        this.activePlayerId = getActivePlayersResult.playerid;
        this.activePlayerType = getActivePlayersResult.type;
        updateViewMode();
        UIUtils.setPlayPauseButtonIcon(getContext(), binding.play, speed == 1);
    }
}
