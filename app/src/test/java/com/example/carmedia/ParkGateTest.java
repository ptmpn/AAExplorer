package com.example.carmedia;

import static org.junit.Assert.assertEquals;

import com.example.carmedia.ParkGate.State;

import org.junit.Test;

public class ParkGateTest {
    private final ParkGate gate = new ParkGate();

    private void still(long fromMs, long toMs) {
        for (long t = fromMs; t <= toMs; t += 1000) gate.onFix(true, 0f, t);
    }

    @Test public void lockedWithoutGps() {
        assertEquals(State.NO_GPS, gate.state(0));
        gate.confirm(0);
        assertEquals(State.NO_GPS, gate.state(0));
    }

    @Test public void standingStillNeedsConfirmation() {
        still(0, 4000);
        assertEquals(State.SETTLING, gate.state(4000));
        still(5000, 5000);
        assertEquals(State.AWAITING_CONFIRM, gate.state(5000));
        gate.confirm(5000);
        assertEquals(State.PARKED, gate.state(5000));
    }

    @Test public void movingCancelsConfirmation() {
        still(0, 5000);
        gate.confirm(5000);
        gate.onFix(true, 3f, 6000);
        assertEquals(State.MOVING, gate.state(6000));
        still(7000, 13000);
        assertEquals(State.AWAITING_CONFIRM, gate.state(13000));
    }

    @Test public void lostGpsCancelsConfirmation() {
        still(0, 5000);
        gate.confirm(5000);
        assertEquals(State.NO_GPS, gate.state(11000));
        still(12000, 18000);
        assertEquals(State.AWAITING_CONFIRM, gate.state(18000));
    }

    @Test public void unknownOrInvalidSpeedStaysLocked() {
        for (long t = 0; t <= 8000; t += 1000) gate.onFix(false, 0f, t);
        assertEquals(State.MOVING, gate.state(8000));
        gate.onFix(true, Float.NaN, 9000);
        assertEquals(State.MOVING, gate.state(9000));
    }
}
