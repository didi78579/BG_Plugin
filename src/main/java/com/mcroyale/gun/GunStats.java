package com.mcroyale.gun;

import java.util.Collection;

/** 총 기본 수치에 장착한 파츠를 반영한 최종 수치 */
public record GunStats(
        int magSize,
        int reloadTicks,
        double spreadMultiplier,
        double movingSpreadMultiplier,
        double recoilVertical,
        double recoilHorizontal,
        int zoom,
        boolean suppressed,
        boolean tracer
) {
    public static GunStats of(GunDef gun, Collection<AttachmentDef> parts) {
        double mag = gun.magSize();
        double reload = gun.reloadSeconds();
        double spread = 1.0;
        double moving = 1.0;
        double rv = gun.recoilVertical();
        double rh = gun.recoilHorizontal();
        int zoom = 0;
        boolean suppressed = false;
        boolean tracer = true;
        for (AttachmentDef part : parts) {
            mag *= part.magMultiplier();
            reload *= part.reloadMultiplier();
            spread *= part.spreadMultiplier();
            moving *= part.movingSpreadMultiplier();
            rv *= part.recoilVerticalMultiplier();
            rh *= part.recoilHorizontalMultiplier();
            zoom = Math.max(zoom, part.zoom());
            suppressed |= part.suppressor();
            tracer &= part.tracer() && !part.suppressor();
        }
        return new GunStats(
                (int) Math.round(mag),
                Math.max(1, (int) Math.round(reload * 20)),
                spread, moving, rv, rh, zoom, suppressed, tracer);
    }
}
