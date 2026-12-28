package team.lookingglass.monstrous.behavior.spider.goal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class SurfacePathfinder {
    public enum Surface { NONE, FLOOR, CLING, EDGE }

    private static final int BUDGET = 500;
    private static final int RANGE = 24;
    private static final int MAX_DROP = 8;
    private static final float FLOOR_COST = 1.5F;

    private final Level level;
    private final Vec3 goal;
    private final BlockPos start;
    private final Map<BlockPos, Step> steps = new HashMap<>();
    private final Map<BlockPos, Surface> surfaces = new HashMap<>();
    private final PriorityQueue<Step> open = new PriorityQueue<>(Comparator.comparingDouble(step -> step.total));

    private SurfacePathfinder(Level level, BlockPos start, Vec3 goal) {
        this.level = level;
        this.start = start;
        this.goal = goal;
    }

    public static List<BlockPos> find(Spider spider, Vec3 goal) {
        BlockPos start = BlockPos.containing(spider.getX(), spider.getY() + spider.getBbHeight() * 0.5F, spider.getZ());
        return new SurfacePathfinder(spider.level(), start, goal).search();
    }

    private List<BlockPos> search() {
        this.offer(this.start, null, 0.0F);
        Step best = this.open.peek();
        for (int i = 0; i < BUDGET && !this.open.isEmpty(); i++) {
            Step step = this.open.poll();
            if (step.closed) {
                continue;
            }
            step.closed = true;
            if (step.distance < best.distance) {
                best = step;
            }
            if (step.distance < 1.0F) {
                break;
            }
            this.expand(step);
        }
        List<BlockPos> route = new ArrayList<>();
        for (Step step = best; step != null; step = step.parent) {
            route.add(step.pos);
        }
        Collections.reverse(route);
        return route;
    }

    private void expand(Step step) {
        BlockPos from = step.pos;
        for (Direction direction : Direction.values()) {
            this.consider(step, from.relative(direction), 1.0F);
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            Direction turn = side.getClockWise();
            BlockPos diagonal = from.relative(side).relative(turn);
            if (passable(this.level, from.relative(side)) && passable(this.level, from.relative(turn))
                && this.surfaceAt(diagonal) == Surface.FLOOR) {
                this.consider(step, diagonal, 1.4F);
            }
        }
        BlockPos pos = from;
        for (int fall = 1; fall <= MAX_DROP; fall++) {
            pos = pos.below();
            if (!passable(this.level, pos)) {
                return;
            }
            if (fall > 1 && this.surfaceAt(pos) == Surface.FLOOR) {
                this.offer(pos, step, step.cost + fall);
                return;
            }
        }
    }

    private void consider(Step step, BlockPos to, float length) {
        if (!to.closerThan(this.start, RANGE)) {
            return;
        }
        Surface surface = this.surfaceAt(to);
        if (surface == Surface.NONE) {
            return;
        }
        float cost = length * (surface == Surface.FLOOR ? FLOOR_COST : 1.0F);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (lava(this.level, to.below().relative(side))) {
                cost += 4.0F;
                break;
            }
        }
        this.offer(to, step, step.cost + cost);
    }

    private void offer(BlockPos pos, @Nullable Step parent, float cost) {
        Step old = this.steps.get(pos);
        if (old != null && (old.closed || old.cost <= cost)) {
            return;
        }
        if (old != null) {
            old.closed = true;
        }
        float distance = (float) Math.sqrt(this.goal.distanceToSqr(pos.getX() + 0.5F, pos.getY() + 0.5F, pos.getZ() + 0.5F));
        Step step = new Step(pos, parent, cost, distance, cost + distance);
        this.steps.put(pos, step);
        this.open.add(step);
    }

    private Surface surfaceAt(BlockPos pos) {
        return this.surfaces.computeIfAbsent(pos, key -> surface(this.level, key));
    }

    public static Surface surface(Level level, BlockPos pos) {
        if (!passable(level, pos) || overLava(level, pos)) {
            return Surface.NONE;
        }
        if (solid(level, pos.below())) {
            return Surface.FLOOR;
        }
        for (Direction direction : Direction.values()) {
            if (solid(level, pos.relative(direction))) {
                return Surface.CLING;
            }
        }
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    if (Math.abs(x) + Math.abs(y) + Math.abs(z) == 2 && solid(level, pos.offset(x, y, z))) {
                        return Surface.EDGE;
                    }
                }
            }
        }
        return Surface.NONE;
    }

    private static boolean overLava(Level level, BlockPos pos) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (lava(level, pos.relative(side))) {
                return true;
            }
        }
        BlockPos below = pos.below();
        for (int depth = 0; depth < 4; depth++) {
            if (lava(level, below)) {
                return true;
            }
            if (solid(level, below)) {
                return false;
            }
            below = below.below();
        }
        return false;
    }

    private static boolean lava(Level level, BlockPos pos) {
        return loaded(level, pos) && level.getFluidState(pos).is(Fluids.LAVA);
    }

    public static Vec3 restPoint(Spider spider, BlockPos pos) {
        Level level = spider.level();
        float slack = Math.max(0.0F, 0.5F - spider.getBbWidth() * 0.5F);
        double x = pos.getX() + 0.5F;
        double y = pos.getY() + (1.0F - spider.getBbHeight()) * 0.5F;
        double z = pos.getZ() + 0.5F;
        BlockPos below = pos.below();
        if (solid(level, below)) {
            VoxelShape shape = level.getBlockState(below).getCollisionShape(level, below);
            y = below.getY() + shape.max(Direction.Axis.Y);
        } else if (solid(level, pos.above())) {
            y = pos.getY() + 1.0F - spider.getBbHeight();
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (solid(level, pos.relative(direction))) {
                x += direction.getStepX() * slack;
                z += direction.getStepZ() * slack;
            }
        }
        return new Vec3(x, y, z);
    }

    private static boolean loaded(Level level, BlockPos pos) {
        return level.getChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()), ChunkStatus.FULL, false) != null;
    }

    private static boolean solid(Level level, BlockPos pos) {
        return loaded(level, pos) && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static boolean passable(Level level, BlockPos pos) {
        if (!loaded(level, pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
    }

    private static final class Step {
        private final BlockPos pos;
        @Nullable
        private final Step parent;
        private final float cost;
        private final float distance;
        private final float total;
        private boolean closed;

        private Step(BlockPos pos, @Nullable Step parent, float cost, float distance, float total) {
            this.pos = pos;
            this.parent = parent;
            this.cost = cost;
            this.distance = distance;
            this.total = total;
        }
    }
}
