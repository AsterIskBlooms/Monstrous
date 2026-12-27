package team.lookingglass.monstrous.goal.spider;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.navigation.WallClimberNavigation;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import team.lookingglass.monstrous.render.spider.Crawler;

public class SurfaceNavigation extends WallClimberNavigation {
    private static final int STUCK_LIMIT = 20;
    private static final int REPLAN_INTERVAL = 10;
    private static final int LOOKAHEAD = 6;
    private static final boolean VANILLA_FALLBACK = false;

    private final Spider spider;
    private @Nullable List<SurfacePathfinder.Step> steps;
    private int index;
    private double speedModifier = 1.0D;
    private @Nullable Entity chased;
    private Vec3 plannedFor = Vec3.ZERO;
    private long plannedAt;
    private int stuck;
    private Vec3 lastPos = Vec3.ZERO;
    private long cooldownUntil;
    private SurfacePathfinder.@Nullable Step rampStep;
    private @Nullable Vec3 rampTarget;
    private boolean rampUp;
    private Direction rampFace = Direction.NORTH;
    private @Nullable Path pendingPath;
    private @Nullable List<SurfacePathfinder.Step> pendingSteps;

    public SurfaceNavigation(Spider spider, Level level) {
        super(spider, level);
        this.spider = spider;
    }

    public void follow(List<SurfacePathfinder.Step> route, double speed) {
        this.begin(route, speed);
        this.chased = null;
    }

    private boolean fallback() {
        return VANILLA_FALLBACK || this.spider.isVehicle();
    }

    @Override
    public @Nullable Path createPath(Entity target, int reach) {
        if (!this.spider.isVehicle()) {
            List<SurfacePathfinder.Step> found = this.plan(target.position());
            if (found != null) return this.remember(found);
        }
        return this.fallback() ? super.createPath(target, reach) : null;
    }

    @Override
    public @Nullable Path createPath(BlockPos pos, int reach) {
        if (!this.spider.isVehicle()) {
            List<SurfacePathfinder.Step> found = this.plan(Vec3.atBottomCenterOf(pos));
            if (found != null) return this.remember(found);
        }
        return this.fallback() ? super.createPath(pos, reach) : null;
    }

    @Override
    public boolean moveTo(@Nullable Path path, double speed) {
        if (path != null && path == this.pendingPath && this.pendingSteps != null) {
            this.begin(this.pendingSteps, speed);
            this.chased = null;
            return true;
        }
        this.clear();
        return this.fallback() && super.moveTo(path, speed);
    }

    @Override
    public boolean moveTo(Entity entity, double speed) {
        if (!this.spider.isVehicle()) {
            long now = this.spider.level().getGameTime();
            if (this.steps != null && this.chased == entity
                    && now - this.plannedAt < REPLAN_INTERVAL
                    && entity.position().distanceToSqr(this.plannedFor) < 4.0D) {
                this.speedModifier = speed;
                return true;
            }
            List<SurfacePathfinder.Step> found = this.plan(entity.position());
            if (found != null) {
                this.begin(found, speed);
                this.chased = entity;
                this.plannedFor = entity.position();
                return true;
            }
        }
        this.clear();
        return this.fallback() && super.moveTo(entity, speed);
    }

    @Override
    public boolean isDone() {
        return this.steps != null ? this.index >= this.steps.size() : super.isDone();
    }

    @Override
    public void stop() {
        this.clear();
        super.stop();
    }

