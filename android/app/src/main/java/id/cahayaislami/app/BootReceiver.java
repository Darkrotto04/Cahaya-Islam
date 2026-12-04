package id.cahayaislami.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Memasang ulang alarm setelah HP dinyalakan, aplikasi diperbarui, atau jam diubah. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        AlarmScheduler.scheduleAll(ctx);
    }
}
