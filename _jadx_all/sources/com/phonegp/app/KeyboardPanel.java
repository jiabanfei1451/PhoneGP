package com.phonegp.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.Spannable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/* loaded from: classes.dex */
public final class KeyboardPanel {
    static final int M_ALT = 4;
    static final int M_CTRL = 2;
    static final int M_SHIFT = 1;
    static final int M_WIN = 8;
    private final Activity act;
    private final LinearLayout content;
    private final Host host;
    private TextView pickHint;
    private final LinearLayout root;
    private EditText sysInput;
    private TouchClient tc;
    private final TextView[] tabs = new TextView[3];
    private int curTab = -1;
    private int kbPage = 0;
    private boolean showProfiles = false;
    private String profileQuery = "";
    private String lastText = "";
    private final Set<String> maps = new LinkedHashSet();
    private int pickTrigger = -1;
    private final int[] mods = new int[1];

    private interface F {
        void run(float f);
    }

    public interface Host {
        void activateProfile(String str);

        String activeProfileName();

        void createProfile(String str);

        float kbAlpha();

        void kbAlpha(float f);

        float kbScale();

        void kbScale(float f);

        float kbSens();

        void kbSens(float f);

        void kbVibrate(boolean z);

        boolean kbVibrate();

        List<String> keyProfiles();

        boolean keysEnabled();

        int layerCount();

        boolean layerEnabled();

        String layerName();

        void onPanelVisibilityChanged(boolean z);

        void openArrange();

        void openKeyEditor();

        void openLayerEditor();

        void setKeysEnabled(boolean z);

        void setLayerEnabled(boolean z);

        void toast(String str);
    }

