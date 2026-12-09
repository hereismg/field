package com.mg.field.entity.ai;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/**
 * 珍珠弹道工具：解低抛/高抛方向，并按 tick 模拟，确认不会先撞到铁傀儡或方块。
 *
 * <p>模拟参数和 {@code ThrowableProjectile} 一致：每 tick 先加 -0.03 重力，再乘 0.99 阻力。
 * 只要轨迹会进入任意铁傀儡的碰撞箱（外扩 0.3 格安全边距），这个解就判为不安全。</p>
 */
final class PearlPath {

    private static final double GRAVITY = 0.03;
    private static final double DRAG = 0.99;
    private static final int MAX_TICKS = 40;
    private static final double LANDING_TOLERANCE = 1.5;

    private PearlPath() {
    }

    record Shot(Vec3 direction, boolean highArc) {
    }

    record BypassShot(Vec3 direction, float power, Vec3 impact) {
    }

    private record Impact(Vec3 point, int ticks) {
    }

    /**
     * 在“朝村民方向”的竖直平面内搜索一个抛射角/力度：
     * 要求越过所有傀儡、落点位于傀儡群后侧且离村民不太远、落点可站。
     * 不要求精确命中村民，落在村民附近即可。
     */
    static @Nullable BypassShot searchBypass(ServerLevel level, Vec3 from, Vec3 target, Vec3 zombiePos,
                                             List<IronGolem> golems, Predicate<Vec3> landingCheck) {
        Vec3 axis = target.subtract(zombiePos);
        double lengthSqr = axis.lengthSqr();
        if (lengthSqr < 1.0E-4) {
            return null;
        }

        double maxGolemT = 0.0;
        for (IronGolem golem : golems) {
            maxGolemT = Math.max(maxGolemT, golem.position().subtract(zombiePos).dot(axis) / lengthSqr);
        }

        Vec3 flat = new Vec3(target.x - from.x, 0.0, target.z - from.z);
        if (flat.lengthSqr() < 1.0E-4) {
            return null;
        }
        flat = flat.normalize();

        BypassShot best = null;
        double bestDistance = Double.MAX_VALUE;
        AABB villagerBox = new AABB(
                target.x - 0.35, target.y, target.z - 0.35,
                target.x + 0.35, target.y + 2.0, target.z + 0.35).inflate(0.3);
        float[] powers = {0.9F, 1.0F, 1.1F, 1.2F, 1.3F, 1.5F};
        for (float power : powers) {
            for (int degrees = 15; degrees <= 65; degrees += 5) {
                double radians = Math.toRadians(degrees);
                Vec3 direction = new Vec3(
                        flat.x * Math.cos(radians),
                        Math.sin(radians),
                        flat.z * Math.cos(radians));
                Impact impact = simulateImpact(level, from, direction, power, golems, villagerBox);
                if (impact == null) {
                    continue;
                }

                double t = impact.point().subtract(zombiePos).dot(axis) / lengthSqr;
                if (t <= maxGolemT + 0.05) {
                    continue;
                }
                double distance = impact.point().distanceTo(target);
                if (distance > 12.0) {
                    continue;
                }
                if (minGolemDistance(impact.point(), golems) < 6.0) {
                    continue;
                }
                if (!landingCheck.test(impact.point())) {
                    continue;
                }

                double score = distance + impact.ticks() * 0.2;
                if (score < bestDistance) {
                    bestDistance = score;
                    best = new BypassShot(direction, power, impact.point());
                }
            }
        }
        return best;
    }

    private static @Nullable Impact simulateImpact(ServerLevel level, Vec3 from, Vec3 direction,
                                                   float power, List<IronGolem> golems, AABB avoidBox) {
        Vec3 pos = from;
        Vec3 velocity = direction.normalize().scale(power);
        for (int tick = 0; tick < 80; tick++) {
            Vec3 previous = pos;
            velocity = new Vec3(velocity.x, velocity.y - GRAVITY, velocity.z).scale(DRAG);
            pos = pos.add(velocity);

            if (avoidBox.contains(pos)) {
                return null;
            }
            for (IronGolem golem : golems) {
                if (golem.getBoundingBox().inflate(0.3).contains(pos)) {
                    return null;
                }
            }

            HitResult hit = level.clip(new ClipContext(previous, pos, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (hit.getType() != HitResult.Type.MISS) {
                return new Impact(hit.getLocation(), tick + 1);
            }
        }
        return null;
    }

    private static double minGolemDistance(Vec3 point, List<IronGolem> golems) {
        double min = Double.MAX_VALUE;
        for (IronGolem golem : golems) {
            min = Math.min(min, golem.position().distanceTo(point));
        }
        return min;
    }

    /** 依次尝试低抛、高抛，返回第一个既够得着、又不会撞傀儡的解。 */
    static @Nullable Shot aim(ServerLevel level, Vec3 from, Vec3 to, float power, List<IronGolem> golems) {
        for (boolean high : new boolean[] {false, true}) {
            Vec3 direction = solve(from, to, power, high);
            if (direction != null && isSafe(level, from, direction, to, power, golems)) {
                return new Shot(direction, high);
            }
        }
        return null;
    }

    static @Nullable Vec3 solve(Vec3 from, Vec3 to, float power, boolean high) {
        double dx = to.x - from.x;
        double dz = to.z - from.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 1.0E-4) {
            return null;
        }

        double height = to.y - from.y;
        double v2 = (double) power * power;
        double discriminant = v2 * v2 - GRAVITY * (GRAVITY * horizontal * horizontal + 2.0 * height * v2);
        if (discriminant < 0.0) {
            return null;
        }

        double root = Math.sqrt(discriminant);
        double tan = (v2 + (high ? root : -root)) / (GRAVITY * horizontal);
        return new Vec3(dx / horizontal, tan, dz / horizontal);
    }

    static boolean isSafe(ServerLevel level, Vec3 from, Vec3 direction, Vec3 to, float power, List<IronGolem> golems) {
        Vec3 pos = from;
        Vec3 velocity = direction.normalize().scale(power);

        for (int tick = 0; tick < MAX_TICKS; tick++) {
            Vec3 previous = pos;
            velocity = new Vec3(velocity.x, velocity.y - GRAVITY, velocity.z).scale(DRAG);
            pos = pos.add(velocity);

            for (IronGolem golem : golems) {
                if (golem.getBoundingBox().inflate(0.3).contains(pos)) {
                    return false;
                }
            }

            if (pos.distanceToSqr(to) < 1.0) {
                return true;
            }

            HitResult hit = level.clip(new ClipContext(previous, pos, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (hit.getType() != HitResult.Type.MISS) {
                return hit.getLocation().distanceToSqr(to) <= LANDING_TOLERANCE * LANDING_TOLERANCE;
            }
        }
        return false;
    }
}
