package io.redspace.skillcasting.container;

import io.redspace.skillcasting.skill.SkillData;
import io.redspace.skillcasting.skill.AbstractSkill;

public interface ISkillContainerMutable extends ISkillContainer {
    void setMaxSkillCount(int maxSkills);

    boolean setSkillAtIndex(SkillData skillData, int index);

    boolean addSkill(SkillData skillData);

    boolean removeSkillAtIndex(int index);

    boolean removeSkill(AbstractSkill skill);

    ISkillContainer toImmutable();
}
