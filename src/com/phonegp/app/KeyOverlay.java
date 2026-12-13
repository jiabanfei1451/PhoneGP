package com.phonegp.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.SparseArray;
import android.view.MotionEvent;
import android.view.View;
import com.phonegp.app.Keys;
import java.util.ArrayList;
import java.util.Iterator;

/* loaded from: classes.dex */
public class KeyOverlay extends View {
    private float alpha;
    private boolean editMode;
    private boolean enabled;
    private final Paint fill;
    private final SparseArray<Hold> holds;
    private final Paint knob;
    private Listener listener;
    private Keys.Profile profile;
    private final Paint ring;
    private float scale;
    private float sens;
    private final Paint stroke;
    private TouchClient tc;
    private final Paint text;
    private boolean vibrate;

    public interface Listener {
        void onEditRequest(Keys.Key key);

        void onLayoutChanged();
    }

    private static class Hold {
        float downX;
        float downY;
        boolean dragging;
        Keys.Key key;
        float lastX;
        float lastY;
        boolean longFired;
        boolean moved;
        int[] pressed;
        boolean[] pressedExt;
        float vx;
        float vy;

        private Hold() {
            this.pressed = new int[0];
            this.pressedExt = new boolean[0];
        }
    }

    public KeyOverlay(Context context) {
        super(context);
        this.enabled = true;
        this.fill = new Paint(1);
        this.stroke = new Paint(1);
        this.text = new Paint(1);
        this.ring = new Paint(1);
        this.knob = new Paint(1);
        this.holds = new SparseArray<>();
        this.scale = 1.0f;
        this.alpha = 0.75f;
        this.sens = 1.6f;
        this.vibrate = true;
        setWillNotDraw(false);
        this.fill.setStyle(Paint.Style.FILL);
        this.stroke.setStyle(Paint.Style.STROKE);
        this.stroke.setStrokeWidth(dp(1.5f));
        this.text.setTextAlign(Paint.Align.CENTER);
        this.ring.setStyle(Paint.Style.STROKE);
        this.ring.setStrokeWidth(dp(2.0f));
        this.ring.setPathEffect(new DashPathEffect(new float[]{dp(6.0f), dp(5.0f)}, 0.0f));
        this.knob.setStyle(Paint.Style.FILL);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setTouchClient(TouchClient touchClient) {
        this.tc = touchClient;
    }

    public void setProfile(Keys.Profile profile) {
        this.profile = profile;
        invalidate();
    }

    public Keys.Profile getProfile() {
        return this.profile;
    }

    public boolean isEditing() {
        return this.editMode;
    }

    public void setEditing(boolean z) {
        this.editMode = z;
        invalidate();
    }

    public void setEnabledKey(boolean z) {
        this.enabled = z;
        invalidate();
    }

    public boolean isEnabledKey() {
        return this.enabled;
    }

    public void refreshSettings(Context context) {
        this.scale = Keys.scale(context);
        this.alpha = Keys.alpha(context);
        this.sens = Keys.lookSens(context);
        this.vibrate = Keys.vibrate(context);
        invalidate();
    }

    private float dp(float f) {
        return f * getResources().getDisplayMetrics().density;
    }

    private float radiusOf(Keys.Key key) {
        return dp(key.size * this.scale) / 2.0f;
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        if (this.profile == null || !this.enabled) {
            return;
        }
        int width = getWidth();
        int height = getHeight();
        for (Keys.Layer layer : this.profile.layers) {
            if (layer.enabled) {
                Iterator<Keys.Key> it = layer.keys.iterator();
                while (it.hasNext()) {
                    drawKey(canvas, it.next(), width, height);
                }
            }
        }
    }

    private void drawKey(Canvas canvas, Keys.Key key, int i, int i2) {
        float f;
        float f2;
        float f3 = key.x * i;
        float f4 = key.y * i2;
        float radiusOf = radiusOf(key);
        boolean isPressed = isPressed(key);
        this.fill.setColor(withAlpha(isPressed ? -1974497793 : 1493172224, key.ka));
        canvas.drawCircle(f3, f4, radiusOf, this.fill);
        this.stroke.setColor(isPressed ? -1 : -1996488705);
        canvas.drawCircle(f3, f4, radiusOf, this.stroke);
        if (this.editMode) {
            this.ring.setColor(-11563521);
            canvas.drawCircle(f3, f4, dp(4.0f) + radiusOf, this.ring);
        }
        if (key.kind == 4 || key.kind == 5 || key.kind == 6) {
            Hold holdFor = holdFor(key);
            if (holdFor != null) {
                f2 = (holdFor.vx * radiusOf * 0.45f) + f3;
                f = (holdFor.vy * radiusOf * 0.45f) + f4;
            } else {
                f = f4;
                f2 = f3;
            }
            this.knob.setColor(1728053247);
            canvas.drawCircle(f2, f, 0.38f * radiusOf, this.knob);
            this.knob.setColor(-1711276033);
            canvas.drawCircle(f2, f, 0.12f * radiusOf, this.knob);
        }
        this.text.setColor(-218103809);
        boolean z = key.kind == 4 || key.kind == 5 || key.kind == 6;
        this.text.setTextSize(dp(Math.max(10.0f, key.size * this.scale * (z ? 0.2f : 0.3f))));
        canvas.drawText(key.label == null ? "" : key.label, f3, z ? (f4 - (radiusOf * 0.6f)) + (this.text.getTextSize() * 0.34f) : f4 + (this.text.getTextSize() * 0.34f), this.text);
    }

    private int withAlpha(int i, float f) {
        return (i & 16777215) | (((int) Math.min(255.0f, (Color.alpha(i) * this.alpha) * Math.max(0.15f, f))) << 24);
    }

    private boolean isPressed(Keys.Key key) {
        for (int i = 0; i < this.holds.size(); i++) {
            if (this.holds.valueAt(i).key == key) {
                return true;
            }
        }
        return false;
    }

    private Hold holdFor(Keys.Key key) {
        for (int i = 0; i < this.holds.size(); i++) {
            Hold valueAt = this.holds.valueAt(i);
            if (valueAt.key == key) {
                return valueAt;
            }
        }
        return null;
    }

    public boolean onTouch(MotionEvent motionEvent) {
        int i = 0;
        if (!this.enabled || this.profile == null) {
            return false;
        }
        switch (motionEvent.getActionMasked()) {
            case Keys.K_KEY /* 0 */:
            case Keys.K_DPAD /* 5 */:
                int actionIndex = motionEvent.getActionIndex();
                int pointerId = motionEvent.getPointerId(actionIndex);
                float x = motionEvent.getX(actionIndex);
                float y = motionEvent.getY(actionIndex);
                Keys.Key hit = hit(x, y);
                if (hit == null) {
                    return false;
                }
                Hold hold = new Hold();
                hold.key = hit;
                hold.lastX = x;
                hold.downX = x;
                hold.lastY = y;
                hold.downY = y;
                this.holds.put(pointerId, hold);
                if (this.editMode) {
                    scheduleLongPress(hold, pointerId);
                } else {
                    pressKey(hit, hold);
                    buzz();
                }
                invalidate();
                return true;
            case 1:
            case Keys.K_LOOK /* 6 */:
                int pointerId2 = motionEvent.getPointerId(motionEvent.getActionIndex());
                Hold hold2 = this.holds.get(pointerId2);
                if (hold2 == null) {
                    return this.holds.size() > 0;
                }
                this.holds.remove(pointerId2);
                releaseKey(hold2);
                if (this.editMode && hold2.dragging && this.listener != null) {
                    this.listener.onLayoutChanged();
                }
                invalidate();
                return true;
            case 2:
                if (this.holds.size() == 0) {
                    return false;
                }
                while (i < motionEvent.getPointerCount()) {
                    Hold hold3 = this.holds.get(motionEvent.getPointerId(i));
                    if (hold3 != null) {
                        float x2 = motionEvent.getX(i);
                        float y2 = motionEvent.getY(i);
                        float f = x2 - hold3.lastX;
                        float f2 = y2 - hold3.lastY;
                        hold3.lastX = x2;
                        hold3.lastY = y2;
                        if (Math.hypot(x2 - hold3.downX, y2 - hold3.downY) > dp(10.0f)) {
                            hold3.moved = true;
                        }
                        if (this.editMode) {
                            if (hold3.moved && !hold3.key.locked) {
                                hold3.dragging = true;
                                hold3.key.x = clamp01(hold3.key.x + (f / getWidth()));
                                hold3.key.y = clamp01(hold3.key.y + (f2 / getHeight()));
                            }
                        } else {
                            if (hold3.key.kind != 4 && hold3.key.kind != 5) {
                                if (hold3.key.kind == 6) {
                                    updateLook(hold3, x2, y2, f, f2);
                                }
                            }
                            updateStick(hold3, x2, y2);
                        }
                    }
                    i++;
                }
                invalidate();
                return true;
            case 3:
                break;
            case 4:
            default:
                return this.holds.size() > 0;
        }
        while (i < this.holds.size()) {
            releaseKey(this.holds.valueAt(i));
            i++;
        }
        this.holds.clear();
        invalidate();
        return true;
    }

    private void scheduleLongPress(final Hold hold, final int i) {
        hold.longFired = false;
        postDelayed(new Runnable() { // from class: com.phonegp.app.KeyOverlay.1
            @Override // java.lang.Runnable
            public void run() {
                if (KeyOverlay.this.holds.get(i) == hold && !hold.moved && !hold.longFired) {
                    hold.longFired = true;
                    if (KeyOverlay.this.listener != null) {
                        KeyOverlay.this.listener.onEditRequest(hold.key);
                    }
                }
            }
        }, 550L);
    }

    private float clamp01(float f) {
        float f2 = 0.0f;
        if (f >= 0.0f) {
            f2 = 1.0f;
            if (f <= 1.0f) {
                return f;
            }
        }
        return f2;
    }

    public Keys.Key hit(float f, float f2) {
        if (this.profile == null) {
            return null;
        }
        for (int size = this.profile.layers.size() - 1; size >= 0; size--) {
            Keys.Layer layer = this.profile.layers.get(size);
            if (layer.enabled) {
                for (int size2 = layer.keys.size() - 1; size2 >= 0; size2--) {
                    Keys.Key key = layer.keys.get(size2);
                    if (Math.hypot(f - (key.x * getWidth()), f2 - (key.y * getHeight())) <= radiusOf(key) * 1.15f) {
                        return key;
                    }
                }
            }
        }
        return null;
    }

    private void pressKey(Keys.Key key, Hold hold) {
        if (key.kind == 7) {
            switchLayer(key);
        }
        if (this.tc == null) {
            return;
        }
        switch (key.kind) {
            case Keys.K_KEY /* 0 */:
            case 1:
                int[] iArr = key.vks;
                int i = (key.ext ? 4 : 0) | 1;
                for (int i2 : iArr) {
                    this.tc.key(i2, i);
                }
                hold.pressed = (int[]) iArr.clone();
                break;
            case 2:
                this.tc.mbtn(key.mouseBtn, true);
                hold.pressed = new int[]{key.mouseBtn};
                hold.pressedExt = new boolean[]{true};
                break;
            case 3:
                this.tc.wheel(key.wheel);
                break;
            case 4:
            case Keys.K_DPAD /* 5 */:
                updateStick(hold, hold.downX, hold.downY);
                break;
        }
    }

    private void switchLayer(Keys.Key key) {
        if (this.profile == null || key.layers == null || key.layers.length == 0) {
            return;
        }
        ArrayList arrayList = new ArrayList();
        for (String str : key.layers) {
            Iterator<Keys.Layer> it = this.profile.layers.iterator();
            while (true) {
                if (it.hasNext()) {
                    Keys.Layer next = it.next();
                    if (next.id != null && next.id.equals(str)) {
                        arrayList.add(next);
                        break;
                    }
                }
            }
        }
        if (arrayList.isEmpty()) {
            return;
        }
        if (arrayList.size() == 1) {
            Keys.Layer layer = (Keys.Layer) arrayList.get(0);
            layer.enabled = !layer.enabled;
            if (layer.enabled) {
                this.profile.active = this.profile.layers.indexOf(layer);
            }
        } else {
            int size = key.cycle % arrayList.size();
            Iterator it2 = arrayList.iterator();
            while (it2.hasNext()) {
                ((Keys.Layer) it2.next()).enabled = false;
            }
            Keys.Layer layer2 = (Keys.Layer) arrayList.get(size);
            layer2.enabled = true;
            this.profile.active = this.profile.layers.indexOf(layer2);
            key.cycle = (size + 1) % arrayList.size();
        }
        invalidate();
        if (this.listener != null) {
            this.listener.onLayoutChanged();
        }
    }

    private void releaseKey(Hold hold) {
        if (this.tc == null || hold.pressed == null) {
            return;
        }
        Keys.Key key = hold.key;
        if (key.kind == 2) {
            this.tc.mbtn(key.mouseBtn, false);
        } else {
            int i = key.ext ? 4 : 0;
            int[] iArr = hold.pressed;
            for (int length = iArr.length - 1; length >= 0; length--) {
                this.tc.key(iArr[length], i);
            }
        }
        hold.pressed = new int[0];
        hold.vx = 0.0f;
        hold.vy = 0.0f;
    }

    private void updateStick(Hold hold, float f, float f2) {
        int[] iArr;
        float width = hold.key.x * getWidth();
        float height = hold.key.y * getHeight();
        float radiusOf = radiusOf(hold.key);
        float f3 = (f - width) / radiusOf;
        float f4 = (f2 - height) / radiusOf;
        float hypot = (float) Math.hypot(f3, f4);
        if (hypot > 1.0f) {
            f3 /= hypot;
            f4 /= hypot;
        }
        hold.vx = f3;
        hold.vy = f4;
        if (this.tc == null) {
            return;
        }
        boolean z = f4 < -0.35f;
        boolean z2 = f4 > 0.35f;
        boolean z3 = f3 < -0.35f;
        boolean z4 = f3 > 0.35f;
        if (hold.key.kind == 4) {
            iArr = new int[]{hold.key.vks.length > 0 ? hold.key.vks[0] : 87, hold.key.vks.length > 1 ? hold.key.vks[1] : 65, hold.key.vks.length > 2 ? hold.key.vks[2] : 83, hold.key.vks.length > 3 ? hold.key.vks[3] : 68};
        } else {
            iArr = new int[]{38, 37, 40, 39};
        }
        boolean[] zArr = {z, z3, z2, z4};
        boolean[] zArr2 = new boolean[iArr.length];
        for (int i : hold.pressed) {
            for (int i2 = 0; i2 < iArr.length; i2++) {
                if (i == iArr[i2]) {
                    zArr2[i2] = true;
                }
            }
        }
        int i3 = hold.key.kind == 5 ? 4 : 0;
        for (int i4 = 0; i4 < iArr.length; i4++) {
            if (zArr[i4] && !zArr2[i4]) {
                this.tc.key(iArr[i4], i3 | 1);
            }
            if (!zArr[i4] && zArr2[i4]) {
                this.tc.key(iArr[i4], i3);
            }
        }
        int i5 = 0;
        for (int i6 = 0; i6 < 4; i6++) {
            if (zArr[i6]) {
                i5++;
            }
        }
        int[] iArr2 = new int[i5];
        int i7 = 0;
        for (int i8 = 0; i8 < iArr.length; i8++) {
            if (zArr[i8]) {
                iArr2[i7] = iArr[i8];
                i7++;
            }
        }
        hold.pressed = iArr2;
    }

    private void updateLook(Hold hold, float f, float f2, float f3, float f4) {
        if (this.tc == null) {
            return;
        }
        float width = hold.key.x * getWidth();
        float height = hold.key.y * getHeight();
        float radiusOf = radiusOf(hold.key);
        float f5 = (f - width) / radiusOf;
        float f6 = (f2 - height) / radiusOf;
        float hypot = (float) Math.hypot(f5, f6);
        if (hypot > 1.0f) {
            f5 /= hypot;
            f6 /= hypot;
            hypot = 1.0f;
        }
        hold.vx = f5;
        hold.vy = f6;
        float f7 = this.sens * hypot * 7.0f;
        int round = Math.round(f3 * f7);
        int round2 = Math.round(f4 * f7);
        if (round != 0 || round2 != 0) {
            this.tc.mrel(round, round2);
        }
    }

    private void buzz() {
        if (this.vibrate) {
            try {
                Vibrator vibrator = (Vibrator) getContext().getSystemService("vibrator");
                if (vibrator != null && vibrator.hasVibrator()) {
                    vibrator.vibrate(VibrationEffect.createOneShot(18L, -1));
                }
            } catch (Throwable th) {
            }
        }
    }

    public void releaseAll() {
        for (int i = 0; i < this.holds.size(); i++) {
            releaseKey(this.holds.valueAt(i));
        }
        this.holds.clear();
        invalidate();
    }
}
