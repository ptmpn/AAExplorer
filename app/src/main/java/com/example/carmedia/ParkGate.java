package com.example.carmedia;

/**
 * Decides whether video may play. Locked by default.
 *
 * GPS speed cannot tell a red light from being parked, so standing still is not
 * enough: someone also has to confirm "in Park", and any movement or loss of GPS
 * cancels that confirmation.
 */
final class ParkGate {
    static final float MAX_STILL_SPEED_MPS = 0.8f;
    static final long STILL_TIME_MS = 5_000;
    static final long MAX_FIX_AGE_MS = 5_000;

    enum State { NO_GPS, MOVING, SETTLING, AWAITING_CONFIRM, PARKED }

    private long lastFixMs = -1;
    private long stillSinceMs = -1;
    private boolean confirmed;

    void onFix(boolean hasSpeed, float speedMps, long nowMs) {
        if (isStale(nowMs)) reset();
        lastFixMs = nowMs;
        if (!hasSpeed || !(speedMps <= MAX_STILL_SPEED_MPS)) {
            stillSinceMs = -1;
            confirmed = false;
        } else if (stillSinceMs < 0) {
            stillSinceMs = nowMs;
        }
    }

    void confirm(long nowMs) {
        if (state(nowMs) == State.AWAITING_CONFIRM) confirmed = true;
    }

    void reset() {
        lastFixMs = -1;
        stillSinceMs = -1;
        confirmed = false;
    }

    State state(long nowMs) {
        if (isStale(nowMs)) {
            reset();
            return State.NO_GPS;
        }
        if (stillSinceMs < 0) return State.MOVING;
        if (nowMs - stillSinceMs < STILL_TIME_MS) return State.SETTLING;
        return confirmed ? State.PARKED : State.AWAITING_CONFIRM;
    }

    private boolean isStale(long nowMs) {
        return lastFixMs < 0 || nowMs - lastFixMs > MAX_FIX_AGE_MS;
    }
}
