package com.limelight;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import java.util.Arrays;
import java.util.List;

public class KeyboardAccessibilityService extends AccessibilityService {
    public static volatile boolean isServiceConnected = false;

    //不屏蔽的按键列表
    private final static List BLACKLIST_KEYS = Arrays.asList(
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_POWER
    );

    @Override
    public boolean onKeyEvent(KeyEvent event) {
        int action = event.getAction();
        int keyCode = event.getKeyCode();
//        Toast.makeText(getApplicationContext(),"scancode:"+event.getScanCode()+",code:"+event.getKeyCode(),Toast.LENGTH_LONG).show();
        Game game = Game.instance;
        if (game != null
                && game.connected
                && game.hasWindowFocus()
                && !BLACKLIST_KEYS.contains(keyCode)) {
            KeyEvent dispatchEvent = event;
            if (event.getScanCode() == 1 && keyCode != KeyEvent.KEYCODE_ESCAPE) {
                dispatchEvent = new KeyEvent(
                        event.getDownTime(),
                        event.getEventTime(),
                        action,
                        KeyEvent.KEYCODE_ESCAPE,
                        event.getRepeatCount(),
                        event.getMetaState(),
                        event.getDeviceId(),
                        event.getScanCode(),
                        event.getFlags(),
                        event.getSource()
                );
            }
            if (action == KeyEvent.ACTION_DOWN) {
                return game.handleKeyDown(dispatchEvent);
            } else if (action == KeyEvent.ACTION_UP) {
                return game.handleKeyUp(dispatchEvent);
            }
        }

        return super.onKeyEvent(event);
    }

    @Override
    public void onServiceConnected() {
        isServiceConnected = true;
        LimeLog.info("Keyboard service is connected");
        AccessibilityServiceInfo info = getServiceInfo();
        if (info != null) {
            info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
            setServiceInfo(info);
        }
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        isServiceConnected = false;
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent accessibilityEvent) {
//        LimeLog.info("onAccessibilityEvent:"+accessibilityEvent.toString());
    }
    @Override
    public void onInterrupt() {

    }

}