package com.thiruvallur.loanreminder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        Notifier.checkAndNotify(ctx);
        Notifier.scheduleDaily(ctx);
    }
}
