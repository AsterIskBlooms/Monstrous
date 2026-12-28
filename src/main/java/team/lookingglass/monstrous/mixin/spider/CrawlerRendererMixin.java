package team.lookingglass.monstrous.mixin.spider;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import team.lookingglass.monstrous.behavior.spider.render.Crawler;

@Mixin(LivingEntityRenderer.class)
public abstract class CrawlerRendererMixin {
    @ModifyVariable(method = "setupRotations", at = @At("HEAD"), argsOnly = true, name = "bodyRot")
    private float monstrous$dropYaw(float bodyRot, LivingEntityRenderState state) {
        return state instanceof Crawler.State crawler && crawler.monstrous$rotation() != null ? 0.0F : bodyRot;
    }

    @Inject(method = "setupRotations", at = @At("HEAD"))
    private void monstrous$orient(LivingEntityRenderState state, PoseStack poseStack, float bodyRot, float entityScale, CallbackInfo ci) {
        if (!(state instanceof Crawler.State crawler)) {
            return;
        }
        Quaternionf rotation = crawler.monstrous$rotation();
        if (rotation == null) {
            return;
        }
        Vector3f up = rotation.transform(new Vector3f(0.0F, 1.0F, 0.0F));
        float push = (state.boundingBoxWidth - state.boundingBoxHeight) * 0.5F * (1.0F - Math.abs(up.y)) / entityScale;
        float halfHeight = state.boundingBoxHeight * 0.5F / entityScale;
        poseStack.translate(-up.x * push, halfHeight, -up.z * push);
        poseStack.rotateAround(rotation, 0.0F, 0.0F, 0.0F);
        poseStack.translate(0.0F, -halfHeight, 0.0F);
    }
}
