package com.phonegp.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Insets;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.WindowInsets;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/* loaded from: classes.dex */
public class MainActivity extends Activity {
    private static final int[] FPS_LIST = {30, 60, 90};
    private static final int[] QP_LIST = {28, 24, 20};
    private Switch audioSwitch;
    private TextView cFps30;
    private TextView cFps60;
    private TextView cFps90;
    private TextView cQp0;
    private TextView cQp1;
    private TextView cQp2;
    private View dot;
    private EditText hostInput;
    private boolean online;
    private EditText portInput;
    private volatile boolean probing;
    private TextView resValue;
    private TextView startBtn;
    private TextView statusBadge;
    private TextView statusSub;
    private TextView statusTitle;
    private Switch touchSwitch;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService probePool = Executors.newSingleThreadExecutor();
    private final Runnable probe = new AnonymousClass11();

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setContentView(R.layout.activity_main);
        getWindow().setDecorFitsSystemWindows(false);
        ScrollView scrollView = (ScrollView) findViewById(R.id.scroll);
        final int paddingLeft = scrollView.getPaddingLeft();
        final int paddingTop = scrollView.getPaddingTop();
        final int paddingRight = scrollView.getPaddingRight();
        final int paddingBottom = scrollView.getPaddingBottom();
        scrollView.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() { // from class: com.phonegp.app.MainActivity.1
            @Override // android.view.View.OnApplyWindowInsetsListener
            public WindowInsets onApplyWindowInsets(View view, WindowInsets windowInsets) {
                Insets insets = windowInsets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(paddingLeft + insets.left, paddingTop + insets.top, paddingRight + insets.right, paddingBottom + insets.bottom);
                return windowInsets;
            }
        });
        this.hostInput = (EditText) findViewById(R.id.hostInput);
        this.portInput = (EditText) findViewById(R.id.portInput);
        this.dot = findViewById(R.id.dot);
        this.statusTitle = (TextView) findViewById(R.id.statusTitle);
        this.statusSub = (TextView) findViewById(R.id.statusSub);
        this.statusBadge = (TextView) findViewById(R.id.statusBadge);
        this.resValue = (TextView) findViewById(R.id.resValue);
        this.startBtn = (TextView) findViewById(R.id.startBtn);
        this.audioSwitch = (Switch) findViewById(R.id.audioSwitch);
        this.touchSwitch = (Switch) findViewById(R.id.touchSwitch);
        this.cFps30 = (TextView) findViewById(R.id.fps30);
        this.cFps60 = (TextView) findViewById(R.id.fps60);
        this.cFps90 = (TextView) findViewById(R.id.fps90);
        this.cQp0 = (TextView) findViewById(R.id.qSmooth);
        this.cQp1 = (TextView) findViewById(R.id.qBalance);
        this.cQp2 = (TextView) findViewById(R.id.qHd);
        this.hostInput.setText(Prefs.host(this));
        this.portInput.setText(String.valueOf(Prefs.port(this)));
        this.audioSwitch.setChecked(Prefs.audio(this));
        this.touchSwitch.setChecked(Prefs.touch(this));
        selectChip(FPS_LIST, Prefs.fps(this), this.cFps30, this.cFps60, this.cFps90);
        selectChip(QP_LIST, Prefs.qp(this), this.cQp0, this.cQp1, this.cQp2);
        this.cFps30.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.MainActivity.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.setFps(30);
            }
        });
        this.cFps60.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.MainActivity.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.setFps(60);
            }
        });
        this.cFps90.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.MainActivity.4
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.setFps(90);
            }
        });
        this.cQp0.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.MainActivity.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.setQp(28);
            }
        });
        this.cQp1.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.MainActivity.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.setQp(24);
            }
        });
        this.cQp2.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.MainActivity.7
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.setQp(20);
            }
        });
        this.startBtn.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.MainActivity.8
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.startCast();
            }
        });
        this.audioSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.phonegp.app.MainActivity.9
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                Prefs.audio(MainActivity.this, z);
            }
        });
        this.touchSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.phonegp.app.MainActivity.10
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                Prefs.touch(MainActivity.this, z);
            }
        });
    }

    private void selectChip(int[] iArr, int i, TextView... textViewArr) {
        int i2 = 1;
        for (int i3 = 0; i3 < iArr.length; i3++) {
            if (iArr[i3] == i) {
                i2 = i3;
            }
        }
        int i4 = 0;
        while (i4 < textViewArr.length) {
            textViewArr[i4].setSelected(i4 == i2);
            i4++;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void setFps(int i) {
        Prefs.fps(this, i);
        selectChip(FPS_LIST, i, this.cFps30, this.cFps60, this.cFps90);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void setQp(int i) {
        Prefs.qp(this, i);
        selectChip(QP_LIST, i, this.cQp0, this.cQp1, this.cQp2);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startCast() {
        int i;
        String trim = this.hostInput.getText().toString().trim();
        if (TextUtils.isEmpty(trim)) {
            trim = "127.0.0.1";
        }
        try {
            i = Integer.parseInt(this.portInput.getText().toString().trim());
        } catch (Exception e) {
            i = 9000;
        }
        Prefs.host(this, trim);
        Prefs.port(this, i);
        Prefs.audio(this, this.audioSwitch.isChecked());
        Prefs.touch(this, this.touchSwitch.isChecked());
        Intent intent = new Intent(this, (Class<?>) ViewerActivity.class);
        intent.putExtra("host", trim);
        intent.putExtra("port", i);
        intent.putExtra("fps", Prefs.fps(this));
        intent.putExtra("qp", Prefs.qp(this));
        intent.putExtra("audio", this.audioSwitch.isChecked());
        intent.putExtra("touch", this.touchSwitch.isChecked());
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        this.probing = true;
        this.ui.post(this.probe);
    }

    @Override // android.app.Activity
    protected void onPause() {
        super.onPause();
        this.probing = false;
        this.ui.removeCallbacks(this.probe);
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        super.onDestroy();
        this.probePool.shutdownNow();
    }

    /* renamed from: com.phonegp.app.MainActivity$11, reason: invalid class name */
    class AnonymousClass11 implements Runnable {
        AnonymousClass11() {
        }

        @Override // java.lang.Runnable
        public void run() {
            if (MainActivity.this.probing) {
                final String trim = MainActivity.this.hostInput.getText().toString().trim();
                try {
                    final int parseInt = Integer.parseInt(MainActivity.this.portInput.getText().toString().trim());
                    MainActivity.this.probePool.execute(new Runnable() { // from class: com.phonegp.app.MainActivity.11.1
                        @Override // java.lang.Runnable
                        public void run() {
                            final boolean[] zArr = new boolean[1]; Socket socket = new Socket();
                            try {
                                socket.connect(new InetSocketAddress(trim, parseInt), 400);
                                try {
                                    socket.close();
                                } catch (Exception e) {
                                }
                                zArr[0] = true;
                            } catch (Exception e2) {
                                try {
                                    socket.close();
                                } catch (Exception e3) {
                                }
                                zArr[0] = false;
                            } catch (Throwable th) {
                                try {
                                    socket.close();
                                } catch (Exception e4) {
                                }
                                throw th;
                            }
                            MainActivity.this.ui.post(new Runnable() { // from class: com.phonegp.app.MainActivity.11.1.1
                                @Override // java.lang.Runnable
                                public void run() {
                                    if (MainActivity.this.probing) {
                                        MainActivity.this.applyState(zArr[0]);
                                    }
                                }
                            });
                        }
                    });
                    MainActivity.this.ui.postDelayed(this, 1500L);
                } catch (Exception e) {
                    MainActivity.this.ui.postDelayed(this, 1500L);
                }
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void applyState(boolean z) {
        if (z == this.online) {
            return;
        }
        this.online = z;
        this.dot.setBackgroundResource(z ? R.drawable.dot_on : R.drawable.dot_off);
        this.statusTitle.setText(z ? R.string.status_ok : R.string.status_wait);
        this.statusSub.setText(z ? R.string.status_ok_sub : R.string.status_wait_sub);
        this.statusBadge.setText(z ? R.string.badge_ok : R.string.badge_off);
        this.statusBadge.setTextColor(getColor(z ? R.color.ok : R.color.dim));
    }
}

