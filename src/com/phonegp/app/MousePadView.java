package com.phonegp.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/* loaded from: classes.dex */
public class MousePadView extends View {
    private final Paint fill;
    private long flashUntil;
    private Listener listener;
    private int pressed;
    private final Paint stroke;

    public interface Listener {
        void onButton(int i, boolean z);
    }

    public MousePadView(Context context) {
        super(context);
        this.fill = new Paint(1);
        this.stroke = new Paint(1);
        this.pressed = -1;
        this.stroke.setStyle(Paint.Style.STROKE);
        this.stroke.setStrokeWidth(dp(2.0f));
        this.stroke.setColor(-871689696);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    private float dp(float f) {
        return f * getResources().getDisplayMetrics().density;
    }

    @Override // android.view.View
    protected void onMeasure(int i, int i2) {
        setMeasuredDimension((int) dp(154.0f), (int) dp(80.0f));
    }

    private RectF leftRect() {
        return new RectF(dp(2.0f), dp(4.0f), dp(74.0f), dp(76.0f));
    }

    private RectF rightRect() {
        return new RectF(dp(80.0f), dp(4.0f), dp(152.0f), dp(76.0f));
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        drawMouse(canvas, leftRect(), true);
        drawMouse(canvas, rightRect(), false);
        if (this.pressed < 0 || System.currentTimeMillis() >= this.flashUntil) {
            return;
        }
        postInvalidateDelayed(60L);
    }

    private void drawMouse(Canvas canvas, RectF rectF, boolean z) {
        float centerX = rectF.centerX();
        float centerY = rectF.centerY();
        float min = Math.min(rectF.width(), rectF.height()) / 2.0f;
        this.fill.setColor(1711276032);
        canvas.drawCircle(centerX, centerY, min, this.fill);
        float f = 1.02f * min;
        float f2 = 1.42f * min;
        float f3 = f / 2.0f;
        float f4 = f2 / 2.0f;
        RectF rectF2 = new RectF(centerX - f3, centerY - f4, f3 + centerX, f4 + centerY);
        rectF2.top += dp(2.0f);
        this.fill.setColor(-3156254);
        float f5 = f * 0.42f;
        canvas.drawRoundRect(rectF2, f5, f5, this.fill);
        canvas.save();
        canvas.clipRect(z ? rectF2.left : centerX, rectF2.top, z ? centerX : rectF2.right, rectF2.top + (0.46f * f2));
        this.fill.setColor(-11563521);
        canvas.drawRoundRect(rectF2, f5, f5, this.fill);
        canvas.restore();
        this.stroke.setStrokeWidth(dp(2.2f));
        this.stroke.setColor(-13945788);
        canvas.drawLine(centerX, rectF2.top + (0.22f * f2), centerX, rectF2.top + (f2 * 0.5f), this.stroke);
        this.stroke.setStrokeWidth(dp(2.0f));
        this.stroke.setColor(-871689696);
        canvas.drawRoundRect(rectF2, f5, f5, this.stroke);
        if (this.pressed == (z ? 0 : 1)) {
            this.fill.setColor(860851711);
            canvas.drawCircle(centerX, centerY, min, this.fill);
        }
    }

    private int hit(float f, float f2) {
        if (leftRect().contains(f, f2)) {
            return 0;
        }
        return rightRect().contains(f, f2) ? 1 : -1;
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent motionEvent) {
        if (this.listener == null) {
            return false;
        }
        switch (motionEvent.getActionMasked()) {
            case Keys.K_KEY /* 0 */:
                int hit = hit(motionEvent.getX(), motionEvent.getY());
                if (hit < 0) {
                    return false;
                }
                this.pressed = hit;
                this.flashUntil = System.currentTimeMillis() + 180;
                invalidate();
                this.listener.onButton(hit, true);
                return true;
            case 1:
            case 3:
                int i = this.pressed;
                this.pressed = -1;
                invalidate();
                if (i == 0 || i == 1) {
                    this.listener.onButton(i, false);
                }
                return true;
            case 2:
            default:
                return true;
        }
    }
}
