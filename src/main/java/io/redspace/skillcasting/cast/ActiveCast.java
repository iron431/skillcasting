package io.redspace.skillcasting.cast;

import io.redspace.skillcasting.registry.SkillcastingComponentTypes;
import net.minecraft.world.level.Level;

public class ActiveCast {
    private final CastContext context;
    private final long startedAtGameTime;

    public ActiveCast(CastContext context) {
        this(context, context.level().getGameTime());
    }

    public ActiveCast(CastContext context, long startedAtGameTime) {
        this.context = context;
        this.startedAtGameTime = startedAtGameTime;
    }

    public CastContext context() {
        return context;
    }

    public long startedAtGameTime() {
        return startedAtGameTime;
    }

    // a cast cannot be cancelled on the tick it fires
    public boolean canBeCancelled() {
        return switch (context.skill().value().getCastType()) {
            case INSTANT -> false;
            case LONG -> remainingTicks(level().getGameTime()) > 0;
            case CONTINUOUS -> true;
        };
    }

    public int durationTicks() {
        return context.getOrDefault(SkillcastingComponentTypes.CAST_TIME, 0);
    }

    public int elapsedTicks(long gameTime) {
        return (int) Math.max(0, gameTime - startedAtGameTime);
    }

    public int remainingTicks(long gameTime) {
        return Math.max(0, durationTicks() - elapsedTicks(gameTime));
    }

    public float completionPercent(long gameTime) {
        return completionPercent(gameTime, 0);
    }

    public float completionPercent(long gameTime, float partialTick) {
        int duration = durationTicks();
        if (duration <= 0) {
            return 0;
        }
        return Math.min(1f, (elapsedTicks(gameTime) + partialTick) / (float) duration);
    }

    public Level level() {
        return context.level();
    }
}
