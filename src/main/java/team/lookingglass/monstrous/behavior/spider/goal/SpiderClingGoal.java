package team.lookingglass.monstrous.behavior.spider.goal;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.level.pathfinder.Path;
import org.jspecify.annotations.Nullable;

public class SpiderClingGoal extends Goal {
    private final Spider spider;
    private final float speed;
    @Nullable
    private Path path;
    private long nextAttempt;

    public SpiderClingGoal(Spider spider, float speed) {
        this.spider = spider;
        this.speed = speed;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        long now = this.spider.level().getGameTime();
        if (this.spider.tickCount < 100 || now < this.nextAttempt || this.spider.getTarget() != null || this.spider.isVehicle()) {
            return false;
        }
        this.nextAttempt = now + 40L + this.spider.getRandom().nextInt(60);
        RandomSource random = this.spider.getRandom();
        BlockPos origin = this.spider.blockPosition();
        for (int i = 0; i < 40; i++) {
            BlockPos pos = origin.offset(random.nextInt(17) - 8, random.nextInt(9) - 2, random.nextInt(17) - 8);
            if (SurfacePathfinder.surface(this.spider.level(), pos) == SurfacePathfinder.Surface.CLING) {
                this.path = this.spider.getNavigation().createPath(pos, 0);
                return this.path != null;
            }
        }
        return false;
    }

    @Override
    public boolean canContinueToUse() {
        return this.spider.getTarget() == null && !this.spider.isVehicle() && !this.spider.getNavigation().isDone();
    }

    @Override
    public void start() {
        this.spider.getNavigation().moveTo(this.path, this.speed);
    }

    @Override
    public void stop() {
        this.spider.getNavigation().stop();
        this.path = null;
    }
}
