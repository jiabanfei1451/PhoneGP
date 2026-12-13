package com.phonegp.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.phonegp.app.Keys;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/* loaded from: classes.dex */
public final class ProfileEditorPanel extends FrameLayout {
    private final List<Integer> combo;
    private final List<Boolean> comboExt;
    private boolean comboMode;
    private LinearLayout comboRow;
    private final LinearLayout content;
    private final Context ctx;
    private int curTab;
    private final TextView hint;
    private final Host host;
    private int kbPage;
    private final Keys.Profile profile;
    private final LinearLayout sheet;
    private final TextView[] tabs;
    private static final KD[] ROW_F = {new KD("Esc", 27, false, 1.0f), new KD("F1", 112, false, 1.0f), new KD("F2", 113, false, 1.0f), new KD("F3", 114, false, 1.0f), new KD("F4", 115, false, 1.0f), new KD("F5", 116, false, 1.0f), new KD("F6", 117, false, 1.0f), new KD("F7", 118, false, 1.0f), new KD("F8", 119, false, 1.0f), new KD("F9", 120, false, 1.0f), new KD("F10", 121, false, 1.0f), new KD("F11", 122, false, 1.0f), new KD("F12", 123, false, 1.0f)};
    private static final KD[] ROW_NUM = {new KD("`", 192, false, 1.0f), new KD("1", 49, false, 1.0f), new KD("2", 50, false, 1.0f), new KD("3", 51, false, 1.0f), new KD("4", 52, false, 1.0f), new KD("5", 53, false, 1.0f), new KD("6", 54, false, 1.0f), new KD("7", 55, false, 1.0f), new KD("8", 56, false, 1.0f), new KD("9", 57, false, 1.0f), new KD("0", 48, false, 1.0f), new KD("-", 189, false, 1.0f), new KD("=", 187, false, 1.0f), new KD("←退格", 8, false, 1.6f)};
    private static final KD[] ROW_Q = {new KD("Tab", 9, false, 1.4f), new KD("Q", 81, false, 1.0f), new KD("W", 87, false, 1.0f), new KD("E", 69, false, 1.0f), new KD("R", 82, false, 1.0f), new KD("T", 84, false, 1.0f), new KD("Y", 89, false, 1.0f), new KD("U", 85, false, 1.0f), new KD("I", 73, false, 1.0f), new KD("O", 79, false, 1.0f), new KD("P", 80, false, 1.0f), new KD("[", 219, false, 1.0f), new KD("]", 221, false, 1.0f), new KD("\\", 220, false, 1.2f)};
    private static final KD[] ROW_A = {new KD("Caps", 20, false, 1.7f), new KD("A", 65, false, 1.0f), new KD("S", 83, false, 1.0f), new KD("D", 68, false, 1.0f), new KD("F", 70, false, 1.0f), new KD("G", 71, false, 1.0f), new KD("H", 72, false, 1.0f), new KD("J", 74, false, 1.0f), new KD("K", 75, false, 1.0f), new KD("L", 76, false, 1.0f), new KD(";", 186, false, 1.0f), new KD("'", 222, false, 1.0f), new KD("Enter", 13, false, 2.0f)};
    private static final KD[] ROW_Z = {new KD("Shift", 160, false, 2.2f), new KD("Z", 90, false, 1.0f), new KD("X", 88, false, 1.0f), new KD("C", 67, false, 1.0f), new KD("V", 86, false, 1.0f), new KD("B", 66, false, 1.0f), new KD("N", 78, false, 1.0f), new KD("M", 77, false, 1.0f), new KD(",", 188, false, 1.0f), new KD(".", 190, false, 1.0f), new KD("/", 191, false, 1.0f), new KD("Shift", 161, false, 2.2f)};
    private static final KD[] ROW_MOD = {new KD("Ctrl", 162, false, 1.3f), new KD("Win", 91, false, 1.3f), new KD("Alt", 164, false, 1.3f), new KD("Space", 32, false, 3.0f), new KD("Alt", 165, false, 1.3f), new KD("Win", 92, false, 1.3f), new KD("Menu", 93, false, 1.3f), new KD("Ctrl", 163, false, 1.3f)};
    private static final KD[] ROW_SYS = {new KD("PrtSc", 44, true, 1.0f), new KD("Scroll", 145, true, 1.0f), new KD("Pause", 19, true, 1.0f), new KD("Ins", 45, true, 1.0f), new KD("Home", 36, true, 1.0f), new KD("PgUp", 33, true, 1.0f)};
    private static final KD[] ROW_NAV = {new KD("Del", 46, true, 1.0f), new KD("End", 35, true, 1.0f), new KD("PgDn", 34, true, 1.0f), new KD("↑", 38, true, 1.0f), new KD("←", 37, true, 1.0f), new KD("↓", 40, true, 1.0f), new KD("→", 39, true, 1.0f)};
    private static final KD[] ROW_NP1 = {new KD("Num", 144, true, 1.0f), new KD("/", 111, false, 1.0f), new KD("*", 106, false, 1.0f), new KD("-", 109, false, 1.0f)};
    private static final KD[] ROW_NP2 = {new KD("7", 103, false, 1.0f), new KD("8", 104, false, 1.0f), new KD("9", 105, false, 1.0f), new KD("+", 107, false, 1.0f)};
    private static final KD[] ROW_NP3 = {new KD("4", 100, false, 1.0f), new KD("5", 101, false, 1.0f), new KD("6", 102, false, 1.0f)};
    private static final KD[] ROW_NP4 = {new KD("1", 97, false, 1.0f), new KD("2", 98, false, 1.0f), new KD("3", 99, false, 1.0f)};
    private static final KD[] ROW_NP5 = {new KD("0", 96, false, 1.0f), new KD(".", 110, false, 1.0f), new KD("Enter", 13, false, 2.0f)};

