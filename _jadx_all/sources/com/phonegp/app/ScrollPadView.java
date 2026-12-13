package com.phonegp.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

/* loaded from: classes.dex */
public class ScrollPadView extends View {
    private long dragStart;
    private boolean dragging;
    private final Paint fill;
    private int flashArrow;
    private long flashUntil;
    private float knobY;
    private Listener listener;
    private boolean middleDown;
    private final Path path;
    private final Runnable repeat;
    private final Paint stroke;
    private final Handler ui;
    private int wheelDir;

    public interface Listener {
        void onMiddle(boolean z);

        void onWheel(int i);
    }

    public ScrollPadView(Context context) {
        super(context);
        this.fill = new Paint(1);
        this.stroke = new Paint(1);
        this.path = new Path();
        this.ui = new Handler(Looper.getMainLooper());
        this.repeat = new Runnable() { // from class: com.phonegp.app.ScrollPadView.1
            @Override // java.lang.Runnable
            public void run() {
                if (!ScrollPadView.this.dragging || ScrollPadView.this.wheelDir == 0 || ScrollPadView.this.listener == null) {
                    return;
                }
                if (System.currentTimeMillis() - ScrollPadView.this.dragStart > 4000) {
                    ScrollPadView.this.dragging = false;
                    ScrollPadView.this.wheelDir = 0;
                    ScrollPadView.this.knobY = 0.0f;
                    ScrollPadView.this.invalidate();
                    return;
                }
                ScrollPadView.this.listener.onWheel(ScrollPadView.this.wheelDir * 120);
                ScrollPadView.this.flashUntil = System.currentTimeMillis() + 160;
                ScrollPadView.this.postInvalidateDelayed(70L);
                ScrollPadView.this.ui.postDelayed(this, 70L);
            }
        };
        this.stroke.setStyle(Paint.Style.STROKE);
        this.stroke.setStrokeWidth(dp(2.0f));
        this.stroke.setColor(872415231);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    private float dp(float f) {
        return f * getResources().getDisplayMetrics().density;
    }

    @Override // android.view.View
    protected void onMeasure(int i, int i2) {
        setMeasuredDimension((int) dp(120.0f), (int) dp(244.0f));
    }

    private RectF middleRect() {
        return new RectF(0.0f, dp(94.0f), dp(56.0f), dp(150.0f));
    }

    private RectF trackRect() {
        return new RectF(dp(68.0f), dp(6.0f), dp(118.0f), dp(238.0f));
    }

    private RectF knobRect() {
        RectF trackRect = trackRect();
        float centerY = trackRect.centerY() + this.knobY;
        return new RectF(trackRect.left + dp(8.0f), centerY - dp(20.0f), trackRect.right - dp(8.0f), centerY + dp(20.0f));
    }

    private float maxKnobY() {
        return (trackRect().height() / 2.0f) - dp(44.0f);
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        drawMiddle(canvas);
        drawScroll(canvas);
        if ((this.dragging || this.flashArrow != 0 || this.middleDown) && System.currentTimeMillis() < this.flashUntil) {
            postInvalidateDelayed(60L);
        }
    }

    private void drawMiddle(Canvas canvas) {
        RectF middleRect = middleRect();
        float centerX = middleRect.centerX();
        float centerY = middleRect.centerY();
        float min = Math.min(middleRect.width(), middleRect.height()) / 2.0f;
        this.fill.setColor(this.middleDown ? -867201537 : 1711276032);
        canvas.drawCircle(centerX, centerY, min, this.fill);
        this.stroke.setColor(872415231);
        canvas.drawCircle(centerX, centerY, min, this.stroke);
        float f = 1.06f * min;
        float f2 = min * 1.42f;
        float f3 = f / 2.0f;
        float f4 = f2 / 2.0f;
        RectF rectF = new RectF(centerX - f3, centerY - f4, f3 + centerX, centerY + f4);
        rectF.top += dp(2.0f);
        this.fill.setColor(this.middleDown ? -1379841 : -3156254);
        float f5 = f * 0.42f;
        canvas.drawRoundRect(rectF, f5, f5, this.fill);
        this.stroke.setColor(-13945788);
        this.stroke.setStrokeWidth(dp(2.0f));
        canvas.drawRoundRect(rectF, f5, f5, this.stroke);
        canvas.drawLine(centerX, (0.24f * f2) + rectF.top, centerX, rectF.top + (f2 * 0.52f), this.stroke);
        this.stroke.setColor(872415231);
    }

    private void drawScroll(Canvas canvas) {
        RectF trackRect = trackRect();
        this.fill.setColor(1711276032);
        canvas.drawRoundRect(trackRect, dp(24.0f), dp(24.0f), this.fill);
        this.stroke.setColor(872415231);
        canvas.drawRoundRect(trackRect, dp(24.0f), dp(24.0f), this.stroke);
        float centerX = trackRect.centerX();
        this.path.reset();
        float dp = trackRect.top + dp(22.0f);
        this.path.moveTo(centerX, dp - dp(9.0f));
        this.path.lineTo(centerX - dp(9.0f), dp(6.0f) + dp);
        this.path.lineTo(dp(9.0f) + centerX, dp + dp(6.0f));
        this.path.close();
        this.fill.setColor(this.flashArrow == 1 ? -11563521 : -1511946);
        canvas.drawPath(this.path, this.fill);
        this.path.reset();
        float dp2 = trackRect.bottom - dp(22.0f);
        this.path.moveTo(centerX, dp(9.0f) + dp2);
        this.path.lineTo(centerX - dp(9.0f), dp2 - dp(6.0f));
        this.path.lineTo(centerX + dp(9.0f), dp2 - dp(6.0f));
        this.path.close();
        this.fill.setColor(this.flashArrow == 2 ? -11563521 : -1511946);
        canvas.drawPath(this.path, this.fill);
        RectF knobRect = knobRect();
        this.fill.setColor(this.dragging ? -11563521 : -857149962);
        canvas.drawRoundRect(knobRect, dp(14.0f), dp(14.0f), this.fill);
        this.stroke.setColor(1712001568);
        ctxLine(canvas, knobRect);
        this.stroke.setColor(872415231);
    }

    private void ctxLine(Canvas canvas, RectF rectF) {
        canvas.drawRoundRect(rectF, dp(14.0f), dp(14.0f), this.stroke);
        rectF.centerX();
        this.stroke.setStrokeWidth(dp(1.6f));
        this.stroke.setColor(1714107460);
        for (int i = -1; i <= 1; i++) {
            float centerY = rectF.centerY() + (i * dp(5.0f));
            canvas.drawLine(rectF.left + dp(10.0f), centerY, rectF.right - dp(10.0f), centerY, this.stroke);
        }
        this.stroke.setStrokeWidth(dp(2.0f));
        this.stroke.setColor(872415231);
    }

    private boolean hitUp(float f, float f2) {
        RectF trackRect = trackRect();
        return trackRect.contains(f, f2) && f2 < trackRect.top + dp(42.0f);
    }

    private boolean hitDown(float f, float f2) {
        RectF trackRect = trackRect();
        return trackRect.contains(f, f2) && f2 > trackRect.bottom - dp(42.0f);
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent motionEvent) {
        if (this.listener == null) {
            return false;
        }
        float x = motionEvent.getX();
        float y = motionEvent.getY();
        switch (motionEvent.getActionMasked()) {
            case Keys.K_KEY /* 0 */:
                if (middleRect().contains(x, y)) {
                    this.middleDown = true;
                    this.flashUntil = System.currentTimeMillis() + 180;
                    invalidate();
                    this.listener.onMiddle(true);
                    return true;
                }
                if (x < dp(58.0f) || y < dp(2.0f) || y > getHeight() - dp(2.0f)) {
                    return false;
                }
                if (y < dp(50.0f)) {
                    this.flashArrow = 1;
                    this.flashUntil = System.currentTimeMillis() + 160;
                    invalidate();
                    this.listener.onWheel(120);
                    return true;
                }
                if (y > getHeight() - dp(50.0f)) {
                    this.flashArrow = 2;
                    this.flashUntil = System.currentTimeMillis() + 160;
                    invalidate();
                    this.listener.onWheel(-120);
                    return true;
                }
                this.dragging = true;
                this.dragStart = System.currentTimeMillis();
                updateKnob(y);
                this.ui.removeCallbacks(this.repeat);
                this.ui.post(this.repeat);
                invalidate();
                return true;
            case 1:
            case 3:
                if (this.middleDown) {
                    this.middleDown = false;
                    this.listener.onMiddle(false);
                }
                this.dragging = false;
                this.wheelDir = 0;
                this.knobY = 0.0f;
                this.ui.removeCallbacks(this.repeat);
                this.flashArrow = 0;
                invalidate();
                return true;
            case 2:
                if (!this.dragging) {
                    return true;
                }
                updateKnob(y);
                invalidate();
                return true;
            default:
                return true;
        }
    }

    private void updateKnob(float f) {
        float centerY = f - trackRect().centerY();
        float maxKnobY = maxKnobY();
        if (centerY > maxKnobY) {
            centerY = maxKnobY;
        }
        float f2 = -maxKnobY;
        if (centerY < f2) {
            centerY = f2;
        }
        this.knobY = centerY;
        if (centerY < (-dp(10.0f))) {
            this.wheelDir = 1;
        } else if (centerY <= dp(10.0f)) {
            this.wheelDir = 0;
        } else {
            this.wheelDir = -1;
        }
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        this.ui.removeCallbacks(this.repeat);
        this.dragging = false;
        this.wheelDir = 0;
        super.onDetachedFromWindow();
    }
}
