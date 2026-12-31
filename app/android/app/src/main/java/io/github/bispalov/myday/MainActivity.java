package io.github.bispalov.myday;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.WindowManager;
import android.webkit.WebView;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    private long alarmAt;
    private boolean overLock;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        registerPlugin(MyDayNativePlugin.class);
        alarm(getIntent());
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        // «Назад»: вирішує сам застосунок (appBack у index.html); на головному екрані — згорнути
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                WebView wv = getBridge() != null ? getBridge().getWebView() : null;
                if (wv == null) { moveTaskToBack(true); return; }
                wv.evaluateJavascript("(window.appBack&&appBack())?'1':'0'", v -> {
                    if (!"\"1\"".equals(v)) moveTaskToBack(true);
                });
            }
        });
    }

    @Override
    protected void onNewIntent(Intent i) {
        alarm(i);
        super.onNewIntent(i);
    }

    /** Відкрито нагадуванням: показати екран поверх блокування і ввімкнути його. */
    private void alarm(Intent i) {
        if (i == null) return;
        if (i.getBooleanExtra("md_open", false)) {   // рядок віджета: той самий екран, але без показу поверх блокування
            i.removeExtra("md_open");
            if ((i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) MyDayNativePlugin.arrived(i);
            return;
        }
        if (!i.getBooleanExtra("md_alarm", false)) return;
        i.removeExtra("md_alarm");
        alarmAt = SystemClock.elapsedRealtime();
        lock(true);
        MyDayNativePlugin.arrived(i);
    }

    private void lock(boolean on) {
        overLock = on;
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(on); setTurnScreenOn(on); }
        else if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    public void onStop() {
        super.onStop();
        // Екран погас або застосунок закрили — далі він знову ховається за блокуванням. Перші секунди не рахуємо: екран саме вмикається
        if (overLock && SystemClock.elapsedRealtime() - alarmAt > 10000) lock(false);
    }

    /** Екран не гаситься найбільше дві хвилини після сигналу — далі вирішує телефон. */
    @Override
    public void onResume() {
        super.onResume();
        if (overLock) getWindow().getDecorView().postDelayed(() -> {
            if (SystemClock.elapsedRealtime() - alarmAt > 115000) getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }, 120000);
    }
}
