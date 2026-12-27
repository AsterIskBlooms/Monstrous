package team.lookingglass.monstrous.goal.spider;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;

public class JockeyStrollGoal extends WaterAvoidingRandomStrollGoal {
    private final PathfinderMob mob;

    public JockeyStrollGoal(PathfinderMob mob, double speed) {
        super(mob, speed);
        this.mob = mob;
    }

    @Override
    public boolean canUse() {
        return this.mob.isVehicle() && super.canUse();
    }

    @Override
    public boolean canContinueToUse() {
        return this.mob.isVehicle() && super.canContinueToUse();
    }
}