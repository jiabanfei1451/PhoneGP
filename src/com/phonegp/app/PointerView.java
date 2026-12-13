package com.phonegp.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/* loaded from: classes.dex */
public class PointerView extends View {
    private final Paint fill;
    private final Path path;
    private final Paint stroke;

    public PointerView(Context context) {
        super(context);
        this.fill = new Paint(1);
        this.stroke = new Paint(1);
        this.path = new Path();
        this.fill.setColor(-1);
        this.fill.setStyle(Paint.Style.FILL);
        this.stroke.setColor(-872415232);
        this.stroke.setStyle(Paint.Style.STROKE);
        this.stroke.setStrokeWidth(dp(2.0f));
        setClickable(false);
        setFocusable(false);
    }

    private float dp(float f) {
        return f * getResources().getDisplayMetrics().density;
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        float width = getWidth();
        float height = getHeight();
        this.path.reset();
        this.path.moveTo(0.0f, 0.0f);
        this.path.lineTo(0.0f, 0.78f * height);
        this.path.lineTo(0.26f * width, height * 0.6f);
        this.path.lineTo(0.42f * width, 1.0f * height);
        this.path.lineTo(0.6f * width, 0.9f * height);
        this.path.lineTo(0.44f * width, 0.54f * height);
        this.path.lineTo(width * 0.72f, height * 0.5f);
        this.path.close();
        canvas.drawPath(this.path, this.fill);
        canvas.drawPath(this.path, this.stroke);
    }

    public void moveBy(float f, float f2) {
        float x = getX() + f;
        float y = getY() + f2;
        if (getParent() instanceof View) {
            View view = (View) getParent();
            x = Math.max(0.0f, Math.min(view.getWidth() - getWidth(), x));
            y = Math.max(0.0f, Math.min(view.getHeight() - getHeight(), y));
        }
        setX(x);
        setY(y);
    }

    public void resetTo(int i, int i2) {
        // i,i2 是父容器宽高；箭头热点在左上角，居中要减掉自身尺寸
        float w = getWidth() > 0 ? getWidth() : dp(26.0f);
        float h = getHeight() > 0 ? getHeight() : dp(26.0f);
        setX(Math.max(0.0f, (i - w) / 2.0f));
        setY(Math.max(0.0f, (i2 - h) / 2.0f));
    }
}
