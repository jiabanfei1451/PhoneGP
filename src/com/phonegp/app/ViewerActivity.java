package com.phonegp.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Display;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import com.phonegp.app.KeyOverlay;
import com.phonegp.app.KeyPropsDialog;
import com.phonegp.app.KeyboardPanel;
import com.phonegp.app.Keys;
import com.phonegp.app.MousePadView;
import com.phonegp.app.ProfileEditorPanel;
import com.phonegp.app.ScrollPadView;
import com.phonegp.app.StreamClient;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/* loaded from: classes.dex */
public class ViewerActivity extends Activity implements StreamClient.Listener {
    private LinearLayout arrangeBar;
    private LinearLayout bottomBar;
    private ImageView btnBack;
    private ImageView btnClose;
    private ImageView btnKeyboard;
    private ImageView btnSound;
    private ImageView btnStats;
    private ImageView btnTouch;
    private TextView connectText;
    private boolean connected;
    private LinearLayout connecting;
    private AlertDialog dlg;
    private long downT;
    private float downX;
    private float downY;
    private ProfileEditorPanel editor;
    private View handle;
    private KeyboardPanel kb;
    private KeyOverlay keyOverlay;
    private LinearLayout keyboardPanel;
    private long mDownT;
    private float mDownX;
    private float mDownY;
    private float mLastX;
    private float mLastY;
    private boolean mMoved;
    private float mWheelAcc;
    private boolean mouseButtons;
    private MousePadView mousePad;
    private boolean moved;
    private PointerView pointer;
    private Keys.Profile profile;
    private ScrollPadView scrollPad;
    private TextView stats;
    private StatsClient statsClient;
    private StreamClient stream;
    private SurfaceView surface;
    private LinearLayout topBar;
    private TouchClient touch;
    private boolean uiGesture;
    private int mousePointerMode = 0;
    private int mouseMode = 0;
    private float viewZoom = 1.0f;
    private int baseW = 0;
    private int baseH = 0;
    private float pinchStartSpan = 0.0f;
    private boolean pinchLock = false;
    private boolean pointerNeedsSync = false;
    private float pinchStartZoom = 1.0f;
    private float pinchFocusX = 0.0f;
    private float pinchFocusY = 0.0f;
    private boolean pinching = false;
    private boolean keysHidden = false;
    private boolean overlayGesture = false;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean touchEnabled = true;
    private boolean audioOn = true;
    private boolean barsVisible = true;
    private String host = "127.0.0.1";
    private final int[] pendingFit = new int[2];
    private final ProfileEditorPanel.Host editorHost = new ProfileEditorPanel.Host() { // from class: com.phonegp.app.ViewerActivity.15
        @Override // com.phonegp.app.ProfileEditorPanel.Host
        public void onProfileChanged() {
            ViewerActivity.this.saveProfile();
        }

        @Override // com.phonegp.app.ProfileEditorPanel.Host
        public void toast(String str) {
            ViewerActivity.this.toast(str);
        }

        @Override // com.phonegp.app.ProfileEditorPanel.Host
        public void exitEditor() {
            ViewerActivity.this.closeEditor();
        }

        @Override // com.phonegp.app.ProfileEditorPanel.Host
        public void setKeysHidden(boolean z) {
            ViewerActivity.this.keysHidden = z;
            ViewerActivity.this.keyOverlay.setVisibility(z ? 4 : 0);
        }

        @Override // com.phonegp.app.ProfileEditorPanel.Host
        public boolean keysHidden() {
            return ViewerActivity.this.keysHidden;
        }
    };
    private int tickCount = 0;
    private int appliedSrcFps = -1;
    private final Runnable statsTick = new Runnable() { // from class: com.phonegp.app.ViewerActivity.20
        @Override // java.lang.Runnable
        public void run() {
            String str;
            String format;
            if (ViewerActivity.this.stream != null) {
                ViewerActivity.this.applyDisplayModeFor(ViewerActivity.this.stream.streamFps);
                int i = 0;
                try {
                    Display display = ViewerActivity.this.getDisplay();
                    if (display != null) {
                        i = Math.round(display.getRefreshRate());
                    }
                } catch (Throwable th) {
                }
                if (ViewerActivity.this.stream.e2eMs > 0) {
                    str = String.format(Locale.US, "延迟 %d ms（网 %d · 解 %d · RTT %d）", Integer.valueOf(ViewerActivity.this.stream.e2eMs), Integer.valueOf(ViewerActivity.this.stream.netMs), Integer.valueOf(ViewerActivity.this.stream.decMs), Integer.valueOf(ViewerActivity.this.stream.rttMs));
                } else {
                    str = "延迟 测量中…";
                }
                String format2 = String.format(Locale.US, "%s\n%d fps · %.1f Mbps  recv=%d dec=%d drop=%d", str, Integer.valueOf(ViewerActivity.this.stream.fps), Float.valueOf(ViewerActivity.this.stream.kbps / 1000.0f), Integer.valueOf(ViewerActivity.this.stream.received), Integer.valueOf(ViewerActivity.this.stream.decoded), Integer.valueOf(ViewerActivity.this.stream.dropped));
                if (ViewerActivity.this.audioOn) {
                    int i2 = AudioPlayer.CurrentRate;
                    String str2 = "aac".equals(AudioPlayer.Mode) ? "AAC" : "PCM";
                    StringBuilder append = new StringBuilder().append(format2);
                    if (i2 > 0) {
                        format = String.format(Locale.US, "\n音频 %s %d Hz · %d kbps（本机最高 %d Hz）", str2, Integer.valueOf(i2), Integer.valueOf(AudioPlayer.CurrentKbps), Integer.valueOf(AudioPlayer.MaxRate));
                    } else {
                        format = String.format(Locale.US, "\n音频 协商中…（本机最高 %d Hz）", Integer.valueOf(AudioPlayer.MaxRate));
                    }
                    format2 = append.append(format).toString();
                }
                if (ViewerActivity.this.stream.streamFps >= 75 && i > 0 && i < 75) {
                    format2 = format2 + "  ⚠屏幕" + i + "Hz·去设置开高刷";
                }
                ViewerActivity.this.stats.setText(format2);
                if (ViewerActivity.access$2908(ViewerActivity.this) % 3 == 0) {
                    Log.i("PGSTAT", format2);
                }
            }
            ViewerActivity.this.ui.postDelayed(this, 400L);
        }
    };
    private final Runnable hideBars = new Runnable() { // from class: com.phonegp.app.ViewerActivity.21
        @Override // java.lang.Runnable
        public void run() {
            if (ViewerActivity.this.connected) {
                ViewerActivity.this.hideBarsNow();
            }
        }
    };

