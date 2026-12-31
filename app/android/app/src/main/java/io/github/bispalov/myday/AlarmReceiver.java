package io.github.bispalov.myday;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Спрацював будильник, увімкнули телефон, оновили застосунок або змінили годинник. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if ("io.github.bispalov.myday.ALARM".equals(a)) AlertService.start(c, i);
        else if (Intent.ACTION_BOOT_COMPLETED.equals(a)) Reminders.missed(c);
        Reminders.schedule(c);
    }
}
