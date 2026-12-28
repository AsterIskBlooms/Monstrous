package team.lookingglass.monstrous.mixin.spider;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import team.lookingglass.monstrous.behavior.spider.render.Crawler;

@Mixin(LivingEntityRenderState.class)
public abstract class CrawlerRenderStateMixin implements Crawler.State {
    @Unique
    private Quaternionf monstrous$rotation;
    @Unique
    private float monstrous$aim;

    @Override
    public void monstrous$setRotation(Quaternionf rotation) {
        this.monstrous$rotation = rotation;
    }

    @Override
    @Nullable
    public Quaternionf monstrous$rotation() {
        return this.monstrous$rotation;
    }

    @Override
    public void monstrous$setAim(float aim) {
        this.monstrous$aim = aim;
    }

    @Override
    public float monstrous$aim() {
        return this.monstrous$aim;
    }
}
