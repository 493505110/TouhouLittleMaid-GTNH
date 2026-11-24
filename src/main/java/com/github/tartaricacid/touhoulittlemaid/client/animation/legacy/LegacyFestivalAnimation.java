package com.github.tartaricacid.touhoulittlemaid.client.animation.legacy;

import java.time.LocalDate;

import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.nlf.calendar.Solar;

// PORT: client/animation/inner/FestivalAnimation — use lunar-java for dates on the 1.7.10 runtime.
public enum LegacyFestivalAnimation implements LegacyAnimation {

    NEW_YEAR("newYear"),
    CHRISTMAS("christmas"),
    SPRING_FESTIVAL("springFestival"),
    DUANWU("duanwu"),
    MID_AUTUMN("midAutumn");

    private static LunarDay cachedDay;
    private final String bonePrefix;

    LegacyFestivalAnimation(String bonePrefix) {
        this.bonePrefix = bonePrefix;
    }

    public static LegacyFestivalAnimation fromResource(ResourceLocation id) {
        if (!TouhouLittleMaid.MOD_ID.equals(id.getResourceDomain())) {
            return null;
        }
        return switch (id.getResourcePath()) {
            case "animation/base/festival/new_year.js" -> NEW_YEAR;
            case "animation/base/festival/christmas.js" -> CHRISTMAS;
            case "animation/base/festival/spring_festival.js" -> SPRING_FESTIVAL;
            case "animation/base/festival/duanwu.js" -> DUANWU;
            case "animation/base/festival/mid_autumn.js" -> MID_AUTUMN;
            default -> null;
        };
    }

    @Override
    public void apply(EntityMaid maid, AnimatedGeoModel model, float age) {
        applyTo(model);
    }

    void applyTo(AnimatedGeoModel model) {
        LegacyEntityAnimation.setVisiblePair(model, this.bonePrefix, isActive(LocalDate.now()));
    }

    boolean isActive(LocalDate date) {
        int day = date.getDayOfMonth();
        return switch (this) {
            case NEW_YEAR -> date.getMonthValue() == 1 && day == 1;
            case CHRISTMAS -> date.getMonthValue() == 12 && (day == 24 || day == 25);
            case SPRING_FESTIVAL -> {
                LunarDay lunar = lunarDay(date);
                yield (lunar.month() == 12 && lunar.day() >= 29) || (lunar.month() == 1 && lunar.day() <= 6);
            }
            case DUANWU -> {
                LunarDay lunar = lunarDay(date);
                yield lunar.month() == 5 && lunar.day() == 5;
            }
            case MID_AUTUMN -> {
                LunarDay lunar = lunarDay(date);
                yield lunar.month() == 8 && lunar.day() == 15;
            }
        };
    }

    private static LunarDay lunarDay(LocalDate date) {
        LunarDay cached = cachedDay;
        if (cached == null || !date.equals(cached.date())) {
            var calendar = Solar.fromYmd(date.getYear(), date.getMonthValue(), date.getDayOfMonth())
                .getLunar();
            cached = new LunarDay(date, Math.abs(calendar.getMonth()), calendar.getDay());
            cachedDay = cached;
        }
        return cached;
    }

    private record LunarDay(LocalDate date, int month, int day) {}
}
