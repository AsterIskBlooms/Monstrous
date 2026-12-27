package team.lookingglass.monstrous.mixin.spider;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import team.lookingglass.monstrous.render.spider.Crawler;

@Mixin(LivingEntityRenderer.class)
public abstract class CrawlerRendererMixin {
    @Unique private static final float MONSTROUS$WALL_SINK = 0.15F;

    @Unique
    private static float monstrous$ease(float t) {
        float c = Mth.clampedLerp(t, 0.0F, 1.0F);
        return c * c * (3.0F - 2.0F * c);
    }

    @ModifyVariable(method = "setupRotations", at = @At("HEAD"), argsOnly = true, name = "bodyRot")
    private float monstrous$surfaceBodyRot(float bodyRot, LivingEntityRenderState state) {
        if (!(state instanceof Crawler.State cling)) return bodyRot;
        float ceiling = monstrous$ease(cling.monstrous$ceiling());
        if (ceiling < 0.001F) return bodyRot;

        float nx = cling.monstrous$normalX();
        float nz = cling.monstrous$normalZ();
        float axisYaw = (float) (Mth.atan2(-nx, nz) * Mth.RAD_TO_DEG) - 90.0F;
        float mirroredYaw = 2.0F * axisYaw - bodyRot;
        return Mth.rotLerp(ceiling, bodyRot, mirroredYaw);
    }

    @Inject(method = "setupRotations", at = @At("HEAD"))
    private void monstrous$surfaceTilt(LivingEntityRenderState state, PoseStack poseStack, float bodyRot, float entityScale, CallbackInfo ci) {
        if (!(state instanceof Crawler.State cling)) return;
        float wall = monstrous$ease(cling.monstrous$wall());
        float ceiling = monstrous$ease(cling.monstrous$ceiling());
        if (wall < 0.001F && ceiling < 0.001F) return;

        float nx = cling.monstrous$normalX();
        float nz = cling.monstrous$normalZ();

        float angle = (wall * 0.5F + ceiling) * (float) Math.PI;
        float halfHeight = state.boundingBoxHeight * 0.5F / entityScale;
        float push = ((state.boundingBoxWidth - state.boundingBoxHeight) * 0.5F + MONSTROUS$WALL_SINK) * wall / entityScale;

        poseStack.translate(-nx * push, 0.0F, -nz * push);
        poseStack.translate(0.0F, halfHeight, 0.0F);
        poseStack.rotateAround(new Quaternionf().rotationAxis(angle, nz, 0.0F, -nx), 0.0F, 0.0F, 0.0F);
        poseStack.translate(0.0F, -halfHeight, 0.0F);
    }
}