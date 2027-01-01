package com.example.carmedia;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

/** "Share" from another app: opens the page on the car screen if there is one, else here. */
public class ShareActivity extends Activity {
    /** Android Auto's own report of whether the phone is projecting to a car. */
    private static final Uri CAR_CONNECTION = Uri.parse("content://androidx.car.app.connection");
    private static final int PROJECTING = 2;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        CharSequence shared = getIntent().getCharSequenceExtra(Intent.EXTRA_TEXT);
        String url = shared == null ? "" : Web.fromShare(shared.toString());
        if (url.isEmpty()) {
            toast("Nothing to open");
        } else {
            Browser browser = Browser.get(this);
            browser.openShared(url);
            if (browser.isOnCarScreen()) {
                toast("Opened on your car screen");
            } else if (projecting()) {
                toast("Open AAExplorer on your car screen");
            } else {
                startActivity(new Intent(this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        }
        finish();
    }

    private boolean projecting() {
        try (Cursor state = getContentResolver().query(
                CAR_CONNECTION, new String[] {"CarConnectionState"}, null, null, null)) {
            return state != null && state.moveToFirst() && state.getInt(0) == PROJECTING;
        } catch (RuntimeException e) {
            return false; // No Android Auto to ask.
        }
    }

    private void toast(String text) {
        Toast.makeText(getApplicationContext(), text, Toast.LENGTH_LONG).show();
    }
}