    public interface Host {
        void exitEditor();

        boolean keysHidden();

        void onProfileChanged();

        void setKeysHidden(boolean z);

        void toast(String str);
    }

    private static class KD {
        final boolean ext;
        final String label;
        final int vk;
        final float weight;

        KD(String str, int i, boolean z, float f) {
            this.label = str;
            this.vk = i;
            this.ext = z;
            this.weight = f;
        }
    }

    public ProfileEditorPanel(Context context, Keys.Profile profile, Host host) {
        super(context);
        int i = 4;
        this.tabs = new TextView[4];
        this.curTab = -1;
        this.kbPage = 0;
        this.comboMode = false;
        this.combo = new ArrayList();
        this.comboExt = new ArrayList();
        this.ctx = context;
        this.profile = profile;
        this.host = host;
        setBackgroundColor(-15855338);
        this.sheet = new LinearLayout(context);
        this.sheet.setOrientation(1);
        this.sheet.setBackgroundColor(-15855338);
        this.sheet.setPadding(dp(6.0f), dp(6.0f), dp(6.0f), dp(4.0f));
        addView(this.sheet, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout row = row();
        TextView tv = tv("‹", 26.0f, -1117448);
        int i2 = 17;
        tv.setGravity(17);
        tv.setPadding(dp(14.0f), 0, dp(14.0f), 0);
        tv.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ProfileEditorPanel.this.host.exitEditor();
            }
        });
        row.addView(tv, lp(-2, -2, 0.0f));
        TextView tv2 = tv("编辑方案 · " + profile.name, 15.0f, -1117448);
        tv2.setTypeface(Typeface.DEFAULT_BOLD);
        tv2.setGravity(17);
        row.addView(tv2, lp(0, -2, 1.0f));
        TextView tv3 = tv("完成", 14.0f, -11563521);
        tv3.setPadding(dp(12.0f), dp(6.0f), dp(12.0f), dp(6.0f));
        tv3.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ProfileEditorPanel.this.host.exitEditor();
            }
        });
        row.addView(tv3, lp(-2, -2, 0.0f));
        this.sheet.addView(row, lp(-1, -2, 0.0f));
        this.hint = tv("点击下方按键 添加对应按键 到主屏", 12.0f, -6641992);
        this.hint.setPadding(dp(8.0f), dp(2.0f), dp(8.0f), dp(6.0f));
        this.sheet.addView(this.hint, lp(-1, -2, 0.0f));
        LinearLayout row2 = row();
        String[] strArr = {"主键盘", "鼠标按键与轮盘", "功能键", "按键图层"};
        final int i3 = 0;
        while (i3 < i) {
            TextView tv4 = tv(strArr[i3], 13.0f, -7628886);
            tv4.setGravity(i2);
            tv4.setPadding(dp(4.0f), dp(9.0f), dp(4.0f), dp(9.0f));
            tv4.setBackgroundResource(R.drawable.bg_chip);
            tv4.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.3
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    ProfileEditorPanel.this.select(i3);
                }
            });
            this.tabs[i3] = tv4;
            LinearLayout.LayoutParams lp = lp(0, -2, 1.0f);
            lp.setMargins(dp(2.0f), 0, dp(2.0f), 0);
            row2.addView(tv4, lp);
            i3++;
            i = 4;
            i2 = 17;
        }
        this.sheet.addView(row2, lp(-1, -2, 0.0f));
        ScrollView scrollView = new ScrollView(context);
        scrollView.setFillViewport(false);
        this.content = new LinearLayout(context);
        this.content.setOrientation(1);
        this.content.setPadding(0, dp(4.0f), 0, dp(6.0f));
        scrollView.addView(this.content, new FrameLayout.LayoutParams(-1, -2));
        this.sheet.addView(scrollView, lp(-1, 0, 1.0f));
    }

    public void select(int i) {
        this.curTab = i;
        int i2 = 0;
        while (i2 < 4) {
            boolean z = i2 == i;
            this.tabs[i2].setTextColor(z ? -1 : -7628886);
            this.tabs[i2].setBackgroundResource(z ? R.drawable.bg_primary : R.drawable.bg_chip);
            i2++;
        }
        build();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void build() {
        this.content.removeAllViews();
        if (this.curTab == 3) {
            buildLayers();
            return;
        }
        LinearLayout row = row();
        row.setPadding(0, dp(2.0f), 0, dp(2.0f));
        TextView chip = chip(this.comboMode ? "单个按键" : "● 单个按键", this.comboMode ? -7628886 : -1);
        if (!this.comboMode) {
            chip.setBackgroundResource(R.drawable.bg_primary);
        }
        chip.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.4
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ProfileEditorPanel.this.comboMode = false;
                ProfileEditorPanel.this.combo.clear();
                ProfileEditorPanel.this.comboExt.clear();
                ProfileEditorPanel.this.updateHint();
                ProfileEditorPanel.this.build();
            }
        });
        TextView chip2 = chip(this.comboMode ? "● 组合键" : "组合键", this.comboMode ? -1 : -7628886);
        if (this.comboMode) {
            chip2.setBackgroundResource(R.drawable.bg_primary);
        }
        chip2.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ProfileEditorPanel.this.comboMode = true;
                ProfileEditorPanel.this.combo.clear();
                ProfileEditorPanel.this.comboExt.clear();
                ProfileEditorPanel.this.updateHint();
                ProfileEditorPanel.this.build();
            }
        });
        LinearLayout.LayoutParams lp = lp(0, -2, 1.0f);
        lp.setMargins(0, 0, dp(3.0f), 0);
        row.addView(chip, lp);
        row.addView(chip2, lp(0, -2, 1.0f));
        this.content.addView(row, lp(-1, -2, 0.0f));
        if (this.comboMode) {
            buildComboBar();
        }
        if (this.curTab != 0) {
            if (this.curTab != 1) {
                buildFunction();
                return;
            } else {
                buildMouse();
                return;
            }
        }
        buildKeyboard();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateHint() {
        String str;
        TextView textView = this.hint;
        if (this.comboMode) {
            str = "点击下方按键 添加2~4个对应按键 添加组合键";
        } else {
            str = "点击下方按键 添加对应按键 到主屏";
        }
        textView.setText(str);
        this.hint.setTextColor(this.comboMode ? -11563521 : -6641992);
    }

    private void buildComboBar() {
        TextView chip;
        LinearLayout row = row();
        row.setPadding(0, dp(4.0f), 0, dp(4.0f));
        this.comboRow = row();
        int min = Math.min(4, Math.max(3, this.combo.size() + (this.combo.size() < 4 ? 1 : 0)));
        for (int i = 0; i < min; i++) {
            if (i < this.combo.size()) {
                chip = chip(keyName(this.combo.get(i).intValue()), -1117448);
            } else {
                chip = chip("请添加", -10063744);
                chip.setBackgroundResource(R.drawable.bg_card);
            }
            chip.setPadding(dp(4.0f), dp(10.0f), dp(4.0f), dp(10.0f));
            chip.setTextSize(12.0f);
            LinearLayout.LayoutParams lp = lp(0, -2, 1.0f);
            lp.setMargins(dp(1.0f), 0, dp(1.0f), 0);
            this.comboRow.addView(chip, lp);
        }
        row.addView(this.comboRow, lp(0, -2, 1.0f));
        TextView chip2 = chip("清空", -1117448);
        chip2.setTextSize(12.0f);
        chip2.setPadding(dp(6.0f), dp(9.0f), dp(6.0f), dp(9.0f));
        chip2.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ProfileEditorPanel.this.combo.clear();
                ProfileEditorPanel.this.comboExt.clear();
                ProfileEditorPanel.this.build();
            }
        });
        LinearLayout.LayoutParams lp2 = lp(-2, -2, 0.0f);
        lp2.setMargins(dp(4.0f), 0, 0, 0);
        row.addView(chip2, lp2);
        TextView chip3 = chip("保存", -1);
        chip3.setTextSize(12.0f);
        chip3.setPadding(dp(6.0f), dp(9.0f), dp(6.0f), dp(9.0f));
        chip3.setBackgroundResource(R.drawable.bg_primary);
        chip3.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.7
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ProfileEditorPanel.this.saveCombo();
            }
        });
        LinearLayout.LayoutParams lp3 = lp(-2, -2, 0.0f);
        lp3.setMargins(dp(4.0f), 0, 0, 0);
        row.addView(chip3, lp3);
        this.content.addView(row, lp(-1, -2, 0.0f));
    }

    private void buildKeyboard() {
        LinearLayout row = row();
        row.setPadding(0, dp(4.0f), 0, dp(2.0f));
        row.addView(pageTab("主键区", 0), lp(0, -2, 1.0f));
        LinearLayout.LayoutParams lp = lp(0, -2, 1.0f);
        lp.setMargins(dp(6.0f), 0, 0, 0);
        row.addView(pageTab("控制键 / 数字键", 1), lp);
        this.content.addView(row, lp(-1, -2, 0.0f));
        if (this.kbPage == 0) {
            keyRow(ROW_F, true);
            keyRow(ROW_NUM, true);
            keyRow(ROW_Q, true);
            keyRow(ROW_A, true);
            keyRow(ROW_Z, true);
            keyRow(ROW_MOD, true);
            return;
        }
        keyRow(ROW_SYS, true);
        keyRow(ROW_NAV, true);
        LinearLayout row2 = row();
        row2.addView(buildNpBlock(ROW_NP1), lp(0, -2, 1.0f));
        row2.addView(buildNpBlock(ROW_NP2), lp(0, -2, 1.0f));
        this.content.addView(row2, lp(-1, -2, 0.0f));
        LinearLayout row3 = row();
        row3.addView(buildNpBlock(ROW_NP3), lp(0, -2, 1.0f));
        row3.addView(buildNpBlock(ROW_NP4), lp(0, -2, 1.0f));
        this.content.addView(row3, lp(-1, -2, 0.0f));
        keyRow(ROW_NP5, true);
    }

    private LinearLayout buildNpBlock(KD[] kdArr) {
        LinearLayout linearLayout = new LinearLayout(this.ctx);
        linearLayout.setOrientation(0);
        for (KD kd : kdArr) {
            addKeyBtn(linearLayout, kd, false);
        }
        return linearLayout;
    }

    private TextView pageTab(String str, final int i) {
        TextView chip = chip(str, i == this.kbPage ? -1 : -7628886);
        chip.setBackgroundResource(i == this.kbPage ? R.drawable.bg_primary : R.drawable.bg_chip);
        chip.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.8
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (ProfileEditorPanel.this.kbPage != i) {
                    ProfileEditorPanel.this.kbPage = i;
                    ProfileEditorPanel.this.build();
                }
            }
        });
        return chip;
    }

    private void keyRow(KD[] kdArr, boolean z) {
        LinearLayout row = row();
        for (KD kd : kdArr) {
            addKeyBtn(row, kd, z);
        }
        this.content.addView(row, lp(-1, -2, 0.0f));
    }

    private void addKeyBtn(LinearLayout linearLayout, final KD kd, boolean z) {
        TextView tv = tv(kd.label, kd.label.length() > 3 ? 9.0f : 11.0f, -1117448);
        tv.setGravity(17);
        tv.setSingleLine(true);
        tv.setBackgroundResource(R.drawable.bg_chip);
        tv.setPadding(dp(1.0f), dp(9.0f), dp(1.0f), dp(9.0f));
        tv.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.9
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ProfileEditorPanel.this.onPickKey(kd.label, kd.vk, kd.ext);
            }
        });
        LinearLayout.LayoutParams lp = z ? lp(0, -2, kd.weight) : lp(-2, -2, 0.0f);
        if (!z) {
            lp.width = dp(44.0f);
        }
        lp.setMargins(dp(1.0f), dp(1.0f), dp(1.0f), dp(1.0f));
        linearLayout.addView(tv, lp);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void onPickKey(String str, int i, boolean z) {
        if (this.comboMode) {
            if (this.combo.size() >= 4) {
                this.host.toast("组合键最多 4 个");
                return;
            }
            this.combo.add(Integer.valueOf(i));
            this.comboExt.add(Boolean.valueOf(z));
            build();
            return;
        }
        addKey(str, new int[]{i}, z, 0, 0, 0, 56.0f);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void saveCombo() {
        if (this.combo.size() < 2) {
            this.host.toast("组合键至少要 2 个按键");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < this.combo.size(); i++) {
            if (i > 0) {
                sb.append("+");
            }
            sb.append(keyName(this.combo.get(i).intValue()));
        }
        int size = this.combo.size();
        int[] iArr = new int[size];
        boolean z = false;
        for (int i2 = 0; i2 < size; i2++) {
            iArr[i2] = this.combo.get(i2).intValue();
            z |= this.comboExt.get(i2).booleanValue();
        }
        addKey(sb.toString(), iArr, z, 1, 0, 0, 62.0f);
        this.combo.clear();
        this.comboExt.clear();
        this.comboMode = false;
        updateHint();
        build();
    }

    private void buildMouse() {
        int i;
        TextView tv = tv("摇杆", 12.0f, -6641992);
        tv.setPadding(dp(6.0f), dp(6.0f), 0, dp(2.0f));
        this.content.addView(tv, lp(-1, -2, 0.0f));
        LinearLayout row = row();
        row.addView(stickBtn("WASD 摇杆", 4), lp(0, -2, 1.0f));
        LinearLayout.LayoutParams lp = lp(0, -2, 1.0f);
        lp.setMargins(dp(6.0f), 0, dp(6.0f), 0);
        int i2 = 5;
        row.addView(stickBtn("方向摇杆", 5), lp);
        row.addView(stickBtn("视角摇杆", 6), lp(0, -2, 1.0f));
        this.content.addView(row, lp(-1, -2, 0.0f));
        TextView tv2 = tv("鼠标按键", 12.0f, -6641992);
        tv2.setPadding(dp(6.0f), dp(10.0f), 0, dp(2.0f));
        this.content.addView(tv2, lp(-1, -2, 0.0f));
        String[] strArr = {"左键", "右键", "中键", "上侧键", "下侧键"};
        LinearLayout row2 = row();
        final int i3 = 0;
        while (true) {
            i = -1117448;
            if (i3 >= i2) {
                break;
            }
            final String str = strArr[i3];
            TextView chip = chip(str, -1117448);
            chip.setPadding(dp(2.0f), dp(14.0f), dp(2.0f), dp(14.0f));
            chip.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.10
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    Keys.Key baseKey = ProfileEditorPanel.this.baseKey(str, 2, 56.0f);
                    baseKey.mouseBtn = i3;
                    ProfileEditorPanel.this.commit(baseKey);
                }
            });
            LinearLayout.LayoutParams lp2 = lp(0, -2, 1.0f);
            lp2.setMargins(dp(2.0f), 0, dp(2.0f), 0);
            row2.addView(chip, lp2);
            i3++;
            i2 = 5;
        }
        this.content.addView(row2, lp(-1, -2, 0.0f));
        TextView tv3 = tv("滚轮", 12.0f, -6641992);
        tv3.setPadding(dp(6.0f), dp(10.0f), 0, dp(2.0f));
        this.content.addView(tv3, lp(-1, -2, 0.0f));
        LinearLayout row3 = row();
        String[] strArr2 = {"上滚轮", "下滚轮", "双向滚轮"};
        int i4 = 0;
        while (i4 < 3) {
            final String str2 = strArr2[i4];
            final int i5 = i4 == 0 ? 120 : i4 == 1 ? -120 : 0;
            TextView chip2 = chip(str2, i);
            chip2.setPadding(dp(2.0f), dp(14.0f), dp(2.0f), dp(14.0f));
            chip2.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.11
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    if (i5 == 0) {
                        ProfileEditorPanel.this.host.toast("双向滚轮请用两个单向滚轮代替");
                        return;
                    }
                    Keys.Key baseKey = ProfileEditorPanel.this.baseKey(str2, 3, 56.0f);
                    baseKey.wheel = i5;
                    ProfileEditorPanel.this.commit(baseKey);
                }
            });
            LinearLayout.LayoutParams lp3 = lp(0, -2, 1.0f);
            lp3.setMargins(dp(2.0f), 0, dp(2.0f), 0);
            row3.addView(chip2, lp3);
            i4++;
            i = -1117448;
        }
        this.content.addView(row3, lp(-1, -2, 0.0f));
        TextView tv4 = tv("提示：添加后回到主屏，长按按键可以调大小/透明度/锁定/移动。", 11.0f, -10063744);
        tv4.setPadding(dp(6.0f), dp(10.0f), dp(6.0f), 0);
        this.content.addView(tv4, lp(-1, -2, 0.0f));
    }

    private TextView stickBtn(String str, final int i) {
        TextView chip = chip(str, -1117448);
        chip.setPadding(dp(2.0f), dp(26.0f), dp(2.0f), dp(26.0f));
        chip.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.12
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                String str2;
                ProfileEditorPanel profileEditorPanel = ProfileEditorPanel.this;
                if (i == 4) {
                    str2 = "WASD";
                } else {
                    str2 = i == 5 ? "方向" : "视角";
                }
                Keys.Key baseKey = profileEditorPanel.baseKey(str2, i, 120.0f);
                if (i == 4) {
                    baseKey.vks = new int[]{87, 65, 83, 68};
                }
                ProfileEditorPanel.this.commit(baseKey);
            }
        });
        return chip;
    }

    private void buildFunction() {
        funcCard("视角控制", "添加一个视角摇杆（相对鼠标移动）", new Runnable() { // from class: com.phonegp.app.ProfileEditorPanel.13
            @Override // java.lang.Runnable
            public void run() {
                ProfileEditorPanel.this.commit(ProfileEditorPanel.this.baseKey("视角", 6, 120.0f));
            }
        });
        funcCard("图层切换按键", "选多个图层：按下按顺序切换显示（单层＝开关）", new Runnable() { // from class: com.phonegp.app.ProfileEditorPanel.14
            @Override // java.lang.Runnable
            public void run() {
                ProfileEditorPanel.this.layerSwitchDialog();
            }
        });
        funcCard(this.host.keysHidden() ? "显示所有按键" : "一键隐藏所有按键", "临时隐藏主屏上的虚拟按键，再点一次恢复", new Runnable() { // from class: com.phonegp.app.ProfileEditorPanel.15
            @Override // java.lang.Runnable
            public void run() {
                ProfileEditorPanel.this.host.setKeysHidden(!ProfileEditorPanel.this.host.keysHidden());
                ProfileEditorPanel.this.build();
            }
        });
        funcCard("清空全部按键", "删掉当前图层里所有虚拟按键", new Runnable() { // from class: com.phonegp.app.ProfileEditorPanel.16
            @Override // java.lang.Runnable
            public void run() {
                ProfileEditorPanel.this.profile.keys().clear();
                ProfileEditorPanel.this.host.onProfileChanged();
                ProfileEditorPanel.this.host.toast("已清空");
            }
        });
        funcCard("恢复默认布局", "WASD 摇杆 + 视角摇杆 + 跳跃/攻击", new Runnable() { // from class: com.phonegp.app.ProfileEditorPanel.17
            @Override // java.lang.Runnable
            public void run() {
                Keys.Profile defaultProfile = Keys.defaultProfile();
                ProfileEditorPanel.this.profile.keys().clear();
                Iterator<Keys.Key> it = defaultProfile.keys().iterator();
                while (it.hasNext()) {
                    ProfileEditorPanel.this.profile.keys().add(it.next().copy());
                }
                ProfileEditorPanel.this.host.onProfileChanged();
                ProfileEditorPanel.this.host.toast("已恢复默认");
            }
        });
        TextView tv = tv("当前图层的按键（点一行改名）", 12.0f, -7628886);
        tv.setPadding(dp(6.0f), dp(10.0f), 0, dp(2.0f));
        this.content.addView(tv, lp(-1, -2, 0.0f));
        float f = 8.0f;
        if (this.profile.keys().isEmpty()) {
            TextView tv2 = tv("这一层还没有按键", 12.0f, -10063744);
            tv2.setPadding(dp(8.0f), dp(8.0f), 0, dp(4.0f));
            this.content.addView(tv2, lp(-1, -2, 0.0f));
        }
        for (final Keys.Key key : this.profile.keys()) {
            LinearLayout linearLayout = new LinearLayout(this.ctx);
            linearLayout.setOrientation(0);
            linearLayout.setGravity(16);
            linearLayout.setBackgroundResource(R.drawable.bg_chip);
            linearLayout.setPadding(dp(12.0f), dp(9.0f), dp(f), dp(9.0f));
            TextView tv3 = tv((key.label == null || key.label.isEmpty()) ? "（未命名）" : key.label, 14.0f, -1117448);
            tv3.setSingleLine(true);
            tv3.setEllipsize(TextUtils.TruncateAt.END);
            linearLayout.addView(tv3, lp(0, -2, 1.0f));
            TextView tv4 = tv("改名", 12.0f, -11563521);
            tv4.setPadding(dp(10.0f), dp(4.0f), dp(10.0f), dp(4.0f));
            tv4.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.18
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    ProfileEditorPanel.this.renameKeyDialog(key);
                }
            });
            linearLayout.addView(tv4, lp(-2, -2, 0.0f));
            TextView tv5 = tv("删除", 12.0f, -33925);
            tv5.setPadding(dp(10.0f), dp(4.0f), dp(6.0f), dp(4.0f));
            tv5.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.19
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    ProfileEditorPanel.this.profile.keys().remove(key);
                    ProfileEditorPanel.this.host.onProfileChanged();
                    ProfileEditorPanel.this.build();
                }
            });
            linearLayout.addView(tv5, lp(-2, -2, 0.0f));
            linearLayout.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.20
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    ProfileEditorPanel.this.renameKeyDialog(key);
                }
            });
            LinearLayout.LayoutParams lp = lp(-1, -2, 0.0f);
            lp.setMargins(0, dp(2.0f), 0, dp(2.0f));
            this.content.addView(linearLayout, lp);
            f = 8.0f;
        }
        TextView tv6 = tv("长按主屏上的按键可以编辑大小、透明度、锁定和移动。", 11.0f, -10063744);
        tv6.setPadding(dp(6.0f), dp(10.0f), dp(6.0f), 0);
        this.content.addView(tv6, lp(-1, -2, 0.0f));
    }

    private void funcCard(String str, String str2, final Runnable runnable) {
        LinearLayout linearLayout = new LinearLayout(this.ctx);
        linearLayout.setOrientation(1);
        linearLayout.setBackgroundResource(R.drawable.bg_card);
        linearLayout.setPadding(dp(12.0f), dp(10.0f), dp(12.0f), dp(10.0f));
        linearLayout.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.21
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                runnable.run();
            }
        });
        linearLayout.addView(tv(str, 14.0f, -1117448), lp(-1, -2, 0.0f));
        TextView tv = tv(str2, 11.0f, -6641992);
        tv.setPadding(0, dp(2.0f), 0, 0);
        linearLayout.addView(tv, lp(-1, -2, 0.0f));
        LinearLayout.LayoutParams lp = lp(-1, -2, 0.0f);
        lp.setMargins(0, dp(4.0f), 0, dp(4.0f));
        this.content.addView(linearLayout, lp);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void renameKeyDialog(Keys.Key key) {
        KeyPropsDialog.rename(this.ctx, key, new Runnable() { // from class: com.phonegp.app.ProfileEditorPanel.22
            @Override // java.lang.Runnable
            public void run() {
                ProfileEditorPanel.this.host.onProfileChanged();
                ProfileEditorPanel.this.build();
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void layerSwitchDialog() {
        final List<Keys.Layer> list = this.profile.layers;
        if (list.size() < 2) {
            this.host.toast("先新建至少 2 个图层，再来添加切换按键");
            return;
        }
        String[] strArr = new String[list.size()];
        final boolean[] zArr = new boolean[list.size()];
        for (int i = 0; i < list.size(); i++) {
            strArr[i] = list.get(i).name + "（" + list.get(i).keys.size() + " 键）";
            zArr[i] = true;
        }
        new AlertDialog.Builder(this.ctx).setTitle("选择要切换的图层（可多选）").setMultiChoiceItems(strArr, zArr, new DialogInterface.OnMultiChoiceClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.24
            @Override // android.content.DialogInterface.OnMultiChoiceClickListener
            public void onClick(DialogInterface dialogInterface, int i2, boolean z) {
                zArr[i2] = z;
            }
        }).setNegativeButton("取消", (DialogInterface.OnClickListener) null).setPositiveButton("添加按键", new DialogInterface.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.23
            @Override // android.content.DialogInterface.OnClickListener
            public void onClick(DialogInterface dialogInterface, int i2) {
                ArrayList arrayList = new ArrayList();
                for (int i3 = 0; i3 < list.size(); i3++) {
                    if (zArr[i3]) {
                        arrayList.add(((Keys.Layer) list.get(i3)).id);
                    }
                }
                if (arrayList.isEmpty()) {
                    ProfileEditorPanel.this.host.toast("至少要选一个图层");
                    return;
                }
                Keys.Key baseKey = ProfileEditorPanel.this.baseKey(arrayList.size() == 1 ? "图层开关" : "切换图层", 7, 62.0f);
                baseKey.layers = (String[]) arrayList.toArray(new String[0]);
                ProfileEditorPanel.this.commit(baseKey);
            }
        }).show();
    }

    private void buildLayers() {
        this.hint.setText("图层可分别启用/禁用；新加的按键只会进入当前图层");
        final Keys.Layer layer = this.profile.layer();
        LinearLayout linearLayout = new LinearLayout(this.ctx);
        int i = 1;
        linearLayout.setOrientation(1);
        linearLayout.setBackgroundResource(R.drawable.bg_card);
        float f = 14.0f;
        float f2 = 12.0f;
        linearLayout.setPadding(dp(14.0f), dp(12.0f), dp(14.0f), dp(12.0f));
        linearLayout.addView(tv("按键图层 · " + layer.name, 15.0f, -1117448), lp(-1, -2, 0.0f));
        TextView tv = tv(layer.enabled ? "图层已启动，主屏会显示并响应这一层的按键" : "图层已禁用，主屏不显示也不响应这一层的按键", 11.0f, -6641992);
        float f3 = 8.0f;
        tv.setPadding(0, dp(3.0f), 0, dp(8.0f));
        linearLayout.addView(tv, lp(-1, -2, 0.0f));
        TextView tv2 = tv(layer.enabled ? "禁用图层" : "启动图层", 15.0f, -1);
        tv2.setGravity(17);
        tv2.setPadding(0, dp(11.0f), 0, dp(11.0f));
        tv2.setBackgroundResource(layer.enabled ? R.drawable.bg_chip : R.drawable.bg_primary);
        tv2.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.25
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                StringBuilder sb;
                String str;
                layer.enabled = !layer.enabled;
                ProfileEditorPanel.this.host.onProfileChanged();
                Host host = ProfileEditorPanel.this.host;
                if (layer.enabled) {
                    sb = new StringBuilder();
                    str = "已启动图层：";
                } else {
                    sb = new StringBuilder();
                    str = "已禁用图层：";
                }
                host.toast(sb.append(str).append(layer.name).toString());
                ProfileEditorPanel.this.build();
            }
        });
        linearLayout.addView(tv2, lp(-1, -2, 0.0f));
        LinearLayout.LayoutParams lp = lp(-1, -2, 0.0f);
        lp.setMargins(0, dp(6.0f), 0, dp(6.0f));
        this.content.addView(linearLayout, lp);
        TextView tv3 = tv("全部图层（" + this.profile.layers.size() + "）", 12.0f, -7628886);
        tv3.setPadding(dp(4.0f), dp(6.0f), dp(4.0f), dp(4.0f));
        this.content.addView(tv3, lp(-1, -2, 0.0f));
        final int i2 = 0;
        while (i2 < this.profile.layers.size()) {
            final Keys.Layer layer2 = this.profile.layers.get(i2);
            LinearLayout linearLayout2 = new LinearLayout(this.ctx);
            linearLayout2.setOrientation(0);
            linearLayout2.setGravity(16);
            linearLayout2.setBackgroundResource(i2 == this.profile.active ? R.drawable.bg_card : R.drawable.bg_chip);
            linearLayout2.setPadding(dp(f2), dp(10.0f), dp(f3), dp(10.0f));
            LinearLayout linearLayout3 = new LinearLayout(this.ctx);
            linearLayout3.setOrientation(i);
            linearLayout3.addView(tv(layer2.name + (i2 == this.profile.active ? "  ·  当前" : ""), f, i2 == this.profile.active ? -1 : -1117448), lp(-1, -2, 0.0f));
            TextView tv4 = tv(layer2.keys.size() + " 个按键 · " + (layer2.enabled ? "已启动" : "已禁用"), 11.0f, -6641992);
            tv4.setPadding(0, dp(2.0f), 0, 0);
            linearLayout3.addView(tv4, lp(-1, -2, 0.0f));
            LinearLayout.LayoutParams lp2 = lp(0, -2, 1.0f);
            lp2.setMargins(0, 0, dp(8.0f), 0);
            linearLayout2.addView(linearLayout3, lp2);
            TextView tv5 = tv(layer2.enabled ? "启用" : "禁用", 12.0f, layer2.enabled ? -11563521 : -7628886);
            tv5.setPadding(dp(10.0f), dp(6.0f), dp(10.0f), dp(6.0f));
            tv5.setBackgroundResource(layer2.enabled ? R.drawable.bg_primary : R.drawable.bg_chip);
            tv5.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.26
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    layer2.enabled = !layer2.enabled;
                    if (layer2.enabled) {
                        ProfileEditorPanel.this.profile.active = i2;
                    }
                    ProfileEditorPanel.this.host.onProfileChanged();
                    ProfileEditorPanel.this.build();
                }
            });
            linearLayout2.addView(tv5, lp(-2, -2, 0.0f));
            linearLayout2.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.27
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    ProfileEditorPanel.this.profile.active = i2;
                    ProfileEditorPanel.this.host.onProfileChanged();
                    ProfileEditorPanel.this.build();
                }
            });
            LinearLayout.LayoutParams lp3 = lp(-1, -2, 0.0f);
            lp3.setMargins(0, dp(2.0f), 0, dp(2.0f));
            this.content.addView(linearLayout2, lp3);
            i2++;
            i = 1;
            f = 14.0f;
            f2 = 12.0f;
            f3 = 8.0f;
        }
        LinearLayout row = row();
        TextView chip = chip("＋ 新建图层", -1);
        chip.setBackgroundResource(R.drawable.bg_primary);
        chip.setGravity(17);
        chip.setPadding(0, dp(10.0f), 0, dp(10.0f));
        chip.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.28
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ProfileEditorPanel.this.newLayerDialog();
            }
        });
        TextView chip2 = chip("重命名", -1117448);
        chip2.setGravity(17);
        chip2.setPadding(0, dp(10.0f), 0, dp(10.0f));
        chip2.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.29
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ProfileEditorPanel.this.renameLayerDialog(ProfileEditorPanel.this.profile.layer());
            }
        });
        LinearLayout.LayoutParams lp4 = lp(0, -2, 1.6f);
        lp4.setMargins(0, dp(4.0f), dp(3.0f), 0);
        row.addView(chip, lp4);
        row.addView(chip2, lp(0, -2, 1.0f));
        this.content.addView(row, lp(-1, -2, 0.0f));
        TextView tv6 = tv("删除当前图层", 13.0f, -38037);
        tv6.setGravity(17);
        tv6.setPadding(0, dp(12.0f), 0, dp(8.0f));
        tv6.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.30
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                ProfileEditorPanel.this.deleteLayerDialog(ProfileEditorPanel.this.profile.layer());
            }
        });
        this.content.addView(tv6, lp(-1, -2, 0.0f));
        TextView tv7 = tv("提示：每个图层是一套独立的虚拟按键；主屏只显示已启用的图层，触摸也只响应已启用的图层。", 11.0f, -10063744);
        tv7.setPadding(dp(6.0f), dp(6.0f), dp(6.0f), 0);
        this.content.addView(tv7, lp(-1, -2, 0.0f));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void newLayerDialog() {
        final EditText editText = new EditText(this.ctx);
        editText.setHint("图层名称");
        editText.setText("图层 " + (this.profile.layers.size() + 1));
        editText.setTextColor(-1);
        editText.setHintTextColor(-7628886);
        editText.setSingleLine(true);
        new AlertDialog.Builder(this.ctx).setTitle("新建图层").setView(editText).setNegativeButton("取消", (DialogInterface.OnClickListener) null).setPositiveButton("创建", new DialogInterface.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.31
            @Override // android.content.DialogInterface.OnClickListener
            public void onClick(DialogInterface dialogInterface, int i) {
                String trim = editText.getText().toString().trim();
                if (trim.isEmpty()) {
                    trim = "图层 " + (ProfileEditorPanel.this.profile.layers.size() + 1);
                }
                Keys.Layer layer = new Keys.Layer();
                layer.id = "L" + System.nanoTime();
                layer.name = trim;
                ProfileEditorPanel.this.profile.layers.add(layer);
                ProfileEditorPanel.this.profile.active = ProfileEditorPanel.this.profile.layers.size() - 1;
                ProfileEditorPanel.this.host.onProfileChanged();
                ProfileEditorPanel.this.host.toast("已新建图层：" + trim);
                ProfileEditorPanel.this.build();
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void renameLayerDialog(final Keys.Layer layer) {
        final EditText editText = new EditText(this.ctx);
        editText.setText(layer.name);
        editText.setTextColor(-1);
        editText.setSingleLine(true);
        new AlertDialog.Builder(this.ctx).setTitle("重命名图层").setView(editText).setNegativeButton("取消", (DialogInterface.OnClickListener) null).setPositiveButton("保存", new DialogInterface.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.32
            @Override // android.content.DialogInterface.OnClickListener
            public void onClick(DialogInterface dialogInterface, int i) {
                String trim = editText.getText().toString().trim();
                if (!trim.isEmpty()) {
                    layer.name = trim;
                }
                ProfileEditorPanel.this.host.onProfileChanged();
                ProfileEditorPanel.this.build();
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void deleteLayerDialog(final Keys.Layer layer) {
        if (this.profile.layers.size() <= 1) {
            this.host.toast("至少要保留一个图层");
        } else {
            new AlertDialog.Builder(this.ctx).setTitle("删除图层").setMessage("删除「" + layer.name + "」及其中的 " + layer.keys.size() + " 个按键？").setNegativeButton("取消", (DialogInterface.OnClickListener) null).setPositiveButton("删除", new DialogInterface.OnClickListener() { // from class: com.phonegp.app.ProfileEditorPanel.33
                @Override // android.content.DialogInterface.OnClickListener
                public void onClick(DialogInterface dialogInterface, int i) {
                    ProfileEditorPanel.this.profile.layers.remove(layer);
                    if (ProfileEditorPanel.this.profile.active >= ProfileEditorPanel.this.profile.layers.size()) {
                        ProfileEditorPanel.this.profile.active = ProfileEditorPanel.this.profile.layers.size() - 1;
                    }
                    ProfileEditorPanel.this.host.onProfileChanged();
                    ProfileEditorPanel.this.host.toast("已删除图层");
                    ProfileEditorPanel.this.build();
                }
            }).show();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public Keys.Key baseKey(String str, int i, float f) {
        Keys.Key key = new Keys.Key();
        key.id = "k" + System.nanoTime();
        key.label = str;
        key.kind = i;
        key.size = f;
        int size = this.profile.keys().size();
        key.x = (((size % 3) - 1) * 0.09f) + 0.5f;
        key.y = (((size / 3) % 4) * 0.1f) + 0.42f;
        if (key.x < 0.08f) {
            key.x = 0.08f;
        }
        if (key.x > 0.92f) {
            key.x = 0.92f;
        }
        return key;
    }

    private void addKey(String str, int[] iArr, boolean z, int i, int i2, int i3, float f) {
        Keys.Key baseKey = baseKey(str, i, f);
        baseKey.vks = iArr;
        baseKey.ext = z;
        baseKey.mouseBtn = i2;
        baseKey.wheel = i3;
        commit(baseKey);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void commit(Keys.Key key) {
        this.profile.keys().add(key);
        this.host.onProfileChanged();
        this.host.toast("已添加：" + key.label);
    }

    static String keyName(int i) {
        switch (i) {
            case 8:
                return "Bksp";
            case 9:
                return "Tab";
            case TouchClient.WHEEL /* 13 */:
                return "Enter";
            case 20:
                return "Caps";
            case 27:
                return "Esc";
            case 32:
                return "Space";
            case 33:
                return "PgUp";
            case 34:
                return "PgDn";
            case 35:
                return "End";
            case 36:
                return "Home";
            case 37:
                return "←";
            case 38:
                return "↑";
            case 39:
                return "→";
            case 40:
                return "↓";
            case 45:
                return "Ins";
            case 46:
                return "Del";
            case 91:
            case 92:
                return "Win";
            case 144:
                return "Num";
            case 160:
            case 161:
                return "Shift";
            case 162:
            case 163:
                return "Ctrl";
            case 164:
            case 165:
                return "Alt";
            default:
                if (i >= 65 && i <= 90) {
                    return String.valueOf((char) i);
                }
                if (i >= 48 && i <= 57) {
                    return String.valueOf((char) i);
                }
                if (i >= 112 && i <= 123) {
                    return "F" + ((i - 112) + 1);
                }
                if (i >= 96 && i <= 105) {
                    return "小" + (i - 96);
                }
                return "VK" + Integer.toHexString(i).toUpperCase();
        }
    }

    private LinearLayout row() {
        LinearLayout linearLayout = new LinearLayout(this.ctx);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        return linearLayout;
    }

    private TextView tv(String str, float f, int i) {
        TextView textView = new TextView(this.ctx);
        textView.setText(str);
        textView.setTextSize(f);
        textView.setTextColor(i);
        return textView;
    }

    private TextView chip(String str, int i) {
        TextView tv = tv(str, 13.0f, i);
        tv.setGravity(17);
        tv.setPadding(dp(6.0f), dp(9.0f), dp(6.0f), dp(9.0f));
        tv.setBackgroundResource(R.drawable.bg_chip);
        return tv;
    }

    private LinearLayout.LayoutParams lp(int i, int i2, float f) {
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(i, i2);
        layoutParams.weight = f;
        return layoutParams;
    }

    private int dp(float f) {
        return Math.round(f * this.ctx.getResources().getDisplayMetrics().density);
    }
}
