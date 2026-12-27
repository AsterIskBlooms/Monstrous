package team.lookingglass.monstrous.goal.spider;

import java.util.EnumSet;
import java.util.List;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.spider.Spider;
import org.jspecify.annotations.Nullable;

public class SurfaceWanderGoal extends Goal {
    private static final float SURFACE_BIAS = 0.95F;

    private final Spider spider;
    private final double speed;
    private @Nullable List<SurfacePathfinder.Step> route;
    private long nextAttempt;

    public SurfaceWanderGoal(Spider spider, double speed) {
        this.spider = spider;
        this.speed = speed;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (this.spider.getTarget() != null || this.spider.isInWater() || this.spider.isVehicle()) return false;
        if (!(this.spider.getNavigation() instanceof SurfaceNavigation)) return false;

        long now = this.spider.level().getGameTime();
        if (now < this.nextAttempt) return false;
        this.nextAttempt = now + 10 + this.spider.getRandom().nextInt(20);

        this.route = SurfacePathfinder.wander(
                this.spider.level(), this.spider, this.spider.getRandom(),
                this.spider.getRandom().nextFloat() < SURFACE_BIAS);
        return this.route != null && this.route.size() >= 2;
    }

    @Override
    public boolean canContinueToUse() {
        return this.spider.getTarget() == null && !this.spider.isVehicle() && !this.spider.getNavigation().isDone();
    }

    @Override
    public void start() {
        if (this.route != null && this.spider.getNavigation() instanceof SurfaceNavigation nav) {
            nav.follow(this.route, this.speed);
        }
    }

    @Override
    public void stop() {
        this.spider.getNavigation().stop();
        this.route = null;

        this.nextAttempt = this.spider.level().getGameTime() + 20 + this.spider.getRandom().nextInt(60);
    }
}