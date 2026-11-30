package com.mg.field.client.particle;

import com.mg.field.particle.ManaMoteOptions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * 魔力光点：从生成点朝目标点匀速飞行，到达后缩小并淡出。
 */
public class ManaMoteParticle extends SingleQuadParticle {

    /** 飞行速度（格/tick）。 */
    private static final double SPEED = 0.14;
    /** 到达判定半径。 */
    private static final double ARRIVE_DISTANCE = 0.35;
    /** 淡出时长（tick）。 */
    private static final int FADE_TICKS = 20;

    private final float targetX;
    private final float targetY;
    private final float targetZ;
    private final float baseSize;

    private int fadeAge;

    public ManaMoteParticle(ClientLevel level, double x, double y, double z,
                            TextureAtlasSprite sprite, ManaMoteOptions options) {
        super(level, x, y, z, sprite);
        this.targetX = options.targetX();
        this.targetY = options.targetY();
        this.targetZ = options.targetZ();

        this.baseSize = 0.34f;
        this.quadSize = baseSize;
        this.lifetime = 400;
        this.hasPhysics = false;
        this.gravity = 0.0f;
        this.friction = 1.0f;

        int rgb = options.color();
        this.rCol = ((rgb >> 16) & 0xFF) / 255.0f;
        this.gCol = ((rgb >> 8) & 0xFF) / 255.0f;
        this.bCol = (rgb & 0xFF) / 255.0f;
        this.alpha = 0.9f;
    }

    @Override
    protected Layer getLayer() {
        return Layer.TRANSLUCENT;
    }

    @Override
    public void tick() {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;

        double dx = targetX - x;
        double dy = targetY - y;
        double dz = targetZ - z;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (distance < ARRIVE_DISTANCE) {
            fadeAge++;
            float progress = (float) fadeAge / FADE_TICKS;
            this.alpha = Math.max(0.0f, 0.9f * (1.0f - progress));
            this.quadSize = baseSize * Math.max(0.0f, 1.0f - progress);
            if (fadeAge >= FADE_TICKS) {
                remove();
            }
            return;
        }

        // 越靠近目标越慢，避免抖动
        double speed = Math.min(SPEED, distance * 0.5);
        this.x += dx / distance * speed;
        this.y += dy / distance * speed;
        this.z += dz / distance * speed;
        this.age++;
        if (age > lifetime) {
            remove();
        }
    }
}
