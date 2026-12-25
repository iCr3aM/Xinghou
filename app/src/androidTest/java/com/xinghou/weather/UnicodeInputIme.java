package com.xinghou.weather;

import android.inputmethodservice.InputMethodService;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;

/**
 * 仅测试 APK 内的最小输入法：通过广播提交任意 Unicode 文本，供 C13 实机验收输入中文搜索词。
 * 用 Java 实现以避免测试 APK 未打包 kotlin-stdlib 时出现 Intrinsics 类缺失。
 */
public class UnicodeInputIme extends InputMethodService {
    private static final String TAG = "UnicodeInputIme";

    static volatile UnicodeInputIme active;

    @Override
    public View onCreateInputView() {
        return new FrameLayout(this);
    }

    @Override
    public void onStartInput(EditorInfo info, boolean restarting) {
        super.onStartInput(info, restarting);
        active = this;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        active = this;
        Log.i(TAG, "onStartInputView connection=" + (getCurrentInputConnection() != null));
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        if (active == this) {
            active = null;
        }
        super.onFinishInputView(finishingInput);
    }

    public void commitText(String text) {
        if (getCurrentInputConnection() != null) {
            getCurrentInputConnection().commitText(text, 1);
        }
    }
}
