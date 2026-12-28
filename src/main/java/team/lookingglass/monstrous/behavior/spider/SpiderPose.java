package team.lookingglass.monstrous.behavior.spider;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class SpiderPose {
    private static final float TURN = 0.3F;

    private final Quaternionf current = new Quaternionf();
    private final Quaternionf previous = new Quaternionf();
    @Nullable
    private Vec3 last;
    private float walkPos;
    private float walkSpeed;
    private float walkSpeedOld;

    public void tick(Spider spider, Vec3 normal, boolean aiming) {
        Vec3 moved = this.last == null ? Vec3.ZERO : spider.position().subtract(this.last);
        this.last = spider.position();

        this.walkSpeedOld = this.walkSpeed;
        this.walkSpeed += (Math.min((float) moved.length() * 4.0F, 1.0F) - this.walkSpeed) * 0.4F;
        this.walkPos += this.walkSpeed;

        Vector3f up = normal.toVector3f().normalize();
        float yaw = spider.yBodyRot * Mth.DEG_TO_RAD;
        Vector3f look = aiming ? spider.getViewVector(1.0F).toVector3f() : new Vector3f((float) -Math.sin(yaw), 0.0F, (float) Math.cos(yaw));

        Vector3f forward = !aiming && moved.lengthSqr() > 1.0E-4 ? flatten(moved.toVector3f(), up) : null;
        if (forward == null && (aiming || up.y > 0.7F)) {
            forward = flatten(look, up);
        }
        if (forward == null) {
            forward = flatten(this.current.transform(new Vector3f(0.0F, 0.0F, 1.0F)), up);
        }
        if (forward == null) {
            forward = flatten(this.current.transform(new Vector3f(0.0F, 1.0F, 0.0F)), up);
        }
        if (forward == null) {
            return;
        }

        Vector3f side = new Vector3f(up).cross(forward);
        this.previous.set(this.current);
        this.current.slerp(new Quaternionf().setFromNormalized(new Matrix3f(side, up, forward)), TURN);
    }

    @Nullable
    private static Vector3f flatten(Vector3f vector, Vector3f up) {
        Vector3f flat = new Vector3f(vector).sub(new Vector3f(up).mul(vector.dot(up)));
        return flat.lengthSquared() < vector.lengthSquared() * 0.05F ? null : flat.normalize();
    }

    public Quaternionf rotation(float partialTicks) {
        return new Quaternionf(this.previous).slerp(this.current, partialTicks);
    }

    public float walkPos(float partialTicks) {
        return this.walkPos - this.walkSpeed * (1.0F - partialTicks);
    }

    public float walkSpeed(float partialTicks) {
        return Math.min(1.0F, Mth.lerp(partialTicks, this.walkSpeedOld, this.walkSpeed));
    }
}
