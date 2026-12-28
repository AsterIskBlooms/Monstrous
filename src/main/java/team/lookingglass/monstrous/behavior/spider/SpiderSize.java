package team.lookingglass.monstrous.behavior.spider;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.spider.Spider;
import team.lookingglass.monstrous.mixin.spider.EntityTypeAccessor;

public final class SpiderSize {
    private static final float WIDTH_SCALE = 0.65F;
    private static final float HEIGHT_SCALE = 0.65F;

    private SpiderSize() {}

    public static void apply() {
        EntityType<Spider> type = EntityTypes.SPIDER;
        EntityDimensions slim = type.getDimensions().scale(WIDTH_SCALE, HEIGHT_SCALE);
        ((EntityTypeAccessor) type).monstrous$setDimensions(slim);
    }
}