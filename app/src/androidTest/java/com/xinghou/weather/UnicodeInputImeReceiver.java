package com.xinghou.weather;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** 测试输入法广播接收器：adb shell am broadcast -n <testPkg>/com.xinghou.weather.UnicodeInputImeReceiver --es text <内容>。 */
public class UnicodeInputImeReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String text = intent.getStringExtra("text");
        Log.i("UnicodeInputIme", "onReceive text=" + text + " active=" + (UnicodeInputIme.active != null));
        if (text != null && UnicodeInputIme.active != null) {
            UnicodeInputIme.active.commitText(text);
        }
    }
}
