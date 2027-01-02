package com.example.carmedia;

/**
 * The phone's icon. While a car is connected it is a remote control for the car screen;
 * otherwise it hands straight over to the browser. It has a task of its own, so that opening
 * the app on the phone never disturbs the window on the car.
 */
public class RemoteActivity extends MainActivity {
    @Override boolean isRemote() {
        return true;
    }
}
