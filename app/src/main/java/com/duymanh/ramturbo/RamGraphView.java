package com.duymanh.ramturbo;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

public class RamGraphView extends View {

    private final List<Float> samples = new ArrayList<>();
    private final int maxSamples = 30;
    private Paint linePaint;
    private Paint fillPaint;
    private Paint gridPaint;
    private final Path linePath = new Path();
    private final Path fillPath = new Path();

    public RamGraphView(Context context) {
        super(context);
        init();
    }

    public RamGraphView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        float density = getResources().getDisplayMetrics().density;

        linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2f * density);
        linePaint.setColor(Color.parseColor("#00E5A0"));

        fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setStyle(Paint.Style.FILL);

        gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        gridPaint.setColor(Color.parseColor("#182636"));
        gridPaint.setStrokeWidth(1f * density);
    }

    public void addSample(float pct) {
        samples.add(Math.max(0f, Math.min(100f, pct)));
        if (samples.size() > maxSamples) {
            samples.remove(0);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        canvas.drawLine(0, h * 0.25f, w, h * 0.25f, gridPaint);
        canvas.drawLine(0, h * 0.50f, w, h * 0.50f, gridPaint);
        canvas.drawLine(0, h * 0.75f, w, h * 0.75f, gridPaint);

        if (samples.size() < 2) return;

        fillPaint.setShader(new LinearGradient(0, 0, 0, h,
                Color.parseColor("#4400E5A0"), Color.parseColor("#0000E5A0"), Shader.TileMode.CLAMP));

        linePath.reset();
        fillPath.reset();

        float stepX = (float) w / (maxSamples - 1);
        int offset = maxSamples - samples.size();

        for (int i = 0; i < samples.size(); i++) {
            float x = (offset + i) * stepX;
            float y = h - (samples.get(i) / 100f) * (h - 8f) - 4f;
            if (i == 0) {
                linePath.moveTo(x, y);
                fillPath.moveTo(x, h);
                fillPath.lineTo(x, y);
            } else {
                linePath.lineTo(x, y);
                fillPath.lineTo(x, y);
            }
            if (i == samples.size() - 1) {
                fillPath.lineTo(x, h);
                fillPath.close();
            }
        }

        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(linePath, linePaint);
    }
}
