package team.lookingglass.monstrous.mixin.spider;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.spider.CaveSpider;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import team.lookingglass.monstrous.behavior.spider.SpiderPose;
import team.lookingglass.monstrous.behavior.spider.SurfaceBody;
import team.lookingglass.monstrous.behavior.spider.goal.SpiderClingGoal;
import team.lookingglass.monstrous.behavior.spider.goal.SurfaceNavigation;
import team.lookingglass.monstrous.behavior.spider.goal.WebShotGoal;
import team.lookingglass.monstrous.behavior.spider.render.Crawler;
import team.lookingglass.monstrous.behavior.spider.render.WebAiming;

@Mixin(Spider.class)
public abstract class SpiderMixin extends Monster implements Crawler, WebAiming {
    @Shadow
    @Final
    private static EntityDataAccessor<Byte> DATA_FLAGS_ID;

    @Unique
    private SurfaceBody monstrous$body;
    @Unique
    private SpiderPose monstrous$pose;
    @Unique
    private float monstrous$aim;
    @Unique
    private float monstrous$prevAim;

    protected SpiderMixin(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Inject(method = "registerGoals", at = @At("TAIL"))
    private void monstrous$goals(CallbackInfo ci) {
        Spider self = (Spider) (Object) this;
        this.goalSelector.addGoal(4, new SpiderClingGoal(self, 0.8F));
        if (!(self instanceof CaveSpider)) {
            this.goalSelector.addGoal(2, new WebShotGoal(self, 7.5F, 14.0F, 30, 280));
        }
        for (WrappedGoal wrapped : this.targetSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof TargetGoal target) {
                target.setUnseenMemoryTicks(200);
            }
        }
    }

    @Inject(method = "createNavigation", at = @At("HEAD"), cancellable = true)
    private void monstrous$navigation(Level level, CallbackInfoReturnable<PathNavigation> cir) {
        cir.setReturnValue(new SurfaceNavigation((Spider) (Object) this, level));
    }

    @Inject(method = "onClimbable", at = @At("HEAD"), cancellable = true)
    private void monstrous$noLadder(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void monstrous$tick(CallbackInfo ci) {
        if (!this.level().isClientSide()) {
            this.resetFallDistance();
            this.monstrous$watchTarget();
            return;
        }
        boolean aiming = (this.getEntityData().get(DATA_FLAGS_ID) & 16) != 0;
        this.monstrous$prevAim = this.monstrous$aim;
        this.monstrous$aim = Mth.lerp(0.3F, this.monstrous$aim, aiming ? 1.0F : 0.0F);
        this.monstrous$body().update();
        this.monstrous$pose().tick((Spider) (Object) this, this.monstrous$body().normal(), aiming);
    }

    @Override
    public float getPickRadius() {
        return (Object) this instanceof CaveSpider ? 0.0F : 0.26F;
    }

    @Override
    public SurfaceBody monstrous$body() {
        if (this.monstrous$body == null) {
            this.monstrous$body = new SurfaceBody((Spider) (Object) this);
        }
        return this.monstrous$body;
    }

    @Override
    public SpiderPose monstrous$pose() {
        if (this.monstrous$pose == null) {
            this.monstrous$pose = new SpiderPose();
        }
        return this.monstrous$pose;
    }

    @Override
    public void monstrous$setAiming(boolean aiming) {
        byte flags = this.getEntityData().get(DATA_FLAGS_ID);
        this.getEntityData().set(DATA_FLAGS_ID, (byte) (aiming ? flags | 16 : flags & -17));
    }

    @Override
    public float monstrous$getAim(float partialTicks) {
        return Mth.lerp(partialTicks, this.monstrous$prevAim, this.monstrous$aim);
    }

    @Unique
    private void monstrous$watchTarget() {
        LivingEntity target = this.getTarget();
        if (target == null || !this.getSensing().hasLineOfSight(target)) {
            return;
        }
        Vec3 to = target.getEyePosition().subtract(this.getEyePosition());
        float yaw = (float) (Mth.atan2(to.z, to.x) * 180.0F / (float) Math.PI) - 90.0F;
        float pitch = (float) -(Mth.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)) * 180.0F / (float) Math.PI);
        this.setYHeadRot(yaw);
        this.setXRot(pitch);
    }
}
