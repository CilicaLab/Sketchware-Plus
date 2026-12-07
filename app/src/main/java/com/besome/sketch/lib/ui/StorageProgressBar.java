package com.besome.sketch.lib.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.color.MaterialColors;

import sketchware.plus.R;

public class StorageProgressBar extends View {

    private long totalBytes = 0;
    private long otherUsedBytes = 0;
    private long sketchwareBytes = 0;

    private boolean isIndeterminate = true;

    private Paint trackPaint;
    private Paint otherUsedPaint;
    private Paint sketchwarePaint;

    private int trackColor;
    private int otherUsedColor;
    private int sketchwareColor;

    private final RectF rectF = new RectF();
    private final RectF usedRectF = new RectF();
    private final Path usedClipPath = new Path();
    private final Path trackClipPath = new Path();

    public StorageProgressBar(Context context) {
        super(context);
        init(context, null);
    }

    public StorageProgressBar(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context, attrs);
    }

    public StorageProgressBar(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context, attrs);
    }

    private void init(Context context, @Nullable AttributeSet attrs) {
        trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        otherUsedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        sketchwarePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        trackColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurfaceContainerHighest, 0xFFE0E0E0);
        otherUsedColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSecondary, 0xFF78909C);
        sketchwareColor = MaterialColors.getColor(context, R.attr.colorPrimary, 0xFF006493);

        updatePaintColors();
    }

    private void updatePaintColors() {
        trackPaint.setColor(trackColor);
        otherUsedPaint.setColor(otherUsedColor);
        sketchwarePaint.setColor(sketchwareColor);
    }

    public void setColors(int trackColor, int otherUsedColor, int sketchwareColor) {
        this.trackColor = trackColor;
        this.otherUsedColor = otherUsedColor;
        this.sketchwareColor = sketchwareColor;
        updatePaintColors();
        invalidate();
    }

    public void setIndeterminate(boolean indeterminate) {
        this.isIndeterminate = indeterminate;
        invalidate();
    }

    public void setStorageValues(long totalBytes, long totalUsedBytes, long sketchwareBytes) {
        this.totalBytes = totalBytes;
        this.sketchwareBytes = Math.max(0, sketchwareBytes);
        this.otherUsedBytes = Math.max(0, totalUsedBytes - this.sketchwareBytes);
        this.isIndeterminate = false;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int defaultHeight = (int) (18 * getResources().getDisplayMetrics().density);
        int height = resolveSize(defaultHeight, heightMeasureSpec);
        int width = resolveSize(0, widthMeasureSpec);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        float r = height / 2f;

        // Draw track background
        rectF.set(0, 0, width, height);
        canvas.drawRoundRect(rectF, r, r, trackPaint);

        if (isIndeterminate) {
            long time = System.currentTimeMillis() % 1500;
            float progress = time / 1500f;
            float sweepWidth = width * 0.35f;
            float startX = -sweepWidth + (width + sweepWidth * 2) * progress;

            trackClipPath.reset();
            trackClipPath.addRoundRect(rectF, r, r, Path.Direction.CW);

            canvas.save();
            canvas.clipPath(trackClipPath);
            rectF.set(startX, 0, startX + sweepWidth, height);
            canvas.drawRect(rectF, sketchwarePaint);
            canvas.restore();

            postInvalidateOnAnimation();
            return;
        }

        if (totalBytes <= 0) return;

        long totalUsed = otherUsedBytes + sketchwareBytes;
        if (totalUsed <= 0) return;

        double ratioOther = (double) otherUsedBytes / totalBytes;
        double ratioSketchware = (double) sketchwareBytes / totalBytes;

        float otherW = (float) (width * ratioOther);
        float sketchwareW = (float) (width * ratioSketchware);

        // Ensure sketchware segment is at least 6dp wide if sketchwareBytes > 0 so it remains visible
        float minSketchwarePx = 6 * getResources().getDisplayMetrics().density;
        if (sketchwareBytes > 0 && sketchwareW < minSketchwarePx) {
            sketchwareW = minSketchwarePx;
        }

        float totalUsedW = otherW + sketchwareW;
        if (totalUsedW > width) totalUsedW = width;

        usedClipPath.reset();
        usedRectF.set(0, 0, totalUsedW, height);
        usedClipPath.addRoundRect(usedRectF, r, r, Path.Direction.CW);

        canvas.save();
        canvas.clipPath(usedClipPath);

        // Segment 1: .sketchware Folder Storage (starts at 0, first segment)
        if (sketchwareW > 0) {
            rectF.set(0, 0, sketchwareW, height);
            canvas.drawRect(rectF, sketchwarePaint);
        }

        // Segment 2: Other Device Used (starts after .sketchware segment)
        if (otherW > 0) {
            rectF.set(sketchwareW, 0, totalUsedW, height);
            canvas.drawRect(rectF, otherUsedPaint);
        }

        canvas.restore();
    }
}
