package team.lookingglass.monstrous.mixin.spider;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.spider.CaveSpider;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import team.lookingglass.monstrous.goal.spider.JockeyStrollGoal;
import team.lookingglass.monstrous.goal.spider.SurfaceNavigation;
import team.lookingglass.monstrous.goal.spider.SurfacePathfinder;
import team.lookingglass.monstrous.goal.spider.SurfaceWanderGoal;
import team.lookingglass.monstrous.goal.spider.WebShotGoal;
import team.lookingglass.monstrous.render.spider.Crawler;
import team.lookingglass.monstrous.render.spider.WebAiming;

@Mixin(Spider.class)
public abstract class SpiderMixin implements Crawler, WebAiming {
    @Shadow @Final private static EntityDataAccessor<Byte> DATA_FLAGS_ID;

    @Unique private static final float MONSTROUS$SPAWN_SURFACE_CHANCE = 0.75F;
    @Unique private static final String MONSTROUS$CLING_TAG = "monstrous_spawn_cling";
    @Unique private static final float MONSTROUS$TILT_RATE = 0.08F;

    @Unique private @Nullable Direction monstrous$attach;
    @Unique private boolean monstrous$initialized;

    @Unique private float monstrous$wall;
    @Unique private float monstrous$prevWall;
    @Unique private float monstrous$ceiling;
    @Unique private float monstrous$prevCeiling;
    @Unique private Vec3 monstrous$wallNormal = new Vec3(0.0D, 0.0D, 1.0D);
    @Unique private float monstrous$animPos;
    @Unique private float monstrous$animSpeed;
    @Unique private float monstrous$animSpeedO;
    @Unique private double monstrous$lastX;
    @Unique private double monstrous$lastY;
    @Unique private double monstrous$lastZ;
    @Unique private boolean monstrous$hasLast;
    @Unique private float monstrous$aim;
    @Unique private float monstrous$prevAim;

    @Inject(method = "registerGoals", at = @At("TAIL"))
    private void monstrous$goals(CallbackInfo ci) {
        Spider self = (Spider) (Object) this;

        self.getGoalSelector().removeAllGoals(g -> g instanceof WaterAvoidingRandomStrollGoal);
        self.getGoalSelector().addGoal(5, new SurfaceWanderGoal(self, 0.8D));
        self.getGoalSelector().addGoal(6, new JockeyStrollGoal(self, 0.8D));
        if ((Object) this instanceof CaveSpider) return;
        self.getGoalSelector().addGoal(2, new WebShotGoal(self, 3.0F, 10.0F, 30, 160));
    }

    @Inject(method = "createNavigation", at = @At("HEAD"), cancellable = true)
    private void monstrous$navigation(Level level, CallbackInfoReturnable<PathNavigation> cir) {
        cir.setReturnValue(new SurfaceNavigation((Spider) (Object) this, level));
    }

    @Inject(method = "onClimbable", at = @At("HEAD"), cancellable = true)
    private void monstrous$noLadder(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }

    @Inject(method = "finalizeSpawn", at = @At("RETURN"))
    private void monstrous$spawnOnSurface(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason,
                                          @Nullable SpawnGroupData data, CallbackInfoReturnable<SpawnGroupData> cir) {
        if (reason == EntitySpawnReason.NATURAL
                || reason == EntitySpawnReason.CHUNK_GENERATION
                || reason == EntitySpawnReason.SPAWNER) {
            ((Spider) (Object) this).addTag(MONSTROUS$CLING_TAG);
        }
    }

    @Unique
    private void monstrous$firstTick(Spider self) {
        boolean pending = self.removeTag(MONSTROUS$CLING_TAG);
        if (self.isVehicle()) return;
        if (pending && self.getRandom().nextFloat() < MONSTROUS$SPAWN_SURFACE_CHANCE) {
            monstrous$relocateToSurface(self);
        }
        if (this.monstrous$attach == null) monstrous$attachFromSurroundings(self);
    }

    @Unique
    private void monstrous$relocateToSurface(Spider self) {
        RandomSource random = self.getRandom();
        BlockPos origin = self.blockPosition();
        for (int i = 0; i < 64; i++) {
            BlockPos cell = origin.offset(random.nextInt(11) - 5, random.nextInt(11) - 2, random.nextInt(11) - 5);
            SurfacePathfinder.Step step = SurfacePathfinder.stepAt(self.level(), self, cell);
            if (step == null || step.face() == Direction.DOWN) continue;
            Vec3 rest = step.rest();
            self.setPos(rest.x, rest.y, rest.z);
            self.setDeltaMovement(Vec3.ZERO);
            monstrous$setSurface(step.face());
            return;
        }
    }

