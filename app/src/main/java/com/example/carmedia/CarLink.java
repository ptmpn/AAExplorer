package com.example.carmedia;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;

/** Android Auto's own report of whether the phone is projecting to a car. */
final class CarLink {
    /** Broadcast when that changes. */
    static final String CHANGED = "androidx.car.app.connection.action.CAR_CONNECTION_UPDATED";
    private static final Uri STATE = Uri.parse("content://androidx.car.app.connection");
    private static final int PROJECTING = 2;

    private CarLink() { }

    static boolean isProjecting(Context context) {
        try (Cursor state = context.getContentResolver().query(
                STATE, new String[] {"CarConnectionState"}, null, null, null)) {
            return state != null && state.moveToFirst() && state.getInt(0) == PROJECTING;
        } catch (RuntimeException e) {
            return false; // No Android Auto to ask.
        }
    }
}
