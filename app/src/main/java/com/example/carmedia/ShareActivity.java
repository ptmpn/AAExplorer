package com.example.carmedia;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/** "Share" from another app: opens the page on the car screen if there is one, else here. */
public class ShareActivity extends Activity {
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
            } else if (CarLink.isProjecting(this)) {
                toast("Open AAExplorer on your car screen");
            } else {
                startActivity(new Intent(this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        }
        finish();
    }

    private void toast(String text) {
        Toast.makeText(getApplicationContext(), text, Toast.LENGTH_LONG).show();
    }
}
