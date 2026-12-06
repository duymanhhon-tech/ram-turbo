package com.duymanh.ramturbo;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;

public class RamGaugeView extends View {

    private Paint trackPaint;
    private Paint progressPaint;
    private Paint percentPaint;
    private Paint subTextPaint;
    private RectF arcRect;

    private float currentPercent = 0f;
    private String centerSubText = "Đang đọc RAM...";
    private ValueAnimator animator;

    public RamGaugeView(Context context) {
        super(context);
        init();
    }

    public RamGaugeView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public RamGaugeView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        float density = getResources().getDisplayMetrics().density;

        trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(16f * density);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        trackPaint.setColor(Color.parseColor("#1E293B"));

        progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        progressPaint.setStyle(Paint.Style.STROKE);
        progressPaint.setStrokeWidth(16f * density);
        progressPaint.setStrokeCap(Paint.Cap.ROUND);
        progressPaint.setColor(Color.parseColor("#00E5FF"));

        percentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        percentPaint.setColor(Color.WHITE);
        percentPaint.setTextSize(38f * density);
        percentPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        percentPaint.setTextAlign(Paint.Align.CENTER);

        subTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        subTextPaint.setColor(Color.parseColor("#94A3B8"));
        subTextPaint.setTextSize(13f * density);
        subTextPaint.setTextAlign(Paint.Align.CENTER);

        arcRect = new RectF();
    }

    public void setRamData(float targetPercent, String subText) {
        this.centerSubText = subText;
        float clamped = Math.max(0f, Math.min(100f, targetPercent));

        if (animator != null && animator.isRunning()) {
            animator.cancel();
        }
        animator = ValueAnimator.ofFloat(currentPercent, clamped);
        animator.setDuration(550);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(anim -> {
            currentPercent = (float) anim.getAnimatedValue();
            updateColor();
            invalidate();
        });
        animator.start();
    }

    private void updateColor() {
        if (currentPercent >= 82f) {
            progressPaint.setColor(Color.parseColor("#FF4D6D"));
        } else if (currentPercent >= 65f) {
            progressPaint.setColor(Color.parseColor("#FFB703"));
        } else {
            progressPaint.setColor(Color.parseColor("#00E5FF"));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        float padding = trackPaint.getStrokeWidth();
        float size = Math.min(width, height) - padding * 2;
        float left = (width - size) / 2f;
        float top = (height - size) / 2f;
        arcRect.set(left, top, left + size, top + size);

        float startAngle = 135f;
        float totalSweep = 270f;

        canvas.drawArc(arcRect, startAngle, totalSweep, false, trackPaint);
        float sweepAngle = (currentPercent / 100f) * totalSweep;
        canvas.drawArc(arcRect, startAngle, sweepAngle, false, progressPaint);

        float cx = width / 2f;
        float cy = height / 2f;
        String pctText = Math.round(currentPercent) + "%";
        canvas.drawText(pctText, cx, cy + (percentPaint.getTextSize() * 0.15f), percentPaint);
        canvas.drawText(centerSubText, cx, cy + (percentPaint.getTextSize() * 0.78f), subTextPaint);
    }
}
