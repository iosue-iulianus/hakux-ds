package io.github.iosue_iulianus.handoffcaller;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.Display;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Sends RetroDX's SETUP as RetroDS does (RetrodxBridge.setup: startActivityForResult,
 * FLAG_ACTIVITY_NO_ANIMATION, no NEW_TASK) and shows its answer; and LAUNCH as RetroDS does
 * (RetrodxBridge.launch: FLAG_ACTIVITY_NO_ANIMATION, a 0, 0 animation, the main display). Started
 * with extras from adb (pkg, folder, driver, scale, send=true; rom, launch=true) it sends at once;
 * with then_launch=true beside send=true, LAUNCH goes out as soon as SETUP's answer is applied, as
 * RetroDS sends it (#128: 74 ms after the answer, on a fresh install);
 * each answer and each return to the front is logged at error level (the Duo drops lower ones)
 * under the tag handoff-caller.
 */
public class CallerActivity extends Activity {
    private static final String TAG = "handoff-caller";
    private static final int REQUEST_SETUP = 4712;
    private TextView text;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(48, 48, 48, 48);
        Button send = new Button(this);
        send.setText("Send SETUP");
        send.setOnClickListener(v -> send(getIntent()));
        text = new TextView(this);
        text.setTextSize(20);
        text.setText("No answer yet");
        Button launch = new Button(this);
        launch.setText("Send LAUNCH");
        launch.setOnClickListener(v -> launch(getIntent()));
        l.addView(send);
        l.addView(launch);
        l.addView(text);
        setContentView(l);
        if (state == null) act(getIntent());
    }

    private void act(Intent from) {
        if (from.getBooleanExtra("send", false)) send(from);
        else if (from.getBooleanExtra("launch", false)) launch(from);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        act(intent);
    }

    private void send(Intent from) {
        String pkg = extra(from, "pkg", "io.github.iosue_iulianus.retrodx.debug");
        Intent i = new Intent("io.github.iosue_iulianus.retrodx.action.SETUP").setPackage(pkg)
                .putExtra("handoff_version", 1).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        String folder = extra(from, "folder", "");
        if (!folder.isEmpty()) i.putExtra("games_folder", folder);
        String driver = extra(from, "driver", "");
        if (!driver.isEmpty()) i.putExtra("driver", driver);
        int scale = from.getIntExtra("scale", 0);
        if (scale >= 1) i.putExtra("render_scale", scale);
        Log.e(TAG, "sent: " + pkg + " folder=" + folder + " driver=" + driver + " scale=" + scale + " task=" + getTaskId());
        text.setText("Sent, waiting for the answer");
        startActivityForResult(i, REQUEST_SETUP);
    }

    private void launch(Intent from) {
        String pkg = extra(from, "pkg", "io.github.iosue_iulianus.retrodx.debug");
        String rom = extra(from, "rom", "/storage/emulated/0/ROMs/xbox/ESPN NFL 2K5 (USA).xiso.iso");
        Intent i = new Intent("io.github.iosue_iulianus.retrodx.action.LAUNCH").setPackage(pkg)
                .putExtra("handoff_version", 1).putExtra("rom", rom).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        ActivityOptions o = ActivityOptions.makeCustomAnimation(this, 0, 0).setLaunchDisplayId(Display.DEFAULT_DISPLAY);
        Log.e(TAG, "launch: " + pkg + " " + rom);
        startActivity(i, o.toBundle());
    }

    private static String extra(Intent i, String key, String fallback) {
        String v = i.getStringExtra(key);
        return v == null ? fallback : v;
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_SETUP) return;
        String[] missing = data != null ? data.getStringArrayExtra("missing") : null;
        String s = "result=" + (resultCode == RESULT_OK ? "ok" : "cancelled")
                + " status=" + (data != null ? data.getStringExtra("status") : null)
                + " missing=" + (missing != null ? String.join(",", missing) : "")
                + " games_folder=" + (data != null ? data.getStringExtra("games_folder") : null)
                + " driver=" + (data != null ? data.getStringExtra("driver") : null);
        Log.e(TAG, "answer: " + s);
        text.setText(s);
        /* RetroDS's way: LAUNCH right after an applied setup */
        if (getIntent().getBooleanExtra("then_launch", false) && data != null && "applied".equals(data.getStringExtra("status"))) {
            launch(getIntent());
        }
    }

    @Override protected void onResume() {
        super.onResume();
        Log.e(TAG, "in front (task " + getTaskId() + ")");
    }
}
