package com.mcroyale.gun;

/** 플레이어별 사격 상태 (메모리에만 보관) */
final class PlayerGunState {
    long lastTriggerMs;
    long lastAimMs;
    long nextShotMs;
    long lastShotMs;
    int burstRemaining;
    boolean ads;

    // 장전
    String reloadGunUuid;
    int reloadSlot = -1;
    long reloadStartTick;
    long reloadEndTick;

    boolean reloading() {
        return reloadGunUuid != null;
    }

    void cancelReload() {
        reloadGunUuid = null;
        reloadSlot = -1;
    }
}