    static /* synthetic */ int access$2908(ViewerActivity viewerActivity) {
        int i = viewerActivity.tickCount;
        viewerActivity.tickCount = i + 1;
        return i;
    }

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setContentView(R.layout.activity_viewer);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().addFlags(128);
        WindowInsetsController insetsController = getWindow().getInsetsController();
        if (insetsController != null) {
            insetsController.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
            insetsController.setSystemBarsBehavior(2);
        }
        this.surface = (SurfaceView) findViewById(R.id.surface);
        this.topBar = (LinearLayout) findViewById(R.id.topBar);
        this.bottomBar = (LinearLayout) findViewById(R.id.bottomBar);
        this.connecting = (LinearLayout) findViewById(R.id.connectingOverlay);
        this.handle = findViewById(R.id.handle);
        this.stats = (TextView) findViewById(R.id.stats);
        this.connectText = (TextView) findViewById(R.id.connectText);
        this.btnSound = (ImageView) findViewById(R.id.btnSound);
        this.btnTouch = (ImageView) findViewById(R.id.btnTouch);
        this.btnStats = (ImageView) findViewById(R.id.btnStats);
        this.btnClose = (ImageView) findViewById(R.id.btnClose);
        this.btnBack = (ImageView) findViewById(R.id.btnBack);
        this.btnKeyboard = (ImageView) findViewById(R.id.btnKeyboard);
        this.keyboardPanel = (LinearLayout) findViewById(R.id.keyboardPanel);
        final int paddingTop = this.topBar.getPaddingTop();
        this.topBar.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() { // from class: com.phonegp.app.ViewerActivity.1
            @Override // android.view.View.OnApplyWindowInsetsListener
            public WindowInsets onApplyWindowInsets(View view, WindowInsets windowInsets) {
                view.setPadding(view.getPaddingLeft(), paddingTop + windowInsets.getInsets(WindowInsets.Type.displayCutout() | WindowInsets.Type.statusBars()).top, view.getPaddingRight(), view.getPaddingBottom());
                return windowInsets;
            }
        });
        String stringExtra = getIntent().getStringExtra("host");
        if (stringExtra != null) {
            this.host = stringExtra;
        }
        int intExtra = getIntent().getIntExtra("port", 9000);
        this.touchEnabled = getIntent().getBooleanExtra("touch", true);
        this.mousePointerMode = Prefs.mousePointer(this);
        this.mouseMode = Prefs.mouseMode(this);
        this.mouseButtons = Prefs.mouseButtons(this);
        this.audioOn = getIntent().getBooleanExtra("audio", true);
        this.surface.getHolder().addCallback(new SurfaceHolder.Callback() { // from class: com.phonegp.app.ViewerActivity.2
            @Override // android.view.SurfaceHolder.Callback
            public void surfaceCreated(SurfaceHolder surfaceHolder) {
                Surface surface = surfaceHolder.getSurface();
                if (ViewerActivity.this.stream != null) {
                    ViewerActivity.this.stream.setSurface(surface);
                }
            }

            @Override // android.view.SurfaceHolder.Callback
            public void surfaceChanged(SurfaceHolder surfaceHolder, int i, int i2, int i3) {
                if (ViewerActivity.this.stream != null) {
                    ViewerActivity.this.stream.setSurface(surfaceHolder.getSurface());
                }
            }

            @Override // android.view.SurfaceHolder.Callback
            public void surfaceDestroyed(SurfaceHolder surfaceHolder) {
                if (ViewerActivity.this.stream != null) {
                    ViewerActivity.this.stream.setSurface(null);
                }
            }
        });
        this.stream = new StreamClient(this.host, intExtra, this);
        this.stream.setMuted(!this.audioOn);
        AudioPlayer.MaxRate = AudioPlayer.probeMaxRate(this);
        try {
            this.stream.setPanelHz(getDisplay() != null ? getDisplay().getRefreshRate() : getWindowManager().getDefaultDisplay().getRefreshRate());
        } catch (Throwable th) {
        }
        this.stream.start();
        this.statsClient = new StatsClient(this.host, this.stream);
        this.statsClient.start();
        if (this.touchEnabled) {
            this.touch = new TouchClient(this.host, 9002);
            this.touch.start();
        }
        this.btnSound.setSelected(this.audioOn);
        this.btnSound.setImageResource(this.audioOn ? R.drawable.ic_sound : R.drawable.ic_mute);
        this.btnTouch.setSelected(this.touchEnabled);
        this.btnStats.setSelected(Prefs.stats(this));
        this.btnBack.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ViewerActivity.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ViewerActivity.this.finish();
            }
        });
        this.btnClose.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ViewerActivity.4
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ViewerActivity.this.finish();
            }
        });
        this.btnSound.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ViewerActivity.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ViewerActivity.this.audioOn = !ViewerActivity.this.audioOn;
                ViewerActivity.this.stream.setMuted(!ViewerActivity.this.audioOn);
                ViewerActivity.this.btnSound.setSelected(ViewerActivity.this.audioOn);
                ViewerActivity.this.btnSound.setImageResource(ViewerActivity.this.audioOn ? R.drawable.ic_sound : R.drawable.ic_mute);
                ViewerActivity.this.showBars();
            }
        });
        this.btnTouch.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ViewerActivity.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ViewerActivity.this.showMouseDialog();
            }
        });
        this.btnStats.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ViewerActivity.7
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                boolean isShown = ViewerActivity.this.stats.isShown();
                boolean z = !isShown;
                ViewerActivity.this.stats.setVisibility(!isShown ? 0 : 4);
                Prefs.stats(ViewerActivity.this, z);
                ViewerActivity.this.btnStats.setSelected(z);
                ViewerActivity.this.showBars();
            }
        });
        this.profile = Keys.current(this);
        this.keyOverlay = new KeyOverlay(this);
        this.keyOverlay.setProfile(this.profile);
        this.keyOverlay.setTouchClient(this.touch);
        this.keyOverlay.setEnabledKey(Keys.enabled(this));
        this.keyOverlay.refreshSettings(this);
        this.keyOverlay.setVisibility(Keys.enabled(this) ? 0 : 4);
        this.keyOverlay.setListener(new KeyOverlay.Listener() { // from class: com.phonegp.app.ViewerActivity.8
            @Override // com.phonegp.app.KeyOverlay.Listener
            public void onEditRequest(Keys.Key key) {
                ViewerActivity.this.showKeyProps(key);
            }

            @Override // com.phonegp.app.KeyOverlay.Listener
            public void onLayoutChanged() {
                ViewerActivity.this.saveProfile();
            }
        });
        FrameLayout frameLayout = (FrameLayout) findViewById(R.id.root);
        frameLayout.addView(this.keyOverlay, 1, new FrameLayout.LayoutParams(-1, -1));
        this.pointer = new PointerView(this);
        int dp = dp(26.0f);
        frameLayout.addView(this.pointer, 2, new FrameLayout.LayoutParams(dp, dp));
        this.pointer.post(new Runnable() { // 必须等布局完成：竖屏 metrics 不能用来摆横屏指针
            @Override // java.lang.Runnable
            public void run() {
                ViewerActivity.this.centerPointer(false);
            }
        });
        applyPointerVisible();
        this.mousePad = new MousePadView(this);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-2, -2);
        layoutParams.gravity = 81;
        layoutParams.bottomMargin = dp(150.0f);
        frameLayout.addView(this.mousePad, 3, layoutParams);
        this.mousePad.setListener(new MousePadView.Listener() { // from class: com.phonegp.app.ViewerActivity.9
            @Override // com.phonegp.app.MousePadView.Listener
            public void onButton(int i, boolean z) {
                if (ViewerActivity.this.touch != null) {
                    ViewerActivity.this.touch.mbtn(i, z);
                }
            }
        });
        this.scrollPad = new ScrollPadView(this);
        FrameLayout.LayoutParams layoutParams2 = new FrameLayout.LayoutParams(dp(120.0f), dp(244.0f));
        layoutParams2.gravity = 21;
        layoutParams2.rightMargin = dp(6.0f);
        frameLayout.addView(this.scrollPad, 4, layoutParams2);
        this.scrollPad.setListener(new ScrollPadView.Listener() { // from class: com.phonegp.app.ViewerActivity.10
            @Override // com.phonegp.app.ScrollPadView.Listener
            public void onWheel(int i) {
                if (ViewerActivity.this.touch != null) {
                    ViewerActivity.this.touch.wheel(i);
                }
            }

            @Override // com.phonegp.app.ScrollPadView.Listener
            public void onMiddle(boolean z) {
                if (ViewerActivity.this.touch != null) {
                    ViewerActivity.this.touch.mbtn(2, z);
                }
            }
        });
        applyPointerVisible();
        this.kb = new KeyboardPanel(this, this.keyboardPanel, this.touch, new KeyboardPanel.Host() { // from class: com.phonegp.app.ViewerActivity.11
            @Override // com.phonegp.app.KeyboardPanel.Host
            public void toast(String str) {
                ViewerActivity.this.toast(str);
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public void onPanelVisibilityChanged(boolean z) {
                if (z) {
                    ViewerActivity.this.hideBarsNow();
                } else {
                    ViewerActivity.this.showBars();
                }
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public boolean keysEnabled() {
                return Keys.enabled(ViewerActivity.this);
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public void setKeysEnabled(boolean z) {
                Keys.enabled(ViewerActivity.this, z);
                ViewerActivity.this.keyOverlay.setEnabledKey(z);
                ViewerActivity.this.keyOverlay.setVisibility((!z || ViewerActivity.this.keysHidden) ? 4 : 0);
                if (z) {
                    ViewerActivity.this.ensureTouch();
                }
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public List<String> keyProfiles() {
                ArrayList arrayList = new ArrayList();
                Iterator<Keys.Profile> it = Keys.profiles(ViewerActivity.this).iterator();
                while (it.hasNext()) {
                    arrayList.add(it.next().name);
                }
                return arrayList;
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public String activeProfileName() {
                return ViewerActivity.this.profile.name;
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public void activateProfile(String str) {
                for (Keys.Profile profile : Keys.profiles(ViewerActivity.this)) {
                    if (profile.name.equals(str)) {
                        ViewerActivity.this.profile = profile;
                        Keys.activeName(ViewerActivity.this, str);
                        ViewerActivity.this.keyOverlay.setProfile(profile);
                        return;
                    }
                }
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public void createProfile(String str) {
                List<Keys.Profile> profiles = Keys.profiles(ViewerActivity.this);
                Keys.Profile profile = new Keys.Profile();
                profile.name = str;
                profiles.add(profile);
                Keys.save(ViewerActivity.this, profiles);
                activateProfile(str);
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public void openKeyEditor() {
                ViewerActivity.this.openEditor(0);
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public void openLayerEditor() {
                ViewerActivity.this.openEditor(3);
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public String layerName() {
                return ViewerActivity.this.profile.layer().name;
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public int layerCount() {
                return ViewerActivity.this.profile.layers.size();
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public boolean layerEnabled() {
                return ViewerActivity.this.profile.layer().enabled;
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public void setLayerEnabled(boolean z) {
                ViewerActivity.this.profile.layer().enabled = z;
                ViewerActivity.this.keyOverlay.setProfile(ViewerActivity.this.profile);
                ViewerActivity.this.keyOverlay.invalidate();
                ViewerActivity.this.saveProfile();
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public void openArrange() {
                ViewerActivity.this.enterArrange();
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public float kbScale() {
                return Keys.scale(ViewerActivity.this);
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public void kbScale(float f) {
                Keys.scale(ViewerActivity.this, f);
                ViewerActivity.this.keyOverlay.refreshSettings(ViewerActivity.this);
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public float kbAlpha() {
                return Keys.alpha(ViewerActivity.this);
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public void kbAlpha(float f) {
                Keys.alpha(ViewerActivity.this, f);
                ViewerActivity.this.keyOverlay.refreshSettings(ViewerActivity.this);
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public float kbSens() {
                return Keys.lookSens(ViewerActivity.this);
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public void kbSens(float f) {
                Keys.lookSens(ViewerActivity.this, f);
                ViewerActivity.this.keyOverlay.refreshSettings(ViewerActivity.this);
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public boolean kbVibrate() {
                return Keys.vibrate(ViewerActivity.this);
            }

            @Override // com.phonegp.app.KeyboardPanel.Host
            public void kbVibrate(boolean z) {
                Keys.vibrate(ViewerActivity.this, z);
                ViewerActivity.this.keyOverlay.refreshSettings(ViewerActivity.this);
            }
        });
        this.btnKeyboard.setSelected(false);
        this.btnKeyboard.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ViewerActivity.12
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (ViewerActivity.this.kb == null) {
                    return;
                }
                if (ViewerActivity.this.kb.isShown()) {
                    ViewerActivity.this.kb.hide();
                    ViewerActivity.this.btnKeyboard.setSelected(false);
                } else {
                    ViewerActivity.this.ensureTouch();
                    ViewerActivity.this.kb.show();
                    ViewerActivity.this.btnKeyboard.setSelected(true);
                }
            }
        });
        if (!Prefs.stats(this)) {
            this.stats.setVisibility(4);
        }
        this.handle.setOnTouchListener(new View.OnTouchListener() { // from class: com.phonegp.app.ViewerActivity.13
            boolean drag;
            float ox;
            float oy;
            float sx;
            float sy;

            @Override // android.view.View.OnTouchListener
            public boolean onTouch(View view, MotionEvent motionEvent) {
                switch (motionEvent.getActionMasked()) {
                    case Keys.K_KEY /* 0 */:
                        this.sx = motionEvent.getRawX();
                        this.sy = motionEvent.getRawY();
                        this.ox = view.getX();
                        this.oy = view.getY();
                        this.drag = false;
                        break;
                    case 1:
                        if (!this.drag) {
                            ViewerActivity.this.toggleBars();
                            break;
                        }
                        break;
                    case 2:
                        float rawX = motionEvent.getRawX() - this.sx;
                        float rawY = motionEvent.getRawY() - this.sy;
                        if (!this.drag && Math.hypot(rawX, rawY) > ViewerActivity.this.dp(6.0f)) {
                            this.drag = true;
                        }
                        if (this.drag) {
                            View view2 = (View) view.getParent();
                            float max = Math.max(0.0f, Math.min(this.ox + rawX, view2.getWidth() - view.getWidth()));
                            float max2 = Math.max(0.0f, Math.min(this.oy + rawY, view2.getHeight() - view.getHeight()));
                            view.setX(max);
                            view.setY(max2);
                            break;
                        }
                        break;
                }
                return true;
            }
        });
        this.ui.postDelayed(this.statsTick, 400L);
        showBars();
        final float zoomInit = getIntent().getFloatExtra("zoom", 0.0f);
        if (zoomInit > 0.0f) {
            this.surface.post(new Runnable() { // 调试用：--ef zoom 2.0 直接看放大效果
                @Override // java.lang.Runnable
                public void run() {
                    View parent = (View) ViewerActivity.this.surface.getParent();
                    ViewerActivity.this.applyZoomAt(parent.getWidth() / 2.0f, parent.getHeight() / 2.0f,
                            Math.max(1.0f, Math.min(3.0f, zoomInit)));
                }
            });
        }
        if (getIntent().getBooleanExtra("kb", false)) {
            ensureTouch();
            this.kb.show();
            this.btnKeyboard.setSelected(true);
        }
        if (getIntent().getBooleanExtra("edit", false)) {
            openEditor();
        }
        this.ui.postDelayed(new Runnable() { // from class: com.phonegp.app.ViewerActivity.14
            @Override // java.lang.Runnable
            public void run() {
                if (!ViewerActivity.this.connected) {
                    ViewerActivity.this.connectText.setText("还没连上电脑\n\n1. 电脑运行 PhoneGP.exe\n2. 数据线插好并允许 USB 调试\n3. 若刚切过设备，点一下「开始投屏」重试");
                }
            }
        }, 7000L);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void saveProfile() {
        Keys.saveCurrent(this, this.profile);
        this.keyOverlay.setProfile(this.profile);
    }

    private void openEditor() {
        openEditor(0);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openEditor(int i) {
        Keys.enabled(this, true);
        ensureTouch();
        if (this.editor == null) {
            this.editor = new ProfileEditorPanel(this, this.profile, this.editorHost);
            ((FrameLayout) findViewById(R.id.root)).addView(this.editor, new FrameLayout.LayoutParams(-1, -1));
        }
        this.editor.setVisibility(0);
        this.editor.select(i);
        if (this.arrangeBar != null) {
            this.arrangeBar.setVisibility(8);
        }
        this.keyOverlay.setEnabledKey(true);
        this.keyOverlay.setEditing(true);
        this.keyOverlay.setVisibility(0);
        if (this.kb != null && this.kb.isShown()) {
            this.kb.hide();
            this.btnKeyboard.setSelected(false);
        }
        hideBarsNow();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void closeEditor() {
        if (this.editor != null) {
            this.editor.setVisibility(8);
        }
        saveProfile();
        enterArrange();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void enterArrange() {
        if (this.kb != null && this.kb.isShown()) {
            this.kb.hide();
            this.btnKeyboard.setSelected(false);
        }
        Keys.enabled(this, true);
        ensureTouch();
        this.keyOverlay.setEnabledKey(true);
        this.keyOverlay.setEditing(true);
        this.keyOverlay.setVisibility(0);
        hideBarsNow();
        buildArrangeBar();
        this.arrangeBar.setVisibility(0);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void exitArrange() {
        this.keyOverlay.setEditing(false);
        if (this.arrangeBar != null) {
            this.arrangeBar.setVisibility(8);
        }
        saveProfile();
        showBars();
        toast("布局已保存");
    }

    private void buildArrangeBar() {
        if (this.arrangeBar != null) {
            return;
        }
        this.arrangeBar = new LinearLayout(this);
        this.arrangeBar.setOrientation(0);
        this.arrangeBar.setGravity(16);
        this.arrangeBar.setBackgroundResource(R.drawable.bg_card);
        this.arrangeBar.setPadding(dp(10.0f), dp(4.0f), dp(4.0f), dp(4.0f));
        TextView textView = new TextView(this);
        textView.setText("拖动移动 · 长按改大小/透明度");
        textView.setTextSize(12.0f);
        textView.setTextColor(-6641992);
        this.arrangeBar.addView(textView, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView textView2 = new TextView(this);
        textView2.setText("完成");
        textView2.setTextSize(14.0f);
        textView2.setTextColor(-1);
        textView2.setGravity(17);
        textView2.setPadding(dp(16.0f), dp(7.0f), dp(16.0f), dp(7.0f));
        textView2.setBackgroundResource(R.drawable.bg_primary);
        textView2.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ViewerActivity.16
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ViewerActivity.this.exitArrange();
            }
        });
        this.arrangeBar.addView(textView2, new LinearLayout.LayoutParams(-2, -2));
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(dp(520.0f), -2, 49);
        layoutParams.topMargin = dp(12.0f);
        ((FrameLayout) findViewById(R.id.root)).addView(this.arrangeBar, layoutParams);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showKeyProps(Keys.Key key) {
        KeyPropsDialog.show(this, key, new KeyPropsDialog.Host() { // from class: com.phonegp.app.ViewerActivity.17
            @Override // com.phonegp.app.KeyPropsDialog.Host
            public void onKeyChanged() {
                ViewerActivity.this.keyOverlay.invalidate();
                ViewerActivity.this.saveProfile();
            }

            @Override // com.phonegp.app.KeyPropsDialog.Host
            public void onKeyDeleted(Keys.Key key2) {
                Iterator<Keys.Layer> it = ViewerActivity.this.profile.layers.iterator();
                while (it.hasNext() && !it.next().keys.remove(key2)) {
                }
                ViewerActivity.this.keyOverlay.invalidate();
                ViewerActivity.this.saveProfile();
                ViewerActivity.this.toast("已删除：" + key2.label);
            }
        });
    }

    @Override // com.phonegp.app.StreamClient.Listener
    public void onStatus(final String str) {
        runOnUiThread(new Runnable() { // from class: com.phonegp.app.ViewerActivity.18
            @Override // java.lang.Runnable
            public void run() {
                if (!ViewerActivity.this.connected) {
                    ViewerActivity.this.connectText.setText(str);
                }
            }
        });
    }

    @Override // com.phonegp.app.StreamClient.Listener
    public void onVideoSize(final int i, final int i2) {
        runOnUiThread(new Runnable() { // from class: com.phonegp.app.ViewerActivity.19
            @Override // java.lang.Runnable
            public void run() {
                ViewerActivity.this.connected = true;
                ViewerActivity.this.connecting.setVisibility(8);
                ViewerActivity.this.fitSurface(i, i2);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void fitSurface(int i, int i2) {
        View view = (View) this.surface.getParent();
        int width = view.getWidth();
        int height = view.getHeight();
        if (width == 0 || height == 0) {
            this.pendingFit[0] = i;
            this.pendingFit[1] = i2;
            return;
        }
        float f = i;
        float f2 = i2;
        float min = Math.min(width / f, height / f2);
        this.baseW = Math.round(f * min);
        this.baseH = Math.round(f2 * min);
        this.viewZoom = 1.0f;
        FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) this.surface.getLayoutParams();
        layoutParams.width = this.baseW;
        layoutParams.height = this.baseH;
        layoutParams.gravity = 17;
        this.surface.setLayoutParams(layoutParams);
        this.surface.setTranslationX(0.0f);
        this.surface.setTranslationY(0.0f);
    }

    @Override // android.app.Activity, android.view.Window.Callback
    public void onWindowFocusChanged(boolean z) {
        super.onWindowFocusChanged(z);
        if (!z || this.pendingFit[0] <= 0) {
            return;
        }
        fitSurface(this.pendingFit[0], this.pendingFit[1]);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void applyDisplayModeFor(int i) {
        if (i <= 0 || i == this.appliedSrcFps) {
            return;
        }
        this.appliedSrcFps = i;
        try {
            Display display = getDisplay();
            if (display == null) {
                return;
            }
            display.getMode();
            Display.Mode[] supportedModes = display.getSupportedModes();
            if (supportedModes != null && supportedModes.length != 0) {
                float f = i >= 75 ? 90.0f : 60.0f;
                Display.Mode mode = null;
                float f2 = Float.MAX_VALUE;
                for (Display.Mode mode2 : supportedModes) {
                    float abs = Math.abs(mode2.getRefreshRate() - f);
                    if (abs < f2 - 0.01f) {
                        mode = mode2;
                        f2 = abs;
                    }
                }
                if (mode == null) {
                    return;
                }
                float refreshRate = display.getRefreshRate();
                if (Math.abs(refreshRate - mode.getRefreshRate()) < 1.0f) {
                    return;
                }
                WindowManager.LayoutParams attributes = getWindow().getAttributes();
                attributes.preferredDisplayModeId = mode.getModeId();
                try {
                    attributes.preferredRefreshRate = mode.getRefreshRate();
                } catch (Throwable th) {
                }
                try {
                    getWindow().setAttributes(attributes);
                } catch (Throwable th2) {
                    Log.w("PhoneGP", "setAttributes failed: " + th2);
                }
                Log.i("PhoneGP", "display mode request -> " + mode.getRefreshRate() + "Hz (src " + i + ", actual " + refreshRate + ")");
            }
        } catch (Throwable th3) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showBars() {
        this.barsVisible = true;
        fade(this.topBar, 1.0f);
        fade(this.bottomBar, 1.0f);
        if (this.handle != null) {
            this.handle.setVisibility(0);
            this.handle.animate().alpha(0.85f).setDuration(180L).start();
        }
        this.ui.removeCallbacks(this.hideBars);
        this.ui.postDelayed(this.hideBars, 3200L);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void hideBarsNow() {
        this.barsVisible = false;
        fade(this.topBar, 0.0f);
        fade(this.bottomBar, 0.0f);
        if (this.handle != null) {
            this.handle.animate().alpha(0.5f).setDuration(180L).start();
        }
    }

    private void fade(final View view, float f) {
        view.animate().alpha(f).setDuration(180L).start();
        view.setClickable(f > 0.5f);
        if (f >= 0.5f) {
            view.setVisibility(0);
        } else {
            view.postDelayed(new Runnable() { // from class: com.phonegp.app.ViewerActivity.22
                @Override // java.lang.Runnable
                public void run() {
                    if (ViewerActivity.this.barsVisible) {
                        return;
                    }
                    view.setVisibility(4);
                }
            }, 190L);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void toggleBars() {
        if (!this.barsVisible) {
            showBars();
        } else {
            hideBarsNow();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public TouchClient ensureTouch() {
        if (this.touch == null) {
            this.touch = new TouchClient(this.host, 9002);
            this.touch.start();
        }
        if (this.kb != null) {
            this.kb.setTouchClient(this.touch);
        }
        if (this.keyOverlay != null) {
            this.keyOverlay.setTouchClient(this.touch);
        }
        return this.touch;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void toast(String str) {
        Toast.makeText(this, str, 0).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showMouseDialog() {
        boolean z;
        boolean z2;
        LinearLayout linearLayout = new LinearLayout(this);
        boolean z3 = true;
        linearLayout.setOrientation(1);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(-14933975);
        gradientDrawable.setCornerRadius(dp(16.0f));
        linearLayout.setBackground(gradientDrawable);
        linearLayout.setPadding(dp(16.0f), dp(14.0f), dp(16.0f), dp(14.0f));
        TextView textView = new TextView(this);
        textView.setText("鼠标指针");
        textView.setTextColor(-1);
        textView.setTextSize(17.0f);
        textView.setTypeface(null, 1);
        linearLayout.addView(textView);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.setPadding(0, dp(10.0f), 0, dp(2.0f));
        TextView textView2 = new TextView(this);
        textView2.setText("启用触控");
        textView2.setTextColor(-2761496);
        textView2.setTextSize(14.0f);
        linearLayout2.addView(textView2, new LinearLayout.LayoutParams(0, -2, 1.0f));
        Switch r9 = new Switch(this);
        r9.setChecked(this.touchEnabled);
        r9.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.phonegp.app.ViewerActivity.23
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z4) {
                ViewerActivity.this.setTouchEnabled(z4);
            }
        });
        linearLayout2.addView(r9);
        linearLayout.addView(linearLayout2);
        linearLayout.addView(section("指针显示"));
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(0);
        if (this.mousePointerMode == 0) {
            z = true;
        } else {
            z = false;
        }
        linearLayout3.addView(mchip("被控端指针", z, new Runnable() { // from class: com.phonegp.app.ViewerActivity.24
            @Override // java.lang.Runnable
            public void run() {
                ViewerActivity.this.mousePointerMode = 0;
                Prefs.mousePointer(ViewerActivity.this, 0);
                ViewerActivity.this.applyPointerVisible();
            }
        }), lp(0, -2, 1.0f));
        if (this.mousePointerMode == 1) {
            z2 = true;
        } else {
            z2 = false;
        }
        linearLayout3.addView(mchip("主控端指针", z2, new Runnable() { // from class: com.phonegp.app.ViewerActivity.25
            @Override // java.lang.Runnable
            public void run() {
                ViewerActivity.this.mousePointerMode = 1;
                Prefs.mousePointer(ViewerActivity.this, 1);
                ViewerActivity.this.applyPointerVisible();
                if (ViewerActivity.this.mouseMode == 1) {
                    ViewerActivity.this.centerPointer(true);
                }
            }
        }), lp(0, -2, 1.0f));
        linearLayout.addView(linearLayout3);
        linearLayout.addView(section("操作方式"));
        LinearLayout linearLayout4 = new LinearLayout(this);
        linearLayout4.setOrientation(0);
        String[] strArr = {"平板触控", "相对移动", "指针触控"};
        int i = 0;
        while (i < 3) {
            final int idx = i;
            linearLayout4.addView(mchip(strArr[i], this.mouseMode == i ? z3 : false, new Runnable() { // from class: com.phonegp.app.ViewerActivity.26
                @Override // java.lang.Runnable
                public void run() {
                    ViewerActivity.this.mouseMode = idx;
                    Prefs.mouseMode(ViewerActivity.this, idx);
                    if (idx != 1) {
                        ViewerActivity.this.resetZoom();
                    }
                    ViewerActivity.this.applyPointerVisible();
                    if (idx == 1) {
                        ViewerActivity.this.centerPointer(true);
                    }
                }
            }), lp(0, -2, 1.0f));
            i++;
            z3 = true;
        }
        linearLayout.addView(linearLayout4);
        if (this.mouseMode != 0) {
            LinearLayout linearLayout5 = new LinearLayout(this);
            linearLayout5.setOrientation(0);
            linearLayout5.setGravity(16);
            linearLayout5.setPadding(0, dp(10.0f), 0, 0);
            TextView textView3 = new TextView(this);
            textView3.setText("鼠标按键");
            textView3.setTextColor(-2761496);
            textView3.setTextSize(14.0f);
            linearLayout5.addView(textView3, new LinearLayout.LayoutParams(0, -2, 1.0f));
            Switch r3 = new Switch(this);
            r3.setChecked(this.mouseButtons);
            r3.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.phonegp.app.ViewerActivity.27
                @Override // android.widget.CompoundButton.OnCheckedChangeListener
                public void onCheckedChanged(CompoundButton compoundButton, boolean z4) {
                    ViewerActivity.this.mouseButtons = z4;
                    Prefs.mouseButtons(ViewerActivity.this, z4);
                    ViewerActivity.this.applyPointerVisible();
                }
            });
            linearLayout5.addView(r3);
            linearLayout.addView(linearLayout5);
        }
        TextView textView4 = new TextView(this);
        textView4.setText("平板触控：手指位置＝电脑触摸位置\n相对移动：拖动移光标，轻点左键，双指上下滚轮\n指针触控：指针瞬移到手指位置，轻点左键（老式触摸屏）");
        textView4.setTextColor(-7628886);
        textView4.setTextSize(11.0f);
        textView4.setLineSpacing(dp(3.0f), 1.0f);
        textView4.setPadding(0, dp(8.0f), 0, dp(4.0f));
        linearLayout.addView(textView4);
        TextView textView5 = new TextView(this);
        textView5.setText("关闭");
        textView5.setTextColor(-1);
        textView5.setTextSize(14.0f);
        textView5.setGravity(17);
        textView5.setBackgroundResource(R.drawable.bg_primary);
        textView5.setPadding(0, dp(9.0f), 0, dp(9.0f));
        textView5.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ViewerActivity.28
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (ViewerActivity.this.dlg != null) {
                    ViewerActivity.this.dlg.dismiss();
                }
            }
        });
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = dp(8.0f);
        linearLayout.addView(textView5, layoutParams);
        this.dlg = new AlertDialog.Builder(this).setView(linearLayout).create();
        this.dlg.getWindow().setBackgroundDrawable(new ColorDrawable(0));
        this.dlg.getWindow().setGravity(17);
        this.dlg.show();
        this.dlg.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.62f), -2);
    }

    private TextView mchip(String str, boolean z, final Runnable runnable) {
        TextView textView = new TextView(this);
        textView.setText(str);
        textView.setTextSize(13.0f);
        textView.setGravity(17);
        textView.setPadding(dp(6.0f), dp(8.0f), dp(6.0f), dp(8.0f));
        textView.setTextColor(z ? -1 : -2761496);
        textView.setBackgroundResource(z ? R.drawable.bg_primary : R.drawable.bg_chip);
        textView.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ViewerActivity.29
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                runnable.run();
                if (ViewerActivity.this.dlg != null) {
                    ViewerActivity.this.dlg.dismiss();
                }
                ViewerActivity.this.showMouseDialog();
            }
        });
        return textView;
    }

    private TextView section(String str) {
        TextView textView = new TextView(this);
        textView.setText(str);
        textView.setTextColor(-7628886);
        textView.setTextSize(12.0f);
        textView.setPadding(0, dp(10.0f), 0, dp(4.0f));
        return textView;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void setTouchEnabled(boolean z) {
        this.touchEnabled = z;
        this.btnTouch.setSelected(z);
        Prefs.touch(this, z);
        if (z) {
            if (this.touch == null) {
                this.touch = new TouchClient(this.host, 9002);
                this.touch.start();
            }
            if (this.kb != null) {
                this.kb.setTouchClient(this.touch);
            }
            if (this.keyOverlay != null) {
                this.keyOverlay.setTouchClient(this.touch);
            }
        } else {
            releaseAll();
            if (this.touch != null) {
                this.touch.stop();
                this.touch = null;
            }
            if (this.kb != null) {
                this.kb.setTouchClient(null);
            }
            if (this.keyOverlay != null) {
                this.keyOverlay.setTouchClient(null);
            }
        }
        applyPointerVisible();
    }

    private void releaseAll() {
        if (this.touch != null) {
            for (int i = 0; i < 16; i++) {
                this.touch.send(3, i, 0.0f, 0.0f);
            }
        }
        if (this.keyOverlay != null) {
            this.keyOverlay.releaseAll();
        }
    }

    private boolean inView(View view, float f, float f2) {
        if (view == null || view.getVisibility() != 0) {
            return false;
        }
        int[] iArr = new int[2];
        view.getLocationOnScreen(iArr);
        return f >= ((float) iArr[0]) && f <= ((float) (iArr[0] + view.getWidth())) && f2 >= ((float) iArr[1]) && f2 <= ((float) (iArr[1] + view.getHeight()));
    }

    @Override // android.app.Activity, android.view.Window.Callback
    public boolean dispatchTouchEvent(MotionEvent motionEvent) {
        int actionMasked = motionEvent.getActionMasked();
        float rawX = motionEvent.getRawX();
        float rawY = motionEvent.getRawY();
        if (actionMasked == 0) {
            this.downX = rawX;
            this.downY = rawY;
            this.downT = motionEvent.getEventTime();
            this.moved = false;
        }
        if (this.editor != null && this.editor.getVisibility() == 0) {
            return super.dispatchTouchEvent(motionEvent);
        }
        if (this.uiGesture) {
            if (actionMasked == 1 || actionMasked == 3) {
                this.uiGesture = false;
            }
            return super.dispatchTouchEvent(motionEvent);
        }
        if (inView(this.handle, rawX, rawY) || inView(this.bottomBar, rawX, rawY) || inView(this.topBar, rawX, rawY) || inView(this.keyboardPanel, rawX, rawY) || inView(this.arrangeBar, rawX, rawY) || inView(this.mousePad, rawX, rawY) || inView(this.scrollPad, rawX, rawY)) {
            if (actionMasked == 0) {
                this.uiGesture = true;
            }
            return super.dispatchTouchEvent(motionEvent);
        }
        if (this.barsVisible) {
            if (actionMasked == 0) {
                hideBarsNow();
            }
            return true;
        }
        if (this.keyOverlay != null && this.keyOverlay.getVisibility() == 0 && this.keyOverlay.isEnabledKey()) {
            if (this.keyOverlay.onTouch(motionEvent)) {
                if (!this.overlayGesture && actionMasked != 0) {
                    forwardCancel(motionEvent);
                }
                this.overlayGesture = true;
                if (actionMasked == 1 || actionMasked == 3) {
                    this.overlayGesture = false;
                }
                return true;
            }
            if (this.overlayGesture) {
                if (actionMasked == 1 || actionMasked == 3) {
                    this.overlayGesture = false;
                }
                return true;
            }
        }
        if (!this.touchEnabled) {
            return super.dispatchTouchEvent(motionEvent);
        }
        if (this.mouseMode == 0) {
            forward(motionEvent);
        } else {
            handleMouseGesture(motionEvent);
        }
        return true;
    }

    private void handleMouseGesture(MotionEvent motionEvent) {
        if (this.touch == null) {
        }
        switch (motionEvent.getActionMasked()) {
            case Keys.K_KEY /* 0 */:
                float x = motionEvent.getX();
                this.mLastX = x;
                this.mDownX = x;
                float y = motionEvent.getY();
                this.mLastY = y;
                this.mDownY = y;
                this.mDownT = motionEvent.getEventTime();
                this.mMoved = false;
                this.mWheelAcc = 0.0f;
                this.pinchLock = false;
                if (this.pointerNeedsSync && this.mouseMode == 1 && this.mousePointerMode == 1) {
                    this.pointerNeedsSync = false;
                    centerPointer(true);
                }
                if (this.mouseMode == 2) {
                    sendAbs(motionEvent.getX(), motionEvent.getY());
                    placePointer(motionEvent.getX(), motionEvent.getY());
                    break;
                }
                break;
            case 1:
                this.pinchLock = false;
                if (this.mouseMode == 2) {
                    sendAbs(motionEvent.getX(), motionEvent.getY());
                    placePointer(motionEvent.getX(), motionEvent.getY());
                }
                if (!this.mMoved && motionEvent.getEventTime() - this.mDownT < 320) {
                    this.touch.mbtn(0, true);
                    this.touch.mbtn(0, false);
                    break;
                }
                break;
            case 2:
                if (motionEvent.getPointerCount() >= 2 && this.mouseMode == 1) {
                    float span = pinchSpan(motionEvent);
                    if (!this.pinching && this.pinchStartSpan > 1.0f
                            && Math.abs(span - this.pinchStartSpan) > dp(14.0f)) {
                        this.pinching = true;
                    }
                    if (this.pinching && this.pinchStartSpan > 1.0f) {
                        float nz = this.pinchStartZoom * (span / this.pinchStartSpan);
                        nz = Math.max(1.0f, Math.min(3.0f, nz));
                        applyZoomAt(this.pinchFocusX, this.pinchFocusY, nz);
                        this.mMoved = true;
                        break;
                    }
                    float mx = (motionEvent.getX(0) + motionEvent.getX(1)) / 2.0f;
                    float my = (motionEvent.getY(0) + motionEvent.getY(1)) / 2.0f;
                    if (this.viewZoom > 1.01f) {
                        // 放大后双指拖动 = 平移画面，不再发滚轮
                        panBy(mx - this.mLastX, my - this.mLastY);
                        this.mLastX = mx;
                        this.mLastY = my;
                        this.mMoved = true;
                        break;
                    }
                    float f = my - this.mLastY;
                    this.mLastY = my;
                    this.mWheelAcc += f;
                    int max = Math.max(1, dp(48.0f));
                    while (true) {
                        float f2 = max;
                        if (this.mWheelAcc < f2) {
                            while (this.mWheelAcc <= (-max)) {
                                this.touch.wheel(-120);
                                this.mWheelAcc += f2;
                            }
                            break;
                        } else {
                            this.touch.wheel(120);
                            this.mWheelAcc -= f2;
                        }
                    }
                } else {
                    if (this.pinchLock) {
                        this.mMoved = true;
                        break;
                    }
                    float x2 = motionEvent.getX();
                    float y3 = motionEvent.getY();
                    if (Math.hypot(x2 - this.mDownX, y3 - this.mDownY) > dp(8.0f)) {
                        this.mMoved = true;
                    }
                    if (this.mouseMode == 2) {
                        sendAbs(x2, y3);
                        placePointer(x2, y3);
                        break;
                    } else {
                        float f3 = x2 - this.mLastX;
                        float f4 = y3 - this.mLastY;
                        this.mLastX = x2;
                        this.mLastY = y3;
                        if (f3 != 0.0f || f4 != 0.0f) {
                            // 画面放大后 1 屏幕像素只对应 1/zoom 个 PC 像素，否则光标会越滑越快
                            float z = this.viewZoom > 1.001f ? this.viewZoom : 1.0f;
                            this.touch.mrel(Math.round(f3 / z), Math.round(f4 / z));
                            if (this.mousePointerMode == 1) {
                                this.pointer.moveBy(f3, f4);
                                break;
                            }
                        }
                    }
                }
                break;
            case Keys.K_DPAD /* 5 */:
                this.mMoved = true;
                this.mWheelAcc = 0.0f;
                if (this.mouseMode == 1 && motionEvent.getPointerCount() >= 2) {
                    this.pinchStartSpan = pinchSpan(motionEvent);
                    this.pinchStartZoom = this.viewZoom;
                    this.pinchFocusX = (motionEvent.getX(0) + motionEvent.getX(1)) / 2.0f;
                    this.pinchFocusY = (motionEvent.getY(0) + motionEvent.getY(1)) / 2.0f;
                    this.pinching = false;
                    this.mLastX = this.pinchFocusX;
                    this.mLastY = this.pinchFocusY;
                } else {
                    this.mLastY = motionEvent.getY();
                }
                break;
            case 6:
                this.pinching = false;
                this.pinchStartSpan = 0.0f;
                this.pinchLock = this.viewZoom > 1.001f;
                int remain = motionEvent.getActionIndex() == 0 ? 1 : 0;
                if (remain < motionEvent.getPointerCount()) {
                    this.mLastX = motionEvent.getX(remain);
                    this.mLastY = motionEvent.getY(remain);
                }
                this.mMoved = true;
                break;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void applyPointerVisible() {
        boolean z = true;
        if (this.pointer != null) {
            boolean vis = this.touchEnabled && ((this.mouseMode == 1 || this.mouseMode == 2) && this.mousePointerMode == 1);
            if (vis && this.pointer.getVisibility() != 0) {
                this.pointerNeedsSync = this.mouseMode == 1;
            }
            this.pointer.setVisibility(vis ? 0 : 8);
        }
        if (this.mousePad != null) {
            if (!this.touchEnabled || !this.mouseButtons || (this.mouseMode != 1 && this.mouseMode != 2)) {
                z = false;
            }
            this.mousePad.setVisibility(z ? 0 : 8);
            if (this.scrollPad != null) {
                this.scrollPad.setVisibility(z ? 0 : 8);
            }
        }
    }

    private void sendAbs(float f, float f2) {
        if (this.touch == null || this.surface == null) {
            return;
        }
        // 按视频画面范围归一化：留黑边时也能指哪打哪（原来按整屏算会整体偏移）
        int width = Math.max(1, this.surface.getWidth());
        int height = Math.max(1, this.surface.getHeight());
        this.touch.mabs((f - this.surface.getX()) / width, (f2 - this.surface.getY()) / height);
    }

    private float pinchSpan(MotionEvent motionEvent) {
        if (motionEvent.getPointerCount() < 2) {
            return 0.0f;
        }
        return (float) Math.hypot(motionEvent.getX(0) - motionEvent.getX(1),
                motionEvent.getY(0) - motionEvent.getY(1));
    }

    private void panBy(float f, float f2) {
        if (this.surface == null || this.viewZoom <= 1.001f) {
            return;
        }
        View parent = (View) this.surface.getParent();
        int width = parent.getWidth();
        int height = parent.getHeight();
        float maxX = (this.baseW > 0 ? this.baseW : width) * (this.viewZoom - 1.0f) / 2.0f;
        float maxY = (this.baseH > 0 ? this.baseH : height) * (this.viewZoom - 1.0f) / 2.0f;
        float tx = Math.max(-maxX, Math.min(maxX, this.surface.getTranslationX() + f));
        float ty = Math.max(-maxY, Math.min(maxY, this.surface.getTranslationY() + f2));
        this.surface.setTranslationX(tx);
        this.surface.setTranslationY(ty);
    }

    /** 以屏幕坐标 (fx,fy) 为焦点缩放画面；SurfaceView 直接改 layout 尺寸，触摸映射不受影响。 */
    private void applyZoomAt(float f, float f2, float f3) {
        if (this.surface == null) {
            return;
        }
        View parent = (View) this.surface.getParent();
        int width = parent.getWidth();
        int height = parent.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        if (f3 <= 1.001f) {
            resetZoom();
            return;
        }
        if (Math.abs(f3 - this.viewZoom) < 0.002f) {
            return;
        }
        float oldZoom = this.viewZoom;
        float oldLeft = this.surface.getX();
        float oldTop = this.surface.getY();
        int bw = this.baseW > 0 ? this.baseW : width;
        int bh = this.baseH > 0 ? this.baseH : height;
        this.viewZoom = f3;
        int w = Math.round(bw * f3);
        int h = Math.round(bh * f3);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) this.surface.getLayoutParams();
        lp.width = w;
        lp.height = h;
        lp.gravity = android.view.Gravity.CENTER;
        this.surface.setLayoutParams(lp);
        float baseLeft = (width - w) / 2.0f;
        float baseTop = (height - h) / 2.0f;
        float left = f - ((f - oldLeft) * (f3 / oldZoom));
        float top = f2 - ((f2 - oldTop) * (f3 / oldZoom));
        float maxX = (this.baseW > 0 ? this.baseW : width) * (f3 - 1.0f) / 2.0f;
        float maxY = (this.baseH > 0 ? this.baseH : height) * (f3 - 1.0f) / 2.0f;
        float tx = Math.max(-maxX, Math.min(maxX, left - baseLeft));
        float ty = Math.max(-maxY, Math.min(maxY, top - baseTop));
        this.surface.setTranslationX(tx);
        this.surface.setTranslationY(ty);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void resetZoom() {
        this.viewZoom = 1.0f;
        this.pinching = false;
        this.pinchStartSpan = 0.0f;
        this.pinchLock = false;
        if (this.surface != null) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) this.surface.getLayoutParams();
            if (this.baseW > 0 && this.baseH > 0) {
                lp.width = this.baseW;
                lp.height = this.baseH;
            } else {
                lp.width = FrameLayout.LayoutParams.MATCH_PARENT;
                lp.height = FrameLayout.LayoutParams.MATCH_PARENT;
            }
            lp.gravity = android.view.Gravity.CENTER;
            this.surface.setLayoutParams(lp);
            this.surface.setTranslationX(0.0f);
            this.surface.setTranslationY(0.0f);
        }
    }

    /** 把本地指针和 PC 光标一起归位到屏幕中心，避免相对模式下两者越走越偏。 */
    private void centerPointer(boolean warpPc) {
        if (this.pointer == null) {
            return;
        }
        View parent = (View) this.pointer.getParent();
        if (parent == null || parent.getWidth() == 0 || parent.getHeight() == 0) {
            this.pointer.post(new Runnable() {
                @Override // java.lang.Runnable
                public void run() {
                    ViewerActivity.this.centerPointer(false);
                }
            });
            return;
        }
        this.pointer.resetTo(parent.getWidth(), parent.getHeight());
        if (warpPc && this.mouseMode == 1 && this.mousePointerMode == 1 && this.touch != null) {
            this.touch.mabs(0.5f, 0.5f);
        }
    }

    private void placePointer(float f, float f2) {
        if (this.pointer == null || this.mouseMode != 2 || this.mousePointerMode != 1) {
            return;
        }
        // 箭头热点在左上角：指尖位置就是 PC 光标位置，不能再减半个图标
        float x = f;
        float y = f2;
        if (this.surface != null) {
            // 视频有黑边时，黑边上的触摸会被 PC 端夹到画面边缘，指针也要跟着贴边
            float sw = Math.max(1, this.surface.getWidth());
            float sh = Math.max(1, this.surface.getHeight());
            float nx = Math.max(0.0f, Math.min(1.0f, (f - this.surface.getX()) / sw));
            float ny = Math.max(0.0f, Math.min(1.0f, (f2 - this.surface.getY()) / sh));
            x = this.surface.getX() + (nx * sw);
            y = this.surface.getY() + (ny * sh);
        }
        if (this.pointer.getParent() instanceof View) {
            View parent = (View) this.pointer.getParent();
            x = Math.max(0.0f, Math.min(parent.getWidth() - this.pointer.getWidth(), x));
            y = Math.max(0.0f, Math.min(parent.getHeight() - this.pointer.getHeight(), y));
        }
        this.pointer.setX(x);
        this.pointer.setY(y);
    }

    private void forward(MotionEvent motionEvent) {
        TouchClient touchClient = this.touch;
        if (touchClient == null) {
        }
        int[] iArr = new int[2];
        this.surface.getLocationOnScreen(iArr);
        int max = Math.max(1, this.surface.getWidth());
        int max2 = Math.max(1, this.surface.getHeight());
        int actionMasked = motionEvent.getActionMasked();
        int pointerCount = motionEvent.getPointerCount();
        switch (actionMasked) {
            case Keys.K_KEY /* 0 */:
            case Keys.K_DPAD /* 5 */:
                send(touchClient, 1, motionEvent, motionEvent.getActionIndex(), iArr, max, max2);
                break;
            case 1:
            case Keys.K_LOOK /* 6 */:
                send(touchClient, 3, motionEvent, motionEvent.getActionIndex(), iArr, max, max2);
                break;
            case 2:
                for (int i = 0; i < pointerCount; i++) {
                    send(touchClient, 2, motionEvent, i, iArr, max, max2);
                }
                break;
            case 3:
                for (int i2 = 0; i2 < pointerCount; i2++) {
                    send(touchClient, 3, motionEvent, i2, iArr, max, max2);
                }
                break;
        }
    }

    private void forwardCancel(MotionEvent motionEvent) {
        MotionEvent obtain = MotionEvent.obtain(motionEvent);
        obtain.setAction(3);
        forward(obtain);
        obtain.recycle();
    }

    private void send(TouchClient touchClient, int i, MotionEvent motionEvent, int i2, int[] iArr, int i3, int i4) {
        touchClient.send(i, motionEvent.getPointerId(i2) & 15, (motionEvent.getRawX(i2) - iArr[0]) / i3, (motionEvent.getRawY(i2) - iArr[1]) / i4);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int dp(float f) {
        return Math.round(f * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams lp(int i, int i2, float f) {
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(i, i2, f);
        layoutParams.setMargins(dp(3.0f), 0, dp(3.0f), 0);
        return layoutParams;
    }

    @Override // android.app.Activity
    protected void onPause() {
        super.onPause();
        releaseAll();
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        super.onDestroy();
        this.ui.removeCallbacksAndMessages(null);
        if (this.stream != null) {
            this.stream.stop();
        }
        if (this.statsClient != null) {
            this.statsClient.stop();
        }
        if (this.touch != null) {
            this.touch.stop();
        }
    }

    @Override // android.app.Activity, android.view.Window.Callback
    public boolean dispatchKeyEvent(KeyEvent keyEvent) {
        if (this.kb != null && this.kb.handleKey(keyEvent.getKeyCode(), keyEvent.getAction())) {
            return true;
        }
        if (keyEvent.getKeyCode() == 4 && keyEvent.getAction() == 1) {
            if (this.editor != null && this.editor.getVisibility() == 0) {
                closeEditor();
                return true;
            }
            if (this.keyOverlay != null && this.keyOverlay.isEditing()) {
                exitArrange();
                return true;
            }
            if (this.kb != null && this.kb.isShown()) {
                this.kb.hide();
                this.btnKeyboard.setSelected(false);
                return true;
            }
        }
        return super.dispatchKeyEvent(keyEvent);
    }

    @Override // android.app.Activity
    public void onBackPressed() {
        if (this.editor != null && this.editor.getVisibility() == 0) {
            closeEditor();
            return;
        }
        if (this.keyOverlay != null && this.keyOverlay.isEditing()) {
            exitArrange();
        } else if (this.kb == null || !this.kb.isShown()) {
            finish();
        } else {
            this.kb.hide();
            this.btnKeyboard.setSelected(false);
        }
    }
}
