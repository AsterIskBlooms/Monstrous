package team.lookingglass.monstrous.behavior.spider.render;

import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;
import team.lookingglass.monstrous.behavior.spider.SpiderPose;
import team.lookingglass.monstrous.behavior.spider.SurfaceBody;

public interface Crawler {
    SurfaceBody monstrous$body();
    SpiderPose monstrous$pose();

    interface State {
        void monstrous$setRotation(Quaternionf rotation);
        @Nullable Quaternionf monstrous$rotation();
        void monstrous$setAim(float aim);
        float monstrous$aim();
    }
}
