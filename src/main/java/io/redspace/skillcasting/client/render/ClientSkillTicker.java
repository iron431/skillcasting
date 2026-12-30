package io.redspace.skillcasting.client.render;

import io.redspace.skillcasting.cast.CasterRef;
import io.redspace.skillcasting.cast.ActiveCast;
import io.redspace.skillcasting.cast.SkillcastingData;

public interface ClientSkillTicker {
    void tick(CasterRef casterRef, SkillcastingData data, ActiveCast activeCast);
}