    @Unique
    private void monstrous$attachFromSurroundings(Spider self) {
        if (monstrous$contact(self, Direction.DOWN)) return;
        for (Direction d : new Direction[]{Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            if (monstrous$contact(self, d)) {
                monstrous$apply(self, d);
                return;
            }
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void monstrous$surfaceBehaviour(CallbackInfo ci) {
        Spider self = (Spider) (Object) this;
        if (self.level().isClientSide()) return;

        self.resetFallDistance();

        if (!this.monstrous$initialized) {
            this.monstrous$initialized = true;
            monstrous$firstTick(self);
        }

        if (this.monstrous$attach != null) {
            if (self.hurtTime > 0 || self.isInWater() || self.isVehicle()
                    || !monstrous$contact(self, this.monstrous$attach)) {
                monstrous$apply(self, null);
            } else {
                self.setDeltaMovement(Vec3.ZERO);
            }
        }
        self.setClimbing(this.monstrous$attach != null);
    }

    @Override
    public void monstrous$setSurface(@Nullable Direction face) {
        Spider self = (Spider) (Object) this;
        if (face == null || self.isVehicle()) {
            monstrous$apply(self, null);
            return;
        }
        if (face == Direction.DOWN) {
            if (this.monstrous$attach != null && monstrous$contact(self, Direction.DOWN)) {
                monstrous$apply(self, null);
            }
            return;
        }
        if (face != this.monstrous$attach && monstrous$contact(self, face)) {
            monstrous$apply(self, face);
        }
    }

    @Unique
    private void monstrous$apply(Spider self, @Nullable Direction face) {
        int code = 0;
        if (face == Direction.UP) {
            code = 5;
        } else if (face != null && face.getAxis().isHorizontal()) {
            code = face.get2DDataValue() + 1;
        }
        this.monstrous$attach = code == 0 ? null : face;
        monstrous$writeSurface(self, code);
    }

    @Override
    public @Nullable Direction monstrous$getAttach() {
        return this.monstrous$attach;
    }

    @Override
    public boolean monstrous$isDriven() {
        return this.monstrous$attach != null;
    }

    @Override
    public void monstrous$tickSurface() {
        Spider self = (Spider) (Object) this;
        if (!self.level().isClientSide()) return;

        this.monstrous$prevWall = this.monstrous$wall;
        this.monstrous$prevCeiling = this.monstrous$ceiling;

        double mx = this.monstrous$hasLast ? self.getX() - this.monstrous$lastX : 0.0D;
        double my = this.monstrous$hasLast ? self.getY() - this.monstrous$lastY : 0.0D;
        double mz = this.monstrous$hasLast ? self.getZ() - this.monstrous$lastZ : 0.0D;
        this.monstrous$lastX = self.getX();
        this.monstrous$lastY = self.getY();
        this.monstrous$lastZ = self.getZ();
        this.monstrous$hasLast = true;

        float dist = (float) Math.sqrt(mx * mx + my * my + mz * mz);
        this.monstrous$animSpeedO = this.monstrous$animSpeed;
        this.monstrous$animSpeed += (Math.min(dist * 4.0F, 1.0F) - this.monstrous$animSpeed) * 0.4F;
        this.monstrous$animPos += this.monstrous$animSpeed;

        int code = monstrous$readSurface(self);
        boolean onWall = code >= 1 && code <= 4;
        boolean onCeiling = code == 5;

        if (onWall) {
            Direction face = Direction.from2DDataValue(code - 1);
            this.monstrous$wallNormal = new Vec3(-face.getStepX(), 0.0D, -face.getStepZ());
        }

        this.monstrous$wall = monstrous$approach(this.monstrous$wall, onWall ? 1.0F : 0.0F, MONSTROUS$TILT_RATE);
        this.monstrous$ceiling = monstrous$approach(this.monstrous$ceiling, onCeiling ? 1.0F : 0.0F, MONSTROUS$TILT_RATE);
    }

    @Unique
    private static float monstrous$approach(float value, float target, float step) {
        if (value < target) return Math.min(value + step, target);
        return Math.max(value - step, target);
    }

    @Override
    public float monstrous$getWall(float partialTicks) {
        return Mth.lerp(partialTicks, this.monstrous$prevWall, this.monstrous$wall);
    }

    @Override
    public float monstrous$getCeiling(float partialTicks) {
        return Mth.lerp(partialTicks, this.monstrous$prevCeiling, this.monstrous$ceiling);
    }

    @Override
    public Vec3 monstrous$getWallNormal() {
        return this.monstrous$wallNormal;
    }

    @Override
    public float monstrous$getClimbAnimPos(float partialTicks) {
        return this.monstrous$animPos - this.monstrous$animSpeed * (1.0F - partialTicks);
    }

    @Override
    public float monstrous$getClimbAnimSpeed(float partialTicks) {
        return Math.min(1.0F, Mth.lerp(partialTicks, this.monstrous$animSpeedO, this.monstrous$animSpeed));
    }

    @Unique
    private static int monstrous$readSurface(Spider s) {
        return (s.getEntityData().get(DATA_FLAGS_ID) >> 1) & 7;
    }

    @Unique
    private static void monstrous$writeSurface(Spider s, int code) {
        byte flags = s.getEntityData().get(DATA_FLAGS_ID);
        s.getEntityData().set(DATA_FLAGS_ID, (byte) ((flags & ~0b1110) | (code << 1)));
    }

    @Unique
    private static boolean monstrous$contact(Spider s, Direction d) {
        return !s.level().noBlockCollision(s, s.getBoundingBox().expandTowards(
                d.getStepX() * 0.15D, d.getStepY() * 0.15D, d.getStepZ() * 0.15D));
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void monstrous$aimTick(CallbackInfo ci) {
        Spider self = (Spider) (Object) this;
        if (!self.level().isClientSide()) return;

        this.monstrous$prevAim = this.monstrous$aim;
        this.monstrous$aim = Mth.lerp(0.3F, this.monstrous$aim, monstrous$readAiming(self) ? 1.0F : 0.0F);
    }

    @Override
    public void monstrous$setAiming(boolean aiming) {
        Spider self = (Spider) (Object) this;
        byte flags = self.getEntityData().get(DATA_FLAGS_ID);
        self.getEntityData().set(DATA_FLAGS_ID, (byte) (aiming ? (flags | 0b10000) : (flags & ~0b10000)));
    }

    @Override
    public float monstrous$getAim(float partialTicks) {
        return Mth.lerp(partialTicks, this.monstrous$prevAim, this.monstrous$aim);
    }

    @Unique
    private static boolean monstrous$readAiming(Spider s) {
        return (s.getEntityData().get(DATA_FLAGS_ID) & 0b10000) != 0;
    }
}