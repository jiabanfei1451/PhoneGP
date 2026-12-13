package com.phonegp.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import com.phonegp.app.Keys;

/* loaded from: classes.dex */
public final class KeyPropsDialog {

    private interface F {
        void run(float f);
    }

    public interface Host {
        void onKeyChanged();

        void onKeyDeleted(Keys.Key key);
    }

    public static void show(final Context context, final Keys.Key key, final Host host) {
        final AlertDialog[] alertDialogArr = new AlertDialog[1];
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(dp(context, 18.0f), dp(context, 14.0f), dp(context, 18.0f), dp(context, 12.0f));
        linearLayout.setBackgroundColor(-14933975);
        final TextView tv = tv(context, "按键：" + key.label, 16.0f, -1117448, true);
        linearLayout.addView(tv, lp(-1, -2, 0.0f));
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.setPadding(dp(context, 10.0f), dp(context, 9.0f), dp(context, 10.0f), dp(context, 9.0f));
        linearLayout2.setBackgroundResource(R.drawable.bg_chip);
        linearLayout2.addView(tv(context, "名称", 12.0f, -6641992, false), lp(-2, -2, 0.0f));
        final TextView tv2 = tv(context, key.label == null ? "" : key.label, 14.0f, -1117448, false);
        tv2.setSingleLine(true);
        tv2.setEllipsize(TextUtils.TruncateAt.END);
        tv2.setPadding(dp(context, 10.0f), 0, dp(context, 10.0f), 0);
        linearLayout2.addView(tv2, lp(0, -2, 1.0f));
        linearLayout2.addView(tv(context, "改名 ›", 13.0f, -11563521, false), lp(-2, -2, 0.0f));
        linearLayout2.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyPropsDialog.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                KeyPropsDialog.renameDialog(context, key, tv, tv2, host);
            }
        });
        LinearLayout.LayoutParams lp = lp(-1, -2, 0.0f);
        lp.setMargins(0, dp(context, 8.0f), 0, 0);
        linearLayout.addView(linearLayout2, lp);
        linearLayout.addView(slider(context, "按键大小", 20, 200, (int) key.size, new F() { // from class: com.phonegp.app.KeyPropsDialog.2
            @Override // com.phonegp.app.KeyPropsDialog.F
            public void run(float f) {
                key.size = f;
                host.onKeyChanged();
            }
        }));
        linearLayout.addView(slider(context, "不透明度", 20, 100, (int) (key.ka * 100.0f), new F() { // from class: com.phonegp.app.KeyPropsDialog.3
            @Override // com.phonegp.app.KeyPropsDialog.F
            public void run(float f) {
                key.ka = f / 100.0f;
                host.onKeyChanged();
            }
        }));
        LinearLayout linearLayout3 = new LinearLayout(context);
        linearLayout3.setOrientation(0);
        linearLayout3.setGravity(16);
        linearLayout3.setPadding(0, dp(context, 8.0f), 0, dp(context, 8.0f));
        linearLayout3.addView(tv(context, "按下后锁定（编辑时不可拖动）", 13.0f, -3287324, false), lp(0, -2, 1.0f));
        Switch r2 = new Switch(context);
        r2.setChecked(key.locked);
        r2.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.phonegp.app.KeyPropsDialog.4
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                key.locked = z;
                host.onKeyChanged();
            }
        });
        linearLayout3.addView(r2, lp(-2, -2, 0.0f));
        linearLayout.addView(linearLayout3, lp(-1, -2, 0.0f));
        LinearLayout linearLayout4 = new LinearLayout(context);
        linearLayout4.setOrientation(0);
        linearLayout4.setPadding(0, dp(context, 10.0f), 0, 0);
        TextView tv3 = tv(context, "删除", 14.0f, -33925, false);
        tv3.setGravity(17);
        tv3.setPadding(dp(context, 10.0f), dp(context, 11.0f), dp(context, 10.0f), dp(context, 11.0f));
        tv3.setBackgroundResource(R.drawable.bg_chip);
        tv3.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyPropsDialog.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                host.onKeyDeleted(key);
                if (alertDialogArr[0] != null) {
                    alertDialogArr[0].dismiss();
                }
            }
        });
        linearLayout4.addView(tv3, lp(0, -2, 1.0f));
        TextView tv4 = tv(context, "完成", 14.0f, -1, false);
        tv4.setGravity(17);
        tv4.setPadding(dp(context, 10.0f), dp(context, 11.0f), dp(context, 10.0f), dp(context, 11.0f));
        tv4.setBackgroundResource(R.drawable.bg_primary);
        tv4.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyPropsDialog.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (alertDialogArr[0] != null) {
                    alertDialogArr[0].dismiss();
                }
            }
        });
        LinearLayout.LayoutParams lp2 = lp(0, -2, 1.0f);
        lp2.setMargins(dp(context, 8.0f), 0, 0, 0);
        linearLayout4.addView(tv4, lp2);
        linearLayout.addView(linearLayout4, lp(-1, -2, 0.0f));
        alertDialogArr[0] = new AlertDialog.Builder(context).setView(linearLayout).create();
        if (alertDialogArr[0].getWindow() != null) {
            alertDialogArr[0].getWindow().setBackgroundDrawable(new ColorDrawable(-14933975));
            alertDialogArr[0].getWindow().setGravity(80);
            alertDialogArr[0].getWindow().setSoftInputMode(16);
        }
        alertDialogArr[0].show();
    }

    public static void rename(final Context context, final Keys.Key key, final Runnable runnable) {
        final EditText editText = new EditText(context);
        editText.setText(key.label == null ? "" : key.label);
        editText.setSelection(editText.getText().length());
        editText.setSingleLine(true);
        editText.setTextSize(16.0f);
        editText.setTextColor(-1);
        editText.setHint("输入按键名称");
        editText.setHintTextColor(-7628886);
        editText.setBackgroundResource(R.drawable.bg_chip);
        editText.setPadding(dp(context, 14.0f), dp(context, 11.0f), dp(context, 14.0f), dp(context, 11.0f));
        editText.setImeOptions(268435462);
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(dp(context, 18.0f), dp(context, 16.0f), dp(context, 18.0f), dp(context, 14.0f));
        linearLayout.setBackgroundColor(-14933975);
        linearLayout.addView(tv(context, "按键名称", 16.0f, -1117448, true), lp(-1, -2, 0.0f));
        LinearLayout.LayoutParams lp = lp(-1, -2, 0.0f);
        lp.setMargins(0, dp(context, 12.0f), 0, 0);
        linearLayout.addView(editText, lp);
        final AlertDialog create = new AlertDialog.Builder(context).setView(linearLayout).create();
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(0);
        linearLayout2.setPadding(0, dp(context, 12.0f), 0, 0);
        TextView tv = tv(context, "取消", 14.0f, -3287324, false);
        tv.setGravity(17);
        tv.setPadding(dp(context, 10.0f), dp(context, 11.0f), dp(context, 10.0f), dp(context, 11.0f));
        tv.setBackgroundResource(R.drawable.bg_chip);
        tv.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyPropsDialog.7
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                create.dismiss();
            }
        });
        linearLayout2.addView(tv, lp(0, -2, 1.0f));
        TextView tv2 = tv(context, "保存", 14.0f, -1, false);
        tv2.setGravity(17);
        tv2.setPadding(dp(context, 10.0f), dp(context, 11.0f), dp(context, 10.0f), dp(context, 11.0f));
        tv2.setBackgroundResource(R.drawable.bg_primary);
        tv2.setOnClickListener(new View.OnClickListener() { // from class: com.phonegp.app.KeyPropsDialog.8
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                String trim = editText.getText().toString().trim();
                if (!trim.isEmpty()) {
                    key.label = trim;
                }
                create.dismiss();
                if (runnable != null) {
                    runnable.run();
                }
            }
        });
        LinearLayout.LayoutParams lp2 = lp(0, -2, 1.0f);
        lp2.setMargins(dp(context, 8.0f), 0, 0, 0);
        linearLayout2.addView(tv2, lp2);
        linearLayout.addView(linearLayout2, lp(-1, -2, 0.0f));
        if (create.getWindow() != null) {
            create.getWindow().setBackgroundDrawable(new ColorDrawable(-14933975));
            create.getWindow().setGravity(17);
            create.getWindow().setSoftInputMode(32);
        }
        create.setOnShowListener(new DialogInterface.OnShowListener() { // from class: com.phonegp.app.KeyPropsDialog.9
            @Override // android.content.DialogInterface.OnShowListener
            public void onShow(DialogInterface dialogInterface) {
                if (create.getWindow() != null) {
                    create.getWindow().setLayout((int) (context.getResources().getDisplayMetrics().widthPixels * 0.62f), -2);
                }
                editText.requestFocus();
                editText.postDelayed(new Runnable() { // from class: com.phonegp.app.KeyPropsDialog.9.1
                    @Override // java.lang.Runnable
                    public void run() {
                        InputMethodManager inputMethodManager = (InputMethodManager) context.getSystemService("input_method");
                        if (inputMethodManager != null) {
                            inputMethodManager.showSoftInput(editText, 0);
                        }
                    }
                }, 150L);
            }
        });
        create.show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void renameDialog(Context context, final Keys.Key key, final TextView textView, final TextView textView2, final Host host) {
        rename(context, key, new Runnable() { // from class: com.phonegp.app.KeyPropsDialog.10
            @Override // java.lang.Runnable
            public void run() {
                textView.setText("按键：" + key.label);
                textView2.setText(key.label);
                host.onKeyChanged();
            }
        });
    }

    private static View slider(Context context, String str, final int i, int i2, int i3, final F f) {
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(0, dp(context, 8.0f), 0, 0);
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.addView(tv(context, str, 12.0f, -6641992, false), lp(0, -2, 1.0f));
        final TextView tv = tv(context, String.valueOf(i3), 12.0f, -1117448, false);
        linearLayout2.addView(tv, lp(-2, -2, 0.0f));
        linearLayout.addView(linearLayout2, lp(-1, -2, 0.0f));
        SeekBar seekBar = new SeekBar(context);
        int i4 = i2 - i;
        seekBar.setMax(i4);
        seekBar.setProgress(Math.max(0, Math.min(i4, i3 - i)));
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.phonegp.app.KeyPropsDialog.11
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
        linearLayout.addView(seekBar, lp(-1, -2, 0.0f));
        return linearLayout;
    }

    private static TextView tv(Context context, String str, float f, int i, boolean z) {
        TextView textView = new TextView(context);
        textView.setText(str);
        textView.setTextSize(f);
        textView.setTextColor(i);
        if (z) {
            textView.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return textView;
    }

    private static LinearLayout.LayoutParams lp(int i, int i2, float f) {
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(i, i2);
        layoutParams.weight = f;
        return layoutParams;
    }

    private static int dp(Context context, float f) {
        return Math.round(f * context.getResources().getDisplayMetrics().density);
    }
}



