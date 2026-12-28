package team.lookingglass.monstrous.mixin.spider;

import net.minecraft.client.renderer.entity.SpiderRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.monster.spider.Spider;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import team.lookingglass.monstrous.behavior.spider.render.Crawler;
import team.lookingglass.monstrous.behavior.spider.render.WebAiming;
import team.lookingglass.monstrous.behavior.spider.SpiderPose;

@Mixin(SpiderRenderer.class)
public abstract class SpiderRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/monster/spider/Spider;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
    private void monstrous$extract(Spider entity, LivingEntityRenderState state, float partialTicks, CallbackInfo ci) {
        if (state instanceof Crawler.State crawlerState && entity instanceof Crawler crawler) {
            SpiderPose pose = crawler.monstrous$pose();
            Quaternionf rotation = pose.rotation(partialTicks);
            crawlerState.monstrous$setRotation(rotation);
            if (entity instanceof WebAiming aiming) {
                crawlerState.monstrous$setAim(aiming.monstrous$getAim(partialTicks));
            }
            Vector3f look = new Quaternionf(rotation).conjugate().transform(entity.getViewVector(partialTicks).toVector3f());
            float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
            float pitch = (float) -Math.toDegrees(Math.asin(Math.clamp(look.y, -1.0F, 1.0F)));
            state.yRot = Math.clamp(yaw, -60.0F, 60.0F);
            state.xRot = Math.clamp(pitch, -45.0F, 45.0F);
            state.walkAnimationPos = pose.walkPos(partialTicks);
            state.walkAnimationSpeed = pose.walkSpeed(partialTicks);
        }
    }
}