    public KeyboardPanel(Activity activity, LinearLayout linearLayout, TouchClient touchClient, Host host) {
        int i = 3;
        this.act = activity;
        this.root = linearLayout;
        this.tc = touchClient;
        this.host = host;
        this.maps.addAll(Prefs.keymaps(activity));
        LinearLayout row = row();
        row.setPadding(dp(6.0f), dp(2.0f), dp(2.0f), dp(6.0f));
        TextView tv = tv("键盘", 14.0f, Color.parseColor("#EEF2F8"));
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(tv, lp(0, -2, 1.0f));
        TextView tv2 = tv("×", 20.0f, Color.parseColor("#CCFFFFFF"));
        int i2 = 17;
        tv2.setGravity(17);
        tv2.setPadding(dp(12.0f), 0, dp(12.0f), 0);
        tv2.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                KeyboardPanel.this.hide();
            }
        });
        row.addView(tv2, lp(-2, -2, 0.0f));
        this.root.addView(row, lp(-1, -2, 0.0f));
        LinearLayout row2 = row();
        String[] strArr = {"系统键盘", "电脑全键盘", "操作"};
        final int i3 = 0;
        while (i3 < i) {
            TextView tv3 = tv(strArr[i3], 13.0f, Color.parseColor("#C8D2E0"));
            tv3.setGravity(i2);
            tv3.setPadding(dp(6.0f), dp(8.0f), dp(6.0f), dp(8.0f));
            tv3.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.2
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    KeyboardPanel.this.select(i3);
                }
            });
            this.tabs[i3] = tv3;
            row2.addView(tv3, lp(0, -2, 1.0f));
            i3++;
            i = 3;
            i2 = 17;
        }
        this.root.addView(row2, lp(-1, -2, 0.0f));
        this.content = new LinearLayout(activity);
        this.content.setOrientation(1);
        this.root.addView(this.content, lp(-1, -2, 0.0f));
    }

    public void setTouchClient(TouchClient touchClient) {
        this.tc = touchClient;
    }

    public boolean isShown() {
        return this.root.getVisibility() == 0;
    }

    public void show() {
        this.root.setVisibility(0);
        select(this.curTab >= 0 ? this.curTab : 0);
        if (this.host != null) {
            this.host.onPanelVisibilityChanged(true);
        }
    }

    public void hide() {
        this.root.setVisibility(M_WIN);
        releaseMods();
        hideIme();
        if (this.host != null) {
            this.host.onPanelVisibilityChanged(false);
        }
    }

    private void releaseMods() {
        if (this.mods[0] == 0) {
            return;
        }
        if ((this.mods[0] & 2) != 0) {
            sendKey(113, false, false);
        }
        if ((this.mods[0] & 1) != 0) {
            sendKey(59, false, false);
        }
        if ((this.mods[0] & 4) != 0) {
            sendKey(57, false, false);
        }
        if ((this.mods[0] & M_WIN) != 0) {
            sendKey(117, false, false);
        }
        this.mods[0] = 0;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void select(int i) {
        this.curTab = i;
        int i2 = 0;
        while (true) {
            if (i2 >= 3) {
                break;
            }
            boolean z = i2 == i;
            this.tabs[i2].setTextColor(Color.parseColor(z ? "#EEF2F8" : "#8B97AA"));
            this.tabs[i2].setBackgroundResource(z ? R.drawable.bg_primary : R.drawable.bg_chip);
            i2++;
        }
        this.content.removeAllViews();
        if (i != 0) {
            if (i != 1) {
                buildOpsTab();
                return;
            } else {
                buildFullKeyboard();
                return;
            }
        }
        buildSystemTab();
    }

    private void buildSystemTab() {
        TextView tv = tv("用手机输入法正常打字，字符会实时发到电脑；拼音候选上屏后才发送。", 12.0f, Color.parseColor("#8B97AA"));
        tv.setPadding(dp(4.0f), dp(8.0f), dp(4.0f), dp(6.0f));
        this.content.addView(tv, lp(-1, -2, 0.0f));
        this.sysInput = new EditText(this.act);
        this.sysInput.setHint("点这里调出输入法…");
        this.sysInput.setTextSize(15.0f);
        this.sysInput.setTextColor(Color.parseColor("#EEF2F8"));
        this.sysInput.setHintTextColor(Color.parseColor("#667080"));
        this.sysInput.setBackgroundResource(R.drawable.bg_card);
        this.sysInput.setPadding(dp(12.0f), dp(10.0f), dp(12.0f), dp(10.0f));
        this.sysInput.setMinHeight(dp(46.0f));
        this.sysInput.setSingleLine(false);
        this.sysInput.setText(this.lastText);
        this.sysInput.setSelection(this.sysInput.getText().length());
        this.sysInput.addTextChangedListener(new TextWatcher() { // from class: com.phonegp.app.KeyboardPanel.3
            @Override // android.text.TextWatcher
            public void beforeTextChanged(CharSequence charSequence, int i, int i2, int i3) {
            }

            @Override // android.text.TextWatcher
            public void onTextChanged(CharSequence charSequence, int i, int i2, int i3) {
            }

            @Override // android.text.TextWatcher
            public void afterTextChanged(Editable editable) {
                if (editable == null) {
                    return;
                }
                if (editable instanceof Spannable) {
                    int composingSpanStart = BaseInputConnection.getComposingSpanStart(editable);
                    int composingSpanEnd = BaseInputConnection.getComposingSpanEnd(editable);
                    if (composingSpanStart >= 0 && composingSpanEnd > composingSpanStart) {
                        return;
                    }
                }
                String obj = editable.toString();
                KeyboardPanel.this.sendDiff(KeyboardPanel.this.lastText, obj);
                KeyboardPanel.this.lastText = obj;
            }
        });
        this.content.addView(this.sysInput, lp(-1, -2, 0.0f));
        LinearLayout row = row();
        row.setPadding(0, dp(8.0f), 0, 0);
        row.addView(cmd("回车", new Runnable() { // from class: com.phonegp.app.KeyboardPanel.4
            @Override // java.lang.Runnable
            public void run() {
                KeyboardPanel.this.tapKey(66, false);
            }
        }), lp(0, -2, 1.0f));
        row.addView(cmd("退格", new Runnable() { // from class: com.phonegp.app.KeyboardPanel.5
            @Override // java.lang.Runnable
            public void run() {
                KeyboardPanel.this.tapKey(67, false);
            }
        }), lp(0, -2, 1.0f));
        row.addView(cmd("Tab", new Runnable() { // from class: com.phonegp.app.KeyboardPanel.6
            @Override // java.lang.Runnable
            public void run() {
                KeyboardPanel.this.tapKey(61, false);
            }
        }), lp(0, -2, 1.0f));
        row.addView(cmd("清空", new Runnable() { // from class: com.phonegp.app.KeyboardPanel.7
            @Override // java.lang.Runnable
            public void run() {
                if (KeyboardPanel.this.sysInput != null) {
                    KeyboardPanel.this.lastText = "";
                    KeyboardPanel.this.sysInput.setText("");
                }
            }
        }), lp(0, -2, 1.0f));
        this.content.addView(row, lp(-1, -2, 0.0f));
        this.sysInput.postDelayed(new Runnable() { // from class: com.phonegp.app.KeyboardPanel.8
            @Override // java.lang.Runnable
            public void run() {
                if (KeyboardPanel.this.sysInput == null) {
                    return;
                }
                KeyboardPanel.this.sysInput.requestFocus();
                KeyboardPanel.this.showIme();
            }
        }, 120L);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void sendDiff(String str, String str2) {
        if (this.tc == null) {
            return;
        }
        int min = Math.min(str.length(), str2.length());
        int i = 0;
        while (i < min && str.charAt(i) == str2.charAt(i)) {
            i++;
        }
        int i2 = 0;
        while (i2 < min - i && str.charAt((str.length() - 1) - i2) == str2.charAt((str2.length() - 1) - i2)) {
            i2++;
        }
        int length = (str.length() - i) - i2;
        int length2 = str2.length() - i2;
        for (int i3 = 0; i3 < length; i3++) {
            tapKey(67, false);
        }
        while (i < length2) {
            int codePointAt = str2.codePointAt(i);
            this.tc.ch(codePointAt);
            i += Character.charCount(codePointAt);
        }
    }

    private void buildFullKeyboard() {
        LinearLayout row = row();
        row.setPadding(0, dp(2.0f), 0, dp(2.0f));
        row.addView(pageTab("主键区", 0), lp(0, -2, 1.0f));
        LinearLayout.LayoutParams lp = lp(0, -2, 1.0f);
        lp.setMargins(dp(6.0f), 0, 0, 0);
        row.addView(pageTab("功能键 / 小键盘", 1), lp);
        this.content.addView(row, lp(-1, -2, 0.0f));
        if (this.kbPage == 0) {
            buildMainPage();
        } else {
            buildFuncPage();
        }
        if (this.pickTrigger > 0) {
            this.pickHint = tv("点一个键作为「音量键」要发送的电脑按键（Shift/Ctrl 可以先用上）", 12.0f, Color.parseColor("#4F8DFF"));
            this.pickHint.setPadding(dp(4.0f), dp(8.0f), dp(4.0f), 0);
            this.content.addView(this.pickHint, lp(-1, -2, 0.0f));
        }
    }

    private TextView pageTab(String str, final int i) {
        TextView chip = chip(str, i == this.kbPage ? -1 : Color.parseColor("#8B97AA"));
        chip.setBackgroundResource(i == this.kbPage ? R.drawable.bg_primary : R.drawable.bg_chip);
        chip.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.9
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (KeyboardPanel.this.kbPage != i) {
                    KeyboardPanel.this.kbPage = i;
                    KeyboardPanel.this.select(1);
                }
            }
        });
        return chip;
    }

    private void buildMainPage() {
        LinearLayout row = row();
        String[] strArr = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "-", "="};
        int[] iArr = {M_WIN, 9, 10, 11, 12, 13, 14, 15, 16, 7, 69, 70};
        for (int i = 0; i < 12; i++) {
            addKey(row, strArr[i], iArr[i], false, 1.0f, false);
        }
        addKey(row, "⌫", 67, false, 1.6f, false);
        this.content.addView(row, lp(-1, -2, 0.0f));
        LinearLayout row2 = row();
        addKey(row2, "Tab", 61, false, 1.4f, false);
        String[] strArr2 = {"Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P", "[", "]"};
        int[] iArr2 = {45, 51, 33, 46, 48, 53, 49, 37, 43, 44, 71, 72};
        for (int i2 = 0; i2 < 12; i2++) {
            addKey(row2, strArr2[i2], iArr2[i2], false, 1.0f, false);
        }
        this.content.addView(row2, lp(-1, -2, 0.0f));
        LinearLayout row3 = row();
        addKey(row3, "Caps", 115, false, 1.4f, true);
        String[] strArr3 = {"A", "S", "D", "F", "G", "H", "J", "K", "L", ";", "'"};
        int[] iArr3 = {29, 47, 32, 34, 35, 36, 38, 39, 40, 74, 75};
        for (int i3 = 0; i3 < 11; i3++) {
            addKey(row3, strArr3[i3], iArr3[i3], false, 1.0f, false);
        }
        addKey(row3, "Enter", 66, false, 1.6f, false);
        this.content.addView(row3, lp(-1, -2, 0.0f));
        LinearLayout row4 = row();
        addKey(row4, "Shift", 59, false, 1.5f, true);
        String[] strArr4 = {"Z", "X", "C", "V", "B", "N", "M", ",", ".", "/"};
        int[] iArr4 = {54, 52, 31, 50, 30, 42, 41, 55, 56, 76};
        for (int i4 = 0; i4 < 10; i4++) {
            addKey(row4, strArr4[i4], iArr4[i4], false, 1.0f, false);
        }
        addKey(row4, "Shift", 60, false, 1.5f, true);
        this.content.addView(row4, lp(-1, -2, 0.0f));
        LinearLayout row5 = row();
        addKey(row5, "Ctrl", 113, false, 1.2f, true);
        addKey(row5, "Win", 117, false, 1.2f, true);
        addKey(row5, "Alt", 57, false, 1.2f, true);
        addKey(row5, "Space", 62, false, 3.0f, false);
        addKey(row5, "Alt", 58, false, 1.2f, true);
        addKey(row5, "Ctrl", 114, false, 1.2f, true);
        addKey(row5, "←", 21, true, 1.0f, false);
        addKey(row5, "↑", 19, true, 1.0f, false);
        addKey(row5, "↓", 20, true, 1.0f, false);
        addKey(row5, "→", 22, true, 1.0f, false);
        this.content.addView(row5, lp(-1, -2, 0.0f));
    }

    private void buildFuncPage() {
        int i;
        LinearLayout row = row();
        addKey(row, "Esc", 111, false, 1.2f, false);
        int i2 = 0;
        while (true) {
            i = 7;
            if (i2 >= 7) {
                break;
            }
            int i3 = i2 + 1;
            addKey(row, "F" + i3, i2 + 131, false, 1.0f, false);
            i2 = i3;
        }
        KeyboardPanel keyboardPanel = this;
        keyboardPanel.content.addView(row, lp(-1, -2, 0.0f));
        LinearLayout row2 = row();
        while (i < 12) {
            int i4 = i + 1;
            keyboardPanel.addKey(row2, "F" + i4, i + 131, false, 1.0f, false);
            keyboardPanel = this;
            i = i4;
        }
        addKey(row2, "Ins", 124, false, 1.2f, false);
        addKey(row2, "Del", 112, false, 1.2f, false);
        addKey(row2, "Home", 122, false, 1.4f, false);
        this.content.addView(row2, lp(-1, -2, 0.0f));
        LinearLayout row3 = row();
        addKey(row3, "End", 123, false, 1.2f, false);
        addKey(row3, "PgUp", 92, false, 1.4f, false);
        addKey(row3, "PgDn", 93, false, 1.4f, false);
        addKey(row3, "NumLock", 143, false, 1.6f, false);
        this.content.addView(row3, lp(-1, -2, 0.0f));
        numpadRow(new String[]{"7", "8", "9", "/"}, new int[]{151, 152, 153, 154});
        numpadRow(new String[]{"4", "5", "6", "*"}, new int[]{148, 149, 150, 155});
        numpadRow(new String[]{"1", "2", "3", "-"}, new int[]{145, 146, 147, 156});
        numpadRow(new String[]{"0", ".", "+", "Enter"}, new int[]{144, 158, 157, 160});
    }

    private void numpadRow(String[] strArr, int[] iArr) {
        LinearLayout row = row();
        row.addView(new View(this.act), lp(0, 1, 2.2f));
        for (int i = 0; i < strArr.length; i++) {
            addKey(row, strArr[i], iArr[i], iArr[i] == 160, 1.0f, false);
        }
        this.content.addView(row, lp(-1, -2, 0.0f));
    }

    private void addKey(LinearLayout linearLayout, String str, final int i, final boolean z, float f, final boolean z2) {
        TextView tv = tv(str, str.length() > 2 ? 10.0f : 13.0f, Color.parseColor("#EEF2F8"));
        tv.setGravity(17);
        tv.setSingleLine(true);
        tv.setPadding(dp(1.0f), dp(7.0f), dp(1.0f), dp(7.0f));
        tv.setBackgroundResource(R.drawable.bg_chip);
        if (z2 && isModOn(i)) {
            tv.setBackgroundResource(R.drawable.bg_primary);
        }
        tv.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.10
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (KeyboardPanel.this.pickTrigger > 0) {
                    KeyboardPanel.this.saveMapping(KeyboardPanel.this.pickTrigger, i, z, KeyboardPanel.this.mods[0]);
                } else if (z2) {
                    KeyboardPanel.this.toggleMod(i, view);
                } else {
                    KeyboardPanel.this.tapKey(i, z);
                    KeyboardPanel.this.flash(view);
                }
            }
        });
        LinearLayout.LayoutParams lp = lp(0, -2, f);
        lp.setMargins(dp(2.0f), dp(2.0f), dp(2.0f), dp(2.0f));
        linearLayout.addView(tv, lp);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void flash(final View view) {
        view.setAlpha(0.45f);
        view.postDelayed(new Runnable() { // from class: com.phonegp.app.KeyboardPanel.11
            @Override // java.lang.Runnable
            public void run() {
                view.setAlpha(1.0f);
            }
        }, 90L);
    }

    private boolean isModOn(int i) {
        return (modBit(i) & this.mods[0]) != 0;
    }

    private int modBit(int i) {
        switch (i) {
            case 57:
            case 58:
                return 4;
            case 59:
            case 60:
                return 1;
            case 113:
            case 114:
                return 2;
            case 117:
                return M_WIN;
            default:
                return 0;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void toggleMod(int i, View view) {
        int modBit = modBit(i);
        if (modBit == 0) {
            return;
        }
        if (i == 115) {
            tapKey(i, false);
            flash(view);
            return;
        }
        if ((this.mods[0] & modBit) != 0) {
            int[] iArr = this.mods;
            iArr[0] = (~modBit) & iArr[0];
            sendKey(i, false, false);
            view.setBackgroundResource(R.drawable.bg_chip);
            return;
        }
        int[] iArr2 = this.mods;
        iArr2[0] = modBit | iArr2[0];
        sendKey(i, true, false);
        view.setBackgroundResource(R.drawable.bg_primary);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void tapKey(int i, boolean z) {
        if (this.tc == null) {
            return;
        }
        sendKey(i, true, z);
        sendKey(i, false, z);
    }

    private void sendKey(int i, boolean z, boolean z2) {
        sendVk(toVk(i), z, z2);
    }

    private void sendVk(int i, boolean z, boolean z2) {
        if (i == 0) {
            return;
        }
        if (this.tc == null) {
            Log.i("PhoneGP", "kb dropped: no touch client");
        } else {
            this.tc.key(i, (z ? 1 : 0) | (z2 ? 4 : 0));
        }
    }

    private static int toVk(int i) {
        if (i >= 29 && i <= 54) {
            return (i - 29) + 65;
        }
        if (i >= 7 && i <= 16) {
            return (i - 7) + 48;
        }
        if (i >= 131 && i <= 142) {
            return (i - 131) + 112;
        }
        switch (i) {
            case 19:
                return 38;
            case 20:
                return 40;
            case 21:
                return 37;
            case 22:
                return 39;
            case 55:
                return 188;
            case 56:
                return 190;
            case 57:
                return 164;
            case 58:
                return 165;
            case 59:
                return 160;
            case 60:
                return 161;
            case 61:
                return 9;
            case 62:
                return 32;
            case 66:
                return 13;
            case 67:
                return M_WIN;
            case 68:
                return 192;
            case 69:
                return 189;
            case 70:
                return 187;
            case 71:
                return 219;
            case 72:
                return 221;
            case 73:
                return 220;
            case 74:
                return 186;
            case 75:
                return 222;
            case 76:
                return 191;
            case 92:
                return 33;
            case 93:
                return 34;
            case 111:
                return 27;
            case 112:
                return 46;
            case 113:
                return 162;
            case 114:
                return 163;
            case 115:
                return 20;
            case 117:
                return 91;
            case 118:
                return 92;
            case 122:
                return 36;
            case 123:
                return 35;
            case 124:
                return 45;
            case 143:
                return 144;
            case 154:
                return 111;
            case 155:
                return 106;
            case 156:
                return 109;
            case 157:
                return 107;
            case 158:
                return 110;
            case 160:
                return 13;
            default:
                if (i >= 144 && i <= 153) {
                    return (i - 144) + 96;
                }
                return 0;
        }
    }

    private void buildOpsTab() {
        String str;
        int i;
        LinearLayout card = card();
        LinearLayout row = row();
        String str2 = "#EEF2F8";
        TextView tv = tv("启用按键映射", 15.0f, Color.parseColor("#EEF2F8"));
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(tv, lp(0, -2, 1.0f));
        Switch r3 = new Switch(this.act);
        r3.setChecked(this.host.keysEnabled());
        r3.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.phonegp.app.KeyboardPanel.12
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                KeyboardPanel.this.host.setKeysEnabled(z);
            }
        });
        row.addView(r3, lp(-2, -2, 0.0f));
        card.addView(row, lp(-1, -2, 0.0f));
        this.content.addView(card, cardLp());
        LinearLayout row2 = row();
        row2.setPadding(0, dp(8.0f), 0, 0);
        TextView tv2 = tv("按键图层", 15.0f, Color.parseColor("#EEF2F8"));
        tv2.setTypeface(Typeface.DEFAULT_BOLD);
        row2.addView(tv2, lp(-2, -2, 0.0f));
        row2.addView(tv(" " + this.host.layerName() + " · 共 " + this.host.layerCount() + " 层", 11.0f, Color.parseColor("#9AA6B8")), lp(0, -2, 1.0f));
        Switch r4 = new Switch(this.act);
        r4.setChecked(this.host.layerEnabled());
        r4.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.phonegp.app.KeyboardPanel.13
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                KeyboardPanel.this.host.setLayerEnabled(z);
                KeyboardPanel.this.select(2);
            }
        });
        row2.addView(r4, lp(-2, -2, 0.0f));
        TextView tv3 = tv("›", 20.0f, Color.parseColor("#9AA6B8"));
        tv3.setPadding(dp(6.0f), 0, dp(2.0f), 0);
        row2.addView(tv3, lp(-2, -2, 0.0f));
        row2.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.14
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                KeyboardPanel.this.host.openLayerEditor();
            }
        });
        card.addView(row2, lp(-1, -2, 0.0f));
        LinearLayout card2 = card();
        LinearLayout row3 = row();
        LinearLayout linearLayout = new LinearLayout(this.act);
        int i2 = 1;
        linearLayout.setOrientation(1);
        linearLayout.addView(tv("切换操控方案", 15.0f, Color.parseColor("#EEF2F8")), lp(-1, -2, 0.0f));
        TextView tv4 = tv("当前方案：" + this.host.activeProfileName(), 12.0f, Color.parseColor("#9AA6B8"));
        tv4.setPadding(0, dp(3.0f), 0, 0);
        linearLayout.addView(tv4, lp(-1, -2, 0.0f));
        row3.addView(linearLayout, lp(0, -2, 1.0f));
        TextView tv5 = tv(this.showProfiles ? "⌄" : "›", 20.0f, Color.parseColor("#9AA6B8"));
        tv5.setPadding(dp(8.0f), 0, dp(4.0f), 0);
        row3.addView(tv5, lp(-2, -2, 0.0f));
        card2.addView(row3, lp(-1, -2, 0.0f));
        card2.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.15
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                KeyboardPanel.this.showProfiles = !KeyboardPanel.this.showProfiles;
                KeyboardPanel.this.select(2);
            }
        });
        if (!this.showProfiles) {
            str = "#EEF2F8";
        } else {
            EditText editText = new EditText(this.act);
            editText.setSingleLine(true);
            editText.setHint("搜索操控方案");
            editText.setTextSize(13.0f);
            editText.setTextColor(-1);
            editText.setHintTextColor(Color.parseColor("#8B97AA"));
            editText.setBackgroundResource(R.drawable.bg_chip);
            editText.setPadding(dp(12.0f), dp(8.0f), dp(12.0f), dp(8.0f));
            editText.setText(this.profileQuery);
            LinearLayout.LayoutParams lp = lp(-1, -2, 0.0f);
            lp.setMargins(0, dp(8.0f), 0, dp(4.0f));
            card2.addView(editText, lp);
            HorizontalScrollView horizontalScrollView = new HorizontalScrollView(this.act);
            horizontalScrollView.setHorizontalScrollBarEnabled(false);
            LinearLayout linearLayout2 = new LinearLayout(this.act);
            linearLayout2.setOrientation(0);
            linearLayout2.setPadding(0, dp(2.0f), dp(2.0f), dp(2.0f));
            horizontalScrollView.addView(linearLayout2, new FrameLayout.LayoutParams(-2, -2));
            final ArrayList arrayList = new ArrayList();
            final ArrayList arrayList2 = new ArrayList();
            String[] strArr = (String[]) this.host.keyProfiles().toArray(new String[0]);
            int i3 = 0;
            while (i3 < strArr.length) {
                LinearLayout linearLayout3 = new LinearLayout(this.act);
                linearLayout3.setOrientation(i2);
                int i4 = i3;
                while (true) {
                    i = i3 + 2;
                    if (i4 < Math.min(i, strArr.length)) {
                        final String str3 = strArr[i4];
                        boolean equals = str3.equals(this.host.activeProfileName());
                        String str4 = str2;
                        TextView tv6 = tv((equals ? "✓ " : "") + str3, 13.0f, Color.parseColor(equals ? "#FFFFFF" : "#CDD6E4"));
                        tv6.setGravity(17);
                        tv6.setSingleLine(true);
                        tv6.setEllipsize(TextUtils.TruncateAt.END);
                        int i5 = i4;
                        String[] strArr2 = strArr;
                        tv6.setPadding(dp(6.0f), dp(9.0f), dp(6.0f), dp(9.0f));
                        tv6.setBackgroundResource(equals ? R.drawable.bg_primary : R.drawable.bg_chip);
                        tv6.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.16
                            @Override // android.view.View.OnClickListener
                            public void onClick(View view) {
                                KeyboardPanel.this.host.activateProfile(str3);
                                KeyboardPanel.this.showProfiles = false;
                                KeyboardPanel.this.host.toast("已切换：" + str3);
                                KeyboardPanel.this.select(2);
                            }
                        });
                        LinearLayout.LayoutParams lp2 = lp(dp(150.0f), -2, 0.0f);
                        lp2.setMargins(0, dp(2.0f), dp(6.0f), dp(2.0f));
                        linearLayout3.addView(tv6, lp2);
                        arrayList.add(tv6);
                        arrayList2.add(str3);
                        i4 = i5 + 1;
                        str2 = str4;
                        strArr = strArr2;
                    }
                }
                linearLayout2.addView(linearLayout3, lp(-2, -2, 0.0f));
                i3 = i;
                str2 = str2;
                i2 = 1;
            }
            str = str2;
            TextView tv7 = tv("＋ 新建方案", 13.0f, Color.parseColor("#4F8DFF"));
            tv7.setGravity(17);
            tv7.setSingleLine(true);
            tv7.setPadding(dp(6.0f), dp(9.0f), dp(6.0f), dp(9.0f));
            tv7.setBackgroundResource(R.drawable.bg_chip);
            tv7.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.17
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    KeyboardPanel.this.newProfileDialog();
                }
            });
            LinearLayout linearLayout4 = new LinearLayout(this.act);
            linearLayout4.setOrientation(1);
            LinearLayout.LayoutParams lp3 = lp(dp(150.0f), -2, 0.0f);
            lp3.setMargins(0, dp(2.0f), dp(6.0f), dp(2.0f));
            linearLayout4.addView(tv7, lp3);
            linearLayout2.addView(linearLayout4, lp(-2, -2, 0.0f));
            card2.addView(horizontalScrollView, lp(-1, -2, 0.0f));
            editText.addTextChangedListener(new TextWatcher() { // from class: com.phonegp.app.KeyboardPanel.18
                @Override // android.text.TextWatcher
                public void beforeTextChanged(CharSequence charSequence, int i6, int i7, int i8) {
                }

                @Override // android.text.TextWatcher
                public void onTextChanged(CharSequence charSequence, int i6, int i7, int i8) {
                }

                @Override // android.text.TextWatcher
                public void afterTextChanged(Editable editable) {
                    KeyboardPanel.this.profileQuery = editable.toString().trim();
                    for (int i6 = 0; i6 < arrayList.size(); i6++) {
                        ((TextView) arrayList.get(i6)).setVisibility(KeyboardPanel.this.profileQuery.isEmpty() || ((String) arrayList2.get(i6)).toLowerCase().contains(KeyboardPanel.this.profileQuery.toLowerCase()) ? 0 : KeyboardPanel.M_WIN);
                    }
                }
            });
        }
        this.content.addView(card2, cardLp());
        LinearLayout row4 = row();
        LinearLayout card3 = card();
        card3.setPadding(dp(10.0f), dp(8.0f), dp(10.0f), dp(8.0f));
        card3.addView(tv("编辑方案", 14.0f, Color.parseColor(str)), lp(-1, -2, 0.0f));
        card3.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.19
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                KeyboardPanel.this.host.openKeyEditor();
            }
        });
        LinearLayout.LayoutParams lp4 = lp(0, -1, 1.0f);
        lp4.setMargins(0, 0, dp(3.0f), 0);
        row4.addView(card3, lp4);
        LinearLayout card4 = card();
        card4.setPadding(dp(10.0f), dp(8.0f), dp(10.0f), dp(8.0f));
        card4.addView(tv("调整位置", 14.0f, Color.parseColor(str)), lp(-1, -2, 0.0f));
        card4.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.20
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                KeyboardPanel.this.host.openArrange();
            }
        });
        LinearLayout.LayoutParams lp5 = lp(0, -1, 1.0f);
        lp5.setMargins(dp(3.0f), 0, 0, 0);
        row4.addView(card4, lp5);
        this.content.addView(row4, cardLp());
        TextView tv8 = tv("其他设置", 12.0f, Color.parseColor("#8B97AA"));
        tv8.setPadding(dp(6.0f), dp(6.0f), 0, dp(2.0f));
        this.content.addView(tv8, lp(-1, -2, 0.0f));
        LinearLayout card5 = card();
        addSlider(card5, "键位透明度", 20, 100, Math.round(this.host.kbAlpha() * 100.0f), new F() { // from class: com.phonegp.app.KeyboardPanel.21
            @Override // com.phonegp.app.KeyboardPanel.F
            public void run(float f) {
                KeyboardPanel.this.host.kbAlpha(f / 100.0f);
            }
        });
        addSlider(card5, "按键放大", 50, 200, Math.round(this.host.kbScale() * 100.0f), new F() { // from class: com.phonegp.app.KeyboardPanel.22
            @Override // com.phonegp.app.KeyboardPanel.F
            public void run(float f) {
                KeyboardPanel.this.host.kbScale(f / 100.0f);
            }
        });
        addSlider(card5, "镜头灵敏度", 30, 400, Math.round(this.host.kbSens() * 100.0f), new F() { // from class: com.phonegp.app.KeyboardPanel.23
            @Override // com.phonegp.app.KeyboardPanel.F
            public void run(float f) {
                KeyboardPanel.this.host.kbSens(f / 100.0f);
            }
        });
        LinearLayout row5 = row();
        row5.setPadding(0, dp(6.0f), 0, dp(0.0f));
        row5.addView(tv("点击按键时震动", 14.0f, Color.parseColor(str)), lp(0, -2, 1.0f));
        Switch r32 = new Switch(this.act);
        r32.setChecked(this.host.kbVibrate());
        r32.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.phonegp.app.KeyboardPanel.24
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                KeyboardPanel.this.host.kbVibrate(z);
            }
        });
        row5.addView(r32, lp(-2, -2, 0.0f));
        card5.addView(row5, lp(-1, -2, 0.0f));
        this.content.addView(card5, cardLp());
    }

    private void addSlider(LinearLayout linearLayout, String str, final int i, int i2, int i3, final F f) {
        LinearLayout linearLayout2 = new LinearLayout(this.act);
        linearLayout2.setOrientation(1);
        linearLayout2.setPadding(0, dp(2.0f), 0, 0);
        LinearLayout row = row();
        row.addView(tv(str, 13.0f, Color.parseColor("#CDD6E4")), lp(0, -2, 1.0f));
        final TextView tv = tv(String.valueOf(i3), 13.0f, Color.parseColor("#EEF2F8"));
        row.addView(tv, lp(-2, -2, 0.0f));
        linearLayout2.addView(row, lp(-1, -2, 0.0f));
        SeekBar seekBar = new SeekBar(this.act);
        int i4 = i2 - i;
        seekBar.setMax(i4);
        seekBar.setProgress(Math.max(0, Math.min(i4, i3 - i)));
        seekBar.setPadding(0, 0, 0, 0);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.phonegp.app.KeyboardPanel.25
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar2, int i5, boolean z) {
                int i6 = i + i5;
                tv.setText(String.valueOf(i6));
                f.run(i6);
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar2) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar2) {
            }
        });
        linearLayout2.addView(seekBar, lp(-1, dp(26.0f), 0.0f));
        linearLayout.addView(linearLayout2, lp(-1, -2, 0.0f));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void newProfileDialog() {
        final EditText editText = new EditText(this.act);
        editText.setHint("方案名称，例如：崩坏：星穹铁道");
        editText.setTextSize(14.0f);
        editText.setSingleLine(true);
        new AlertDialog.Builder(this.act).setTitle("新建操控方案").setView(editText).setPositiveButton("创建", new DialogInterface.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.26
            @Override // android.content.DialogInterface.OnClickListener
            public void onClick(DialogInterface dialogInterface, int i) {
                String trim = editText.getText() == null ? "" : editText.getText().toString().trim();
                if (trim.length() == 0) {
                    KeyboardPanel.this.host.toast("名称不能为空");
                    return;
                }
                KeyboardPanel.this.host.createProfile(trim);
                KeyboardPanel.this.showProfiles = false;
                KeyboardPanel.this.select(2);
                KeyboardPanel.this.host.toast("已创建：" + trim);
            }
        }).setNegativeButton("取消", (DialogInterface.OnClickListener) null).show();
    }

    private LinearLayout card() {
        LinearLayout linearLayout = new LinearLayout(this.act);
        linearLayout.setOrientation(1);
        linearLayout.setBackgroundResource(R.drawable.bg_card);
        linearLayout.setPadding(dp(12.0f), dp(6.0f), dp(12.0f), dp(6.0f));
        return linearLayout;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = lp(-1, -2, 0.0f);
        lp.setMargins(0, dp(2.0f), 0, dp(2.0f));
        return lp;
    }

    private void buildMappingTab() {
        String str;
        if (this.pickTrigger > 0) {
            str = "现在去下面的全键盘点一个目标键（可以先按住 Shift/Ctrl）…";
        } else {
            str = "选一个手机音量键，再点目标键；映射存在本机，退出 App 也还在。";
        }
        TextView tv = tv(str, 12.0f, Color.parseColor(this.pickTrigger > 0 ? "#4F8DFF" : "#8B97AA"));
        tv.setPadding(dp(4.0f), dp(8.0f), dp(4.0f), dp(6.0f));
        this.content.addView(tv, lp(-1, -2, 0.0f));
        if (this.pickTrigger <= 0) {
            LinearLayout row = row();
            TextView chip = chip("音量+  →", Color.parseColor("#4F8DFF"));
            chip.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.27
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    KeyboardPanel.this.pickTrigger = 24;
                    KeyboardPanel.this.select(1);
                }
            });
            row.addView(chip, lp(0, -2, 1.0f));
            TextView chip2 = chip("音量-  →", Color.parseColor("#4F8DFF"));
            chip2.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.28
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    KeyboardPanel.this.pickTrigger = 25;
                    KeyboardPanel.this.select(1);
                }
            });
            LinearLayout.LayoutParams lp = lp(0, -2, 1.0f);
            lp.setMargins(dp(6.0f), 0, 0, 0);
            row.addView(chip2, lp);
            this.content.addView(row, lp(-1, -2, 0.0f));
        }
        if (this.maps.isEmpty()) {
            TextView tv2 = tv("还没有映射。", 12.0f, Color.parseColor("#667080"));
            tv2.setPadding(dp(4.0f), dp(8.0f), dp(4.0f), dp(8.0f));
            this.content.addView(tv2, lp(-1, -2, 0.0f));
        }
        for (final String str2 : this.maps) {
            String[] split = str2.split("\\|");
            if (split.length >= 4) {
                TextView tv3 = tv(("volup".equals(split[0]) ? "音量+" : "音量-") + "  →  " + keyName(Integer.parseInt(split[1]), Integer.parseInt(split[2])) + modSuffix(Integer.parseInt(split[3])), 13.0f, Color.parseColor("#EEF2F8"));
                tv3.setPadding(dp(10.0f), dp(10.0f), dp(10.0f), dp(10.0f));
                tv3.setBackgroundResource(R.drawable.bg_card);
                LinearLayout row2 = row();
                row2.addView(tv3, lp(0, -2, 1.0f));
                TextView tv4 = tv("删除", 12.0f, Color.parseColor("#FF7B7B"));
                tv4.setPadding(dp(10.0f), dp(10.0f), dp(10.0f), dp(10.0f));
                tv4.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.29
                    @Override // android.view.View.OnClickListener
                    public void onClick(View view) {
                        KeyboardPanel.this.maps.remove(str2);
                        Prefs.keymaps(KeyboardPanel.this.act, KeyboardPanel.this.maps);
                        KeyboardPanel.this.select(2);
                    }
                });
                row2.addView(tv4, lp(-2, -2, 0.0f));
                LinearLayout.LayoutParams lp2 = lp(-1, -2, 0.0f);
                lp2.setMargins(0, dp(4.0f), 0, dp(4.0f));
                this.content.addView(row2, lp2);
            }
        }
        LinearLayout row3 = row();
        row3.setPadding(0, dp(8.0f), 0, 0);
        row3.addView(cmd(this.pickTrigger > 0 ? "取消选择" : "关闭键盘", new Runnable() { // from class: com.phonegp.app.KeyboardPanel.30
            @Override // java.lang.Runnable
            public void run() {
                if (KeyboardPanel.this.pickTrigger > 0) {
                    KeyboardPanel.this.pickTrigger = -1;
                    KeyboardPanel.this.select(2);
                } else {
                    KeyboardPanel.this.hide();
                }
            }
        }), lp(0, -2, 1.0f));
        this.content.addView(row3, lp(-1, -2, 0.0f));
    }

    private String modSuffix(int i) {
        StringBuilder sb = new StringBuilder();
        if ((i & 2) != 0) {
            sb.append(" +Ctrl");
        }
        if ((i & 1) != 0) {
            sb.append(" +Shift");
        }
        if ((i & 4) != 0) {
            sb.append(" +Alt");
        }
        if ((i & M_WIN) != 0) {
            sb.append(" +Win");
        }
        return sb.length() == 0 ? "" : "（" + sb.substring(1) + "）";
    }

    private String keyName(int i, int i2) {
        switch (i) {
            case M_WIN /* 8 */:
                break;
            case 9:
                break;
            case TouchClient.WHEEL /* 13 */:
                break;
            case 20:
                break;
            case 27:
                break;
            case 32:
                break;
            case 33:
                break;
            case 34:
                break;
            case 35:
                break;
            case 36:
                break;
            case 37:
                break;
            case 38:
                break;
            case 39:
                break;
            case 40:
                break;
            case 45:
                break;
            case 46:
                break;
            case 91:
                break;
            case 106:
                break;
            case 107:
                break;
            case 109:
                break;
            case 110:
                break;
            case 111:
                break;
            case 144:
                break;
            case 160:
            case 161:
                break;
            case 162:
            case 163:
                break;
            case 164:
            case 165:
                break;
            default:
                if (i >= 65 && i <= 90) {
                    break;
                } else if (i >= 48 && i <= 57) {
                    break;
                } else if (i >= 112 && i <= 123) {
                    break;
                } else if (i >= 96 && i <= 105) {
                    break;
                } else {
                    break;
                }
                break;
        }
        return String.valueOf((char) i);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void saveMapping(int i, int i2, boolean z, int i3) {
        String str = i == 24 ? "volup" : "voldown";
        LinkedHashSet linkedHashSet = new LinkedHashSet();
        for (String str2 : this.maps) {
            if (!str2.startsWith(str + "|")) {
                linkedHashSet.add(str2);
            }
        }
        int vk = toVk(i2);
        linkedHashSet.add(str + "|" + vk + "|" + (z ? 1 : 0) + "|" + i3);
        this.maps.clear();
        this.maps.addAll(linkedHashSet);
        Prefs.keymaps(this.act, this.maps);
        this.pickTrigger = -1;
        if (this.host != null) {
            this.host.toast("映射已保存：" + (i == 24 ? "音量+" : "音量-") + " → " + keyName(vk, z ? 1 : 0));
        }
        select(2);
    }

    public boolean handleKey(int i, int i2) {
        if (i != 24 && i != 25) {
            return false;
        }
        if (this.pickTrigger > 0) {
            return true;
        }
        String str = i == 24 ? "volup" : "voldown";
        Iterator<String> it = this.maps.iterator();
        while (it.hasNext()) {
            String[] split = it.next().split("\\|");
            if (split.length >= 4 && str.equals(split[0])) {
                int parseInt = Integer.parseInt(split[1]);
                boolean equals = "1".equals(split[2]);
                int parseInt2 = Integer.parseInt(split[3]);
                if (i2 == 0) {
                    if ((parseInt2 & 2) != 0) {
                        sendKey(113, true, false);
                    }
                    if ((parseInt2 & 1) != 0) {
                        sendKey(59, true, false);
                    }
                    if ((parseInt2 & 4) != 0) {
                        sendKey(57, true, false);
                    }
                    if ((parseInt2 & M_WIN) != 0) {
                        sendKey(117, true, false);
                    }
                    sendVk(parseInt, true, equals);
                } else if (i2 == 1) {
                    sendVk(parseInt, false, equals);
                    if ((parseInt2 & 2) != 0) {
                        sendKey(113, false, false);
                    }
                    if ((parseInt2 & 1) != 0) {
                        sendKey(59, false, false);
                    }
                    if ((parseInt2 & 4) != 0) {
                        sendKey(57, false, false);
                    }
                    if ((parseInt2 & M_WIN) != 0) {
                        sendKey(117, false, false);
                    }
                }
                return true;
            }
        }
        return false;
    }

    private LinearLayout row() {
        LinearLayout linearLayout = new LinearLayout(this.act);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        return linearLayout;
    }

    private TextView tv(String str, float f, int i) {
        TextView textView = new TextView(this.act);
        textView.setText(str);
        textView.setTextSize(f);
        textView.setTextColor(i);
        return textView;
    }

    private TextView cmd(String str, final Runnable runnable) {
        TextView tv = tv(str, 13.0f, Color.parseColor("#EEF2F8"));
        tv.setGravity(17);
        tv.setPadding(dp(4.0f), dp(9.0f), dp(4.0f), dp(9.0f));
        tv.setBackgroundResource(R.drawable.bg_chip);
        tv.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyboardPanel.31
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                runnable.run();
            }
        });
        LinearLayout.LayoutParams lp = lp(0, -2, 1.0f);
        lp.setMargins(dp(2.0f), 0, dp(2.0f), 0);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView chip(String str, int i) {
        TextView tv = tv(str, 13.0f, i);
        tv.setGravity(17);
        tv.setPadding(dp(6.0f), dp(10.0f), dp(6.0f), dp(10.0f));
        tv.setBackgroundResource(R.drawable.bg_chip);
        return tv;
    }

    private LinearLayout.LayoutParams lp(int i, int i2, float f) {
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(i, i2);
        layoutParams.weight = f;
        return layoutParams;
    }

    private int dp(float f) {
        return Math.round(f * this.act.getResources().getDisplayMetrics().density);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showIme() {
        try {
            InputMethodManager inputMethodManager = (InputMethodManager) this.act.getSystemService("input_method");
            if (inputMethodManager == null || this.sysInput == null) {
                return;
            }
            inputMethodManager.showSoftInput(this.sysInput, 1);
        } catch (Throwable th) {
        }
    }

    private void hideIme() {
        try {
            InputMethodManager inputMethodManager = (InputMethodManager) this.act.getSystemService("input_method");
            if (inputMethodManager == null || this.sysInput == null) {
                return;
            }
            inputMethodManager.hideSoftInputFromWindow(this.sysInput.getWindowToken(), 0);
        } catch (Throwable th) {
        }
    }
}
