package team.lookingglass.monstrous.mixin.spider;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntityType.class)
public interface EntityTypeAccessor {
    @Mutable
    @Accessor("dimensions")
    void monstrous$setDimensions(EntityDimensions dimensions);
}