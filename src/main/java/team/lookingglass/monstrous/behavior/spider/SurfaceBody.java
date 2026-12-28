package team.lookingglass.monstrous.behavior.spider;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class SurfaceBody {
    private static final float REACH = 0.5F;
    private static final float TURN = 0.35F;
    private static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);

    private final Spider spider;
    private Vec3 normal = UP;
    @Nullable
    private Vec3 surface;
    @Nullable
    private Vec3 sensedAt;
    private int sensedTick;

    public SurfaceBody(Spider spider) {
        this.spider = spider;
    }

    public Vec3 normal() {
        return this.normal;
    }

    public boolean attached() {
        return this.surface != null;
    }

    public void update() {
        if (this.yielding()) {
            this.surface = null;
            this.sensedAt = null;
        } else if (!this.spider.position().equals(this.sensedAt) || this.spider.tickCount - this.sensedTick >= 5) {
            this.sensedAt = this.spider.position();
            this.sensedTick = this.spider.tickCount;
            this.surface = this.sense();
        }
        Vec3 goal = this.surface != null ? this.surface : UP;
        Vec3 next = this.normal.add(goal.subtract(this.normal).scale(TURN));
        this.normal = next.lengthSqr() < 0.05 ? goal : next.normalize();
    }

    @Nullable
    private Vec3 sense() {
        AABB box = this.spider.getBoundingBox();
        Vec3 sum = Vec3.ZERO;
        boolean touched = false;
        for (Direction direction : Direction.values()) {
            Vec3 probe = new Vec3(direction.getStepX() * REACH, direction.getStepY() * REACH, direction.getStepZ() * REACH);
            double gap = Entity.collideBoundingBox(this.spider, probe, box, this.spider.level(), List.of()).length();
            if (gap < REACH - 0.001F) {
                double weight = 1.0 - gap / REACH;
                sum = sum.subtract(probe.normalize().scale(weight * weight));
                touched = true;
            }
        }
        if (touched) {
            return sum.lengthSqr() < 0.01 ? UP : sum.normalize();
        }
        return this.nearestEdge(box);
    }

    @Nullable
    private Vec3 nearestEdge(AABB box) {
        Vec3 center = box.getCenter();
        Vec3 best = null;
        double reach = this.spider.getBbWidth() * 0.5F + REACH;
        double closest = reach * reach;
        for (VoxelShape shape : this.spider.level().getBlockCollisions(this.spider, box.inflate(REACH))) {
            for (AABB block : shape.toAabbs()) {
                Vec3 away = center.subtract(
                    Math.clamp(center.x, block.minX, block.maxX),
                    Math.clamp(center.y, block.minY, block.maxY),
                    Math.clamp(center.z, block.minZ, block.maxZ));
                if (away.lengthSqr() < closest) {
                    closest = away.lengthSqr();
                    best = away;
                }
            }
        }
        return best == null ? null : best.normalize();
    }

    public boolean yielding() {
        if (this.spider.hurtTime > 0 || this.spider.isInWater() || this.spider.isVehicle()) {
            return true;
        }
        for (WrappedGoal goal : this.spider.getGoalSelector().getAvailableGoals()) {
            if (goal.isRunning() && goal.getFlags().contains(Goal.Flag.JUMP)) {
                return true;
            }
        }
        return false;
    }
}
