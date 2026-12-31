package com.wuyiba.duel;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * High-priority AI goal that keeps a wild cat facing its human challenger instead of fleeing.
 */
public class CatDuelGoal extends Goal {
    private final Cat cat;

    public CatDuelGoal(Cat cat) {
        this.cat = cat;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        return DuelManager.isCatInDuel(cat);
    }

    @Override
    public boolean canContinueToUse() {
        return DuelManager.isCatInDuel(cat);
    }

    @Override
    public void start() {
        cat.getNavigation().stop();
        cat.setOrderedToSit(false);
        cat.setInSittingPose(false);
    }

    @Override
    public void tick() {
        cat.getNavigation().stop();
        LivingEntity opponent = DuelManager.getCatOpponent(cat);
        if (opponent != null && opponent.isAlive()) {
            Vec3 delta = opponent.position().subtract(cat.position());
            float yaw = (float) (Math.toDegrees(Math.atan2(-delta.x, delta.z)));
            cat.setYRot(yaw);
            cat.setYBodyRot(yaw);
            cat.setYHeadRot(yaw);
            cat.setXRot(0.0F);
            cat.getLookControl().setLookAt(opponent, 90.0F, 90.0F);
        }
        Vec3 vel = cat.getDeltaMovement();
        cat.setDeltaMovement(0.0, Math.min(vel.y, 0.0), 0.0);
    }
}
