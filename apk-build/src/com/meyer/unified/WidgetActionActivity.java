package com.meyer.unified;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Direct activity target for widget list clicks.
 *  The old flow used a broadcast PendingIntent template and then called
 *  startActivity() from the receiver; Android 12+/Samsung OneUI background
 *  activity-launch restrictions can silently block that trampoline, so a
 *  task tap did nothing. A direct activity PendingIntent is the supported
 *  path: checkbox toggles here and finishes, task/header opens MainActivity
 *  at the exact task. */
public class WidgetActionActivity extends Activity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handle(getIntent());
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handle(intent);
    }
    private void handle(Intent intent) {
        try {
            if (intent != null && "toggle".equals(intent.getStringExtra("kind"))) {
                MeyerWidget.toggleTask(this, intent.getIntExtra("index", -1));
            } else {
                Intent open = new Intent(this, MainActivity.class)
                        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                                | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra("section", intent == null ? "daily"
                                : intent.getStringExtra("section"))
                        .putExtra("taskId", intent == null ? ""
                                : intent.getStringExtra("taskId"))
                        .putExtra("date", intent == null ? ""
                                : intent.getStringExtra("date"));
                startActivity(open);
            }
        } catch (Exception ignored) {
            try {
                startActivity(new Intent(this, MainActivity.class)
                        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                                | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            } catch (Exception ignored2) {}
        }
        finish();
    }
}
