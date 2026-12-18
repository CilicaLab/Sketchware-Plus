package sketchware.plus.utility;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * An OnTouchListener that filters out drag/swipe gestures (such as system back gestures)
 * to prevent accidental clicks when a gesture originates on a clickable view.
 */
public class PreventSwipeClickListener implements View.OnTouchListener {
    private float startX;
    private float startY;
    private boolean isSwipe;
    private final View.OnClickListener clickListener;
    private final int touchSlop;

    public PreventSwipeClickListener(Context context, View.OnClickListener clickListener) {
        this.clickListener = clickListener;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouch(View v, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                startX = event.getRawX();
                startY = event.getRawY();
                isSwipe = false;
                v.setPressed(true);
            }
            case MotionEvent.ACTION_MOVE -> {
                float deltaX = Math.abs(event.getRawX() - startX);
                float deltaY = Math.abs(event.getRawY() - startY);
                if (deltaX > touchSlop || deltaY > touchSlop) {
                    isSwipe = true;
                    v.setPressed(false);
                }
            }
            case MotionEvent.ACTION_UP -> {
                v.setPressed(false);
                if (!isSwipe) {
                    v.playSoundEffect(SoundEffectConstants.CLICK);
                    if (clickListener != null) {
                        clickListener.onClick(v);
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL -> {
                v.setPressed(false);
                isSwipe = true;
            }
        }
        return true;
    }
}
