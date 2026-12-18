package sketchware.plus.utility;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.DisplayMetrics;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * An OnTouchListener that filters out drag/swipe gestures and edge back gestures
 * to prevent accidental clicks when a back gesture originates on a clickable view.
 */
public class PreventSwipeClickListener implements View.OnTouchListener {
    private static final long MAX_TAP_DURATION_MS = 400;
    private static final float EDGE_MARGIN_DP = 48f;

    private float startX;
    private float startY;
    private long downTimeMs;
    private boolean isSwipeOrEdge;
    private final View.OnClickListener clickListener;
    private final int touchSlop;
    private final float edgeMarginPx;
    private final int screenWidthPx;

    public PreventSwipeClickListener(Context context, View.OnClickListener clickListener) {
        this.clickListener = clickListener;
        ViewConfiguration vc = ViewConfiguration.get(context);
        this.touchSlop = vc.getScaledTouchSlop();
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        this.screenWidthPx = dm.widthPixels;
        this.edgeMarginPx = EDGE_MARGIN_DP * dm.density;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouch(View v, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                startX = event.getRawX();
                startY = event.getRawY();
                downTimeMs = System.currentTimeMillis();

                // If touch starts near left edge or right edge of screen, it's a back gesture!
                boolean isNearLeftEdge = startX <= edgeMarginPx;
                boolean isNearRightEdge = startX >= (screenWidthPx - edgeMarginPx);
                isSwipeOrEdge = isNearLeftEdge || isNearRightEdge;

                v.setPressed(!isSwipeOrEdge);
            }
            case MotionEvent.ACTION_MOVE -> {
                if (!isSwipeOrEdge) {
                    float deltaX = Math.abs(event.getRawX() - startX);
                    float deltaY = Math.abs(event.getRawY() - startY);
                    if (deltaX > touchSlop || deltaY > touchSlop) {
                        isSwipeOrEdge = true;
                        v.setPressed(false);
                    }
                }
            }
            case MotionEvent.ACTION_UP -> {
                v.setPressed(false);
                long duration = System.currentTimeMillis() - downTimeMs;
                if (!isSwipeOrEdge && duration <= MAX_TAP_DURATION_MS) {
                    v.playSoundEffect(SoundEffectConstants.CLICK);
                    if (clickListener != null) {
                        clickListener.onClick(v);
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL -> {
                v.setPressed(false);
                isSwipeOrEdge = true;
                return true;
            }
        }
        return true;
    }
}