    @Override
    public void tick() {
        if (this.rampTarget != null) {
            this.stepRamp();
            return;
        }
        if (this.steps == null) {
            super.tick();
            return;
        }
        if (this.spider.level().isClientSide() || !(this.spider instanceof Crawler clinger)) return;

        if (this.spider.isInWater() || this.spider.isVehicle() || this.jumpGoalRunning()) {
            this.clear();
            return;
        }

        long now = this.spider.level().getGameTime();
        boolean attached = clinger.monstrous$isDriven();

        Vec3 pos = this.spider.position();
        SurfacePathfinder.Step step = this.steps.get(this.index);
        while (reached(step, pos) && this.index < this.steps.size() - 1) {
            step = this.steps.get(++this.index);
        }
        if (reached(step, pos)) {
            this.clear();
            return;
        }

        if (now % 3L == 0L) {
            this.shortcut(pos);
            step = this.steps.get(this.index);
        }

        if (step.kind() == SurfacePathfinder.Kind.RAMP) {
            this.beginRamp(step, pos);
            this.stepRamp();
            return;
        }
        if (!attached
                && this.spider.level().noBlockCollision(this.spider, this.spider.getBoundingBox().inflate(0.12D))) {
            return;
        }

        Vec3 to = step.rest().subtract(pos);
        double dist = to.length();
        double speed = this.spider.getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.8D * this.speedModifier;
        Vec3 move = dist > speed ? to.scale(speed / dist) : to;

        if (step.face() == Direction.DOWN) move = move.add(0.0D, -0.08D, 0.0D);
        this.spider.setDeltaMovement(move);

        clinger.monstrous$setSurface(step.face());
        this.turn(clinger, move);

        this.stuck = pos.distanceToSqr(this.lastPos) < 4.0E-4D ? this.stuck + 1 : 0;
        this.lastPos = pos;
        if (this.stuck >= STUCK_LIMIT) {
            this.cooldownUntil = now + 20L;
            this.clear();
        }
    }

    private void beginRamp(SurfacePathfinder.Step step, Vec3 pos) {
        Vec3 rest = step.rest();
        double dx = rest.x - pos.x;
        double dz = rest.z - pos.z;
        Direction toward = Math.abs(dx) >= Math.abs(dz)
                ? (dx > 0.0D ? Direction.EAST : Direction.WEST)
                : (dz > 0.0D ? Direction.SOUTH : Direction.NORTH);
        this.rampStep = step;
        this.rampTarget = rest;
        this.rampUp = rest.y > pos.y;
        this.rampFace = this.rampUp ? toward : toward.getOpposite();
        this.spider.noPhysics = true;
    }

    private void stepRamp() {
        Vec3 goal = this.rampTarget;
        if (goal == null || !(this.spider instanceof Crawler clinger)) {
            this.finishRamp();
            return;
        }

        Vec3 pos = this.spider.position();
        Vec3 target;
        Direction face;
        if (this.rampUp) {
            boolean rising = goal.y - pos.y > 0.02D;
            target = rising ? new Vec3(pos.x, goal.y, pos.z) : goal;
            face = rising ? this.rampFace : Direction.DOWN;
        } else {
            double dx = goal.x - pos.x;
            double dz = goal.z - pos.z;
            boolean crossing = dx * dx + dz * dz > 4.0E-4D;
            target = crossing ? new Vec3(goal.x, pos.y, goal.z) : goal;
            face = crossing ? Direction.DOWN : this.rampFace;
        }

        double speed = this.spider.getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.8D * this.speedModifier;
        Vec3 to = target.subtract(pos);
        double dist = to.length();
        Vec3 move = dist > speed ? to.scale(speed / dist) : to;

        this.spider.setPos(pos.add(move));
        this.spider.setDeltaMovement(Vec3.ZERO);
        clinger.monstrous$setSurface(face);
        this.turn(clinger, move);

        if (goal.distanceToSqr(this.spider.position()) < 4.0E-4D) this.finishRamp();
    }

    private void finishRamp() {
        SurfacePathfinder.Step done = this.rampStep;
        this.rampStep = null;
        this.rampTarget = null;
        this.spider.noPhysics = false;
        this.spider.setDeltaMovement(Vec3.ZERO);
        if (this.steps != null && this.index < this.steps.size() && this.steps.get(this.index) == done) {
            this.index++;
            if (this.index >= this.steps.size()) this.clear();
        }
    }

