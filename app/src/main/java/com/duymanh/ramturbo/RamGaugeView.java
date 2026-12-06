package com.duymanh.ramturbo;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

public class RamGaugeView extends View {

    private Paint trackPaint;
    private Paint progressPaint;
    private Paint pctPaint;
    private Paint subPaint;
    private Paint labelPaint;
    private RectF oval;

    private float targetPct = 0f;
    private float currentPct = 0f;
    private String subtitle = "-- / -- GB";

    public RamGaugeView(Context context) {
        super(context);
        init();
    }

    public RamGaugeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        float density = getResources().getDisplayMetrics().density;

        trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(14f * density);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        trackPaint.setColor(Color.parseColor("#182536"));

        progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        progressPaint.setStyle(Paint.Style.STROKE);
        progressPaint.setStrokeWidth(14f * density);
        progressPaint.setStrokeCap(Paint.Cap.ROUND);
        progressPaint.setColor(Color.parseColor("#00E5A0"));

        labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelPaint.setColor(Color.parseColor("#8B9CB0"));
        labelPaint.setTextSize(10f * density);
        labelPaint.setTextAlign(Paint.Align.CENTER);

        pctPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pctPaint.setColor(Color.parseColor("#F0F6FC"));
        pctPaint.setTextSize(34f * density);
        pctPaint.setFakeBoldText(true);
        pctPaint.setTextAlign(Paint.Align.CENTER);

        subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        subPaint.setColor(Color.parseColor("#00C8FF"));
        subPaint.setTextSize(12f * density);
        subPaint.setTextAlign(Paint.Align.CENTER);

        oval = new RectF();
    }

    public void setProgress(float percent, String sub) {
        this.targetPct = Math.max(0f, Math.min(100f, percent));
        this.subtitle = sub;
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (Math.abs(targetPct - currentPct) > 0.3f) {
            currentPct += (targetPct - currentPct) * 0.22f;
            postInvalidateOnAnimation();
        } else {
            currentPct = targetPct;
        }

        float w = getWidth();
        float h = getHeight();
        float pad = trackPaint.getStrokeWidth();
        oval.set(pad, pad, w - pad, h - pad);

        if (currentPct >= 82f) {
            progressPaint.setColor(Color.parseColor("#FF4D6A"));
        } else if (currentPct >= 65f) {
            progressPaint.setColor(Color.parseColor("#FFB020"));
        } else {
            progressPaint.setColor(Color.parseColor("#00E5A0"));
        }

        canvas.drawArc(oval, 135f, 270f, false, trackPaint);
        float sweep = (currentPct / 100f) * 270f;
        canvas.drawArc(oval, 135f, sweep, false, progressPaint);

        float cx = w / 2f;
        float cy = h / 2f;
        float density = getResources().getDisplayMetrics().density;

        canvas.drawText("RAM ĐANG DÙNG", cx, cy - 26f * density, labelPaint);
        canvas.drawText(Math.round(currentPct) + "%", cx, cy + 12f * density, pctPaint);
        canvas.drawText(subtitle, cx, cy + 32f * density, subPaint);
    }
}
