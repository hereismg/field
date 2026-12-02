package com.mg.field.client;

import com.mg.field.FieldMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 把铁球轨迹画成一条发光的三维棱柱：横截面是正方形。
 *
 * <p>做法是对每个采样点建立一组局部坐标轴：切向 {@code T}（沿轨迹）、
 * 法向 {@code N}、副法向 {@code B = T × N}。截面的四个角就是
 * {@code ±N ± B}，相邻两点之间各生成 4 个侧面，整条轨迹就成了一段方形管。</p>
 *
 * <p>{@code N} 的传递用<b>平行移动</b>（把上一点的 N 投影到垂直于新 T 的平面上再归一化），
 * 而不是固定取世界 Y 轴做参考——否则轨迹接近竖直时参考轴会退化，整条管子会拧麻花。</p>
 *
 * <p>用 {@code RenderTypes.lightning()}：{@code POSITION_COLOR} / {@code QUADS} / 加法混合，
 * 白色叠在场景上自然发亮，不需要自定义 shader。</p>
 */
public final class IronBallTrailRenderer {

    /** 每段细分多少份。3 段在 20Hz 采样下已经看不出折角。 */
    private static final int SUBDIVISIONS = 3;
    /** 头部截面半边长（格）：头粗尾细，看起来像一道收束的光。 */
    private static final float HEAD_HALF_WIDTH = 0.30f;
    /** 尾部截面半边长（格）。 */
    private static final float TAIL_HALF_WIDTH = 0.04f;
    /** 头部最大不透明度。加法混合下这就是亮度。 */
    private static final int MAX_ALPHA = 255;

    /**
     * 是否正反各发一遍。
     *
     * <p>这条管线开了背面剔除，而绕序一旦判反整条管子会被剔光。双面发射时
     * 面朝外的那片通过、另一片被剔除，亮度不受影响，属于便宜的保险。</p>
     */
    private static final boolean DOUBLE_SIDED = true;

    /** 诊断用的计数器，只打印前几次，确认几何真的提交出去了。 */
    private static int debugCount;
    private static boolean lambdaLogged;
    private static boolean emptyLogged;

    private IronBallTrailRenderer() {
    }