    private void turn(Crawler clinger, Vec3 move) {
        Direction face = clinger.monstrous$getAttach();
        float want;
        if (face != null && face.getAxis().isHorizontal()) {
            double nx = -face.getStepX();
            double nz = -face.getStepZ();
            double ax = nz;
            double az = -nx;
            double beta = move.x * ax + move.z * az;
            double len = Math.sqrt(move.y * move.y + beta * beta);
            if (len < 1.0E-3D) return;
            double alpha = move.y / len;
            beta /= len;
            double hx = -alpha * nx + beta * ax;
            double hz = -alpha * nz + beta * az;
            want = (float) (Mth.atan2(hz, hx) * Mth.RAD_TO_DEG) - 90.0F;
        } else {
            if (move.x * move.x + move.z * move.z <= 1.0E-4D) return;
            want = (float) (Mth.atan2(move.z, move.x) * Mth.RAD_TO_DEG) - 90.0F;
        }
        float yaw = Mth.rotLerp(0.35F, this.spider.getYRot(), want);
        this.spider.setYRot(yaw);
        this.spider.setYHeadRot(yaw);
        this.spider.setYBodyRot(yaw);
    }

    private void shortcut(Vec3 pos) {
        if (this.steps.get(this.index).kind() != SurfacePathfinder.Kind.NORMAL) return;

        int last = Math.min(this.index + LOOKAHEAD, this.steps.size() - 1);
        for (int j = last; j > this.index; j--) {
            SurfacePathfinder.Step cand = this.steps.get(j);
            boolean uniform = true;
            for (int k = this.index; k <= j; k++) {
                SurfacePathfinder.Step s = this.steps.get(k);
                if (s.kind() != SurfacePathfinder.Kind.NORMAL || s.face() != cand.face()) {
                    uniform = false;
                    break;
                }
            }
            if (!uniform) continue;

            Level level = this.spider.level();
            if (SurfacePathfinder.legClear(level, this.spider, pos, cand.rest())
                    && SurfacePathfinder.runSupported(level, this.spider, pos, cand.rest(), cand.face())) {
                this.index = j;
                return;
            }
        }
    }

    private static boolean reached(SurfacePathfinder.Step step, Vec3 pos) {
        double d = step.rest().subtract(pos).lengthSqr();
        return switch (step.kind()) {
            case CORNER -> d < 0.0144D;
            case RAMP -> d < 4.0E-4D;
            default -> d < 0.09D;
        };
    }

    private @Nullable List<SurfacePathfinder.Step> plan(Vec3 goal) {
        if (this.rampTarget != null || this.spider.level().getGameTime() < this.cooldownUntil) return null;
        List<SurfacePathfinder.Step> found = SurfacePathfinder.find(this.spider.level(), this.spider, goal);
        return found != null && found.size() >= 2 ? found : null;
    }

    private Path remember(List<SurfacePathfinder.Step> found) {
        List<Node> nodes = new ArrayList<>(found.size());
        for (SurfacePathfinder.Step s : found) {
            nodes.add(new Node(s.cell().getX(), s.cell().getY(), s.cell().getZ()));
        }
        Path path = new Path(nodes, found.get(found.size() - 1).cell(), true);
        this.pendingPath = path;
        this.pendingSteps = found;
        return path;
    }

    private void begin(List<SurfacePathfinder.Step> route, double speed) {
        this.steps = route;
        this.index = 1;
        this.speedModifier = speed;
        this.stuck = 0;
        this.lastPos = this.spider.position();
        this.plannedAt = this.spider.level().getGameTime();
    }

    private void clear() {
        this.steps = null;
        this.chased = null;
        this.pendingPath = null;
        this.pendingSteps = null;
        this.stuck = 0;
    }

    private boolean jumpGoalRunning() {
        for (WrappedGoal wrapped : this.spider.getGoalSelector().getAvailableGoals()) {
            if (wrapped.isRunning() && wrapped.getFlags().contains(Goal.Flag.JUMP)) return true;
        }
        return false;
    }
}