    /**
     * 提交光带。必须在实体渲染器里调用（需要 {@link SubmitNodeCollector}）。
     *
     * @param poseStack 原点应当正好在实体位置，这样世界坐标减去它即可得到局部坐标
     */
    public static void render(SubmitNodeCollector collector, PoseStack poseStack,
                              IronBallRenderState state) {
        List<Vec3> raw = state.trail;
        if (raw.size() < 2) {
            if (!emptyLogged) {
                emptyLogged = true;
                FieldMod.LOGGER.info("[field] 轨迹光带: 渲染入口被调用，但轨迹点不足（{} 点）", raw.size());
            }
            return;
        }

        // 头部补上「球当前的视觉位置」，否则光带永远慢一 tick
        List<Vec3> world = new ArrayList<>(raw.size() + 1);
        world.addAll(raw);
        world.add(new Vec3(state.x, state.y, state.z));

        List<Vec3> dense = densify(world, SUBDIVISIONS);
        int count = dense.size();
        if (count < 2) {
            return;
        }

        // 局部坐标：poseStack 原点就是实体位置
        float[] px = new float[count];
        float[] py = new float[count];
        float[] pz = new float[count];
        for (int i = 0; i < count; i++) {
            Vec3 point = dense.get(i);
            px[i] = (float) (point.x - state.x);
            py[i] = (float) (point.y - state.y);
            pz[i] = (float) (point.z - state.z);
        }

        // 切向
        float[] tx = new float[count];
        float[] ty = new float[count];
        float[] tz = new float[count];
        for (int i = 0; i < count; i++) {
            int prev = Math.max(0, i - 1);
            int next = Math.min(count - 1, i + 1);
            setNormalized(tx, ty, tz, i,
                    px[next] - px[prev], py[next] - py[prev], pz[next] - pz[prev]);
        }

        // 平行移动出来的截面坐标系
        float[] nx = new float[count];
        float[] ny = new float[count];
        float[] nz = new float[count];
        float[] bx = new float[count];
        float[] by = new float[count];
        float[] bz = new float[count];
        buildFrames(tx, ty, tz, nx, ny, nz, bx, by, bz, count);

        // 截面尺寸与亮度：头粗尾细、头亮尾淡
        float[] halfWidth = new float[count];
        int[] colors = new int[count];
        for (int i = 0; i < count; i++) {
            float t = (float) i / (count - 1);
            halfWidth[i] = TAIL_HALF_WIDTH + (HEAD_HALF_WIDTH - TAIL_HALF_WIDTH) * t * t;
            // 尾部别直接归零，否则短轨迹时几乎什么都看不到
            int alpha = (int) (MAX_ALPHA * (0.30f + 0.70f * t * t));
            colors[i] = (alpha << 24) | 0xFFFFFF;
        }

        if (debugCount < 3) {
            debugCount++;
            FieldMod.LOGGER.info(
                    "[field] 轨迹棱柱 #{}: 采样点={} 细分后={} 头半宽={} 尾半宽={} 切向=({}, {}, {})",
                    debugCount, raw.size(), count, halfWidth[count - 1], halfWidth[0],
                    tx[count - 1], ty[count - 1], tz[count - 1]);
        }

        collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, buffer) -> {
            for (int i = 0; i < count - 1; i++) {
                float w0 = halfWidth[i];
                float w1 = halfWidth[i + 1];
                int c0 = colors[i];
                int c1 = colors[i + 1];

                // 截面的四个角：+N+B, -N+B, -N-B, +N-B（按这个顺序绕一圈）
                for (int k = 0; k < 4; k++) {
                    int k2 = (k + 1) & 3;
                    float sx0 = CORNER_SIGN_X[k];
                    float sz0 = CORNER_SIGN_Z[k];
                    float sx1 = CORNER_SIGN_X[k2];
                    float sz1 = CORNER_SIGN_Z[k2];

                    // 起点（i）的两个角
                    float a0x = px[i] + (sx0 * nx[i] + sz0 * bx[i]) * w0;
                    float a0y = py[i] + (sx0 * ny[i] + sz0 * by[i]) * w0;
                    float a0z = pz[i] + (sx0 * nz[i] + sz0 * bz[i]) * w0;
                    float a1x = px[i] + (sx1 * nx[i] + sz1 * bx[i]) * w0;
                    float a1y = py[i] + (sx1 * ny[i] + sz1 * by[i]) * w0;
                    float a1z = pz[i] + (sx1 * nz[i] + sz1 * bz[i]) * w0;

                    // 终点（i+1）的两个角
                    float b0x = px[i + 1] + (sx0 * nx[i + 1] + sz0 * bx[i + 1]) * w1;
                    float b0y = py[i + 1] + (sx0 * ny[i + 1] + sz0 * by[i + 1]) * w1;
                    float b0z = pz[i + 1] + (sx0 * nz[i + 1] + sz0 * bz[i + 1]) * w1;
                    float b1x = px[i + 1] + (sx1 * nx[i + 1] + sz1 * bx[i + 1]) * w1;
                    float b1y = py[i + 1] + (sx1 * ny[i + 1] + sz1 * by[i + 1]) * w1;
                    float b1z = pz[i + 1] + (sx1 * nz[i + 1] + sz1 * bz[i + 1]) * w1;

                    // 侧面：沿 k → k+1 绕行，法向朝外
                    vertex(buffer, pose, a0x, a0y, a0z, c0);
                    vertex(buffer, pose, a1x, a1y, a1z, c0);
                    vertex(buffer, pose, b1x, b1y, b1z, c1);
                    vertex(buffer, pose, b0x, b0y, b0z, c1);

                    if (DOUBLE_SIDED) {
                        vertex(buffer, pose, b0x, b0y, b0z, c1);
                        vertex(buffer, pose, b1x, b1y, b1z, c1);
                        vertex(buffer, pose, a1x, a1y, a1z, c0);
                        vertex(buffer, pose, a0x, a0y, a0z, c0);
                    }
                }
            }

            if (!lambdaLogged) {
                lambdaLogged = true;
                FieldMod.LOGGER.info("[field] 轨迹棱柱: lambda 已执行，侧面={} 个", (count - 1) * 4);
            }
        });
    }

    /** 截面四个角的符号：(x, z) 对应 N 与 B 的系数。 */
    private static final float[] CORNER_SIGN_X = {1.0f, -1.0f, -1.0f, 1.0f};
    private static final float[] CORNER_SIGN_Z = {1.0f, 1.0f, -1.0f, -1.0f};

    /**
     * 平行移动地构造每个点的 N / B。
     *
     * <p>N 从上一点投影到「垂直于当前切向」的平面再归一化，这样管子不会绕自身拧转；
     * 退化时（切向突变）用世界轴重新播种。</p>
     */
    private static void buildFrames(float[] tx, float[] ty, float[] tz,
                                    float[] nx, float[] ny, float[] nz,
                                    float[] bx, float[] by, float[] bz,
                                    int count) {
        // 起点：取一个与切向不平行的世界轴做参考
        float t0x = tx[0];
        float t0y = ty[0];
        float t0z = tz[0];
        float refY = Math.abs(t0y) > 0.99f ? 0.0f : 1.0f;
        float refZ = Math.abs(t0y) > 0.99f ? 1.0f : 0.0f;
        // N = T × ref
        nx[0] = t0y * refZ - t0z * refY;
        ny[0] = t0z * 0.0f - t0x * refZ;
        nz[0] = t0x * refY - t0y * 0.0f;
        normalize(nx, ny, nz, 0);
        cross(bx, by, bz, 0, tx, ty, tz, 0, nx, ny, nz, 0);

        for (int i = 1; i < count; i++) {
            float pxN = nx[i - 1];
            float pyN = ny[i - 1];
            float pzN = nz[i - 1];

            // 去掉沿切向的分量：N' = N - T(N·T)
            float dot = pxN * tx[i] + pyN * ty[i] + pzN * tz[i];
            float nxv = pxN - tx[i] * dot;
            float nyv = pyN - ty[i] * dot;
            float nzv = pzN - tz[i] * dot;

            float len = (float) Math.sqrt(nxv * nxv + nyv * nyv + nzv * nzv);
            if (len < 1.0e-5f) {
                // 退化：重新取一个与切向不平行的轴
                float ry = Math.abs(ty[i]) > 0.99f ? 0.0f : 1.0f;
                float rz = Math.abs(ty[i]) > 0.99f ? 1.0f : 0.0f;
                nxv = ty[i] * rz - tz[i] * ry;
                nyv = tz[i] * 0.0f - tx[i] * rz;
                nzv = tx[i] * ry - ty[i] * 0.0f;
                len = (float) Math.sqrt(nxv * nxv + nyv * nyv + nzv * nzv);
                if (len < 1.0e-5f) {
                    nxv = 1.0f;
                    nyv = 0.0f;
                    nzv = 0.0f;
                    len = 1.0f;
                }
            }
            nx[i] = nxv / len;
            ny[i] = nyv / len;
            nz[i] = nzv / len;
            cross(bx, by, bz, i, tx, ty, tz, i, nx, ny, nz, i);
        }
    }

    private static void cross(float[] ox, float[] oy, float[] oz, int oi,
                              float[] ax, float[] ay, float[] az, int ai,
                              float[] bx, float[] by, float[] bz, int bi) {
        float x = ay[ai] * bz[bi] - az[ai] * by[bi];
        float y = az[ai] * bx[bi] - ax[ai] * bz[bi];
        float z = ax[ai] * by[bi] - ay[ai] * bx[bi];
        float len = (float) Math.sqrt(x * x + y * y + z * z);
        if (len < 1.0e-5f) {
            ox[oi] = 1.0f;
            oy[oi] = 0.0f;
            oz[oi] = 0.0f;
            return;
        }
        ox[oi] = x / len;
        oy[oi] = y / len;
        oz[oi] = z / len;
    }

    private static void setNormalized(float[] ox, float[] oy, float[] oz, int i,
                                      float x, float y, float z) {
        float len = (float) Math.sqrt(x * x + y * y + z * z);
        if (len < 1.0e-5f) {
            ox[i] = 0.0f;
            oy[i] = 1.0f;
            oz[i] = 0.0f;
            return;
        }
        ox[i] = x / len;
        oy[i] = y / len;
        oz[i] = z / len;
    }

    private static void normalize(float[] ox, float[] oy, float[] oz, int i) {
        setNormalized(ox, oy, oz, i, ox[i], oy[i], oz[i]);
    }

    /** Catmull-Rom 细分：保曲线过点，且不需要额外切线数据。 */
    private static List<Vec3> densify(List<Vec3> points, int subdivisions) {
        int segments = points.size() - 1;
        List<Vec3> out = new ArrayList<>(segments * subdivisions + 1);
        for (int i = 0; i < segments; i++) {
            Vec3 p0 = points.get(Math.max(0, i - 1));
            Vec3 p1 = points.get(i);
            Vec3 p2 = points.get(i + 1);
            Vec3 p3 = points.get(Math.min(points.size() - 1, i + 2));
            for (int s = 0; s < subdivisions; s++) {
                double t = (double) s / subdivisions;
                out.add(catmullRom(p0, p1, p2, p3, t));
            }
        }
        out.add(points.get(points.size() - 1));
        return out;
    }

    private static Vec3 catmullRom(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
        double t2 = t * t;
        double t3 = t2 * t;
        return new Vec3(
                catmullRom(p0.x, p1.x, p2.x, p3.x, t, t2, t3),
                catmullRom(p0.y, p1.y, p2.y, p3.y, t, t2, t3),
                catmullRom(p0.z, p1.z, p2.z, p3.z, t, t2, t3));
    }

    private static double catmullRom(double p0, double p1, double p2, double p3,
                                     double t, double t2, double t3) {
        return 0.5 * (2.0 * p1
                + (-p0 + p2) * t
                + (2.0 * p0 - 5.0 * p1 + 4.0 * p2 - p3) * t2
                + (-p0 + 3.0 * p1 - 3.0 * p2 + p3) * t3);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose,
                               float x, float y, float z, int argb) {
        buffer.addVertex(pose, x, y, z).setColor(argb);
    }
}
