package com.mg.field.client;

import com.mg.field.FieldMod;
import com.mg.field.config.FieldClientConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Util;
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

    /** 头尾之间的色相差（度）。0 = 整条同色，40 = 尾巴偏冷/头偏暖。 */
    private static final float HUE_SPREAD = 0.0f;
    /** 色相绕一圈需要多少秒。0 = 不变色；8~12 是比较舒服的缓慢流动。 */
    private static final float HUE_CYCLE_SECONDS = 10.0f;
    /** 头部的饱和度：越低越接近白热，加法混合下会显得更亮。尾部饱和度来自配置颜色。 */
    private static final float SATURATION_HEAD = 0.20f;

    // ------------------------------------------------------------------ 外层

    /** 外层头部截面半边长（格）。比内层明显更粗，形成一圈光晕。 */
    private static final float OUTER_HEAD_HALF_WIDTH = 0.48f;
    /** 外层尾部截面半边长（格）。 */
    private static final float OUTER_TAIL_HALF_WIDTH = 0.10f;
    /** 外层最大不透明度：比内层暗，避免把内层糊住。 */
    private static final int OUTER_MAX_ALPHA = 110;
    /** 外层沿整条轨迹一共拧几圈。0 = 不扭。 */
    private static final float OUTER_TWIST_TURNS = 1.0f;
    /** 外层每秒自转几圈。0 = 不转。 */
    private static final float OUTER_SPIN_TURNS_PER_SECOND = 0.25f;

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

        // ---------------- 内层：颜色来自配置（尾部用配置饱和度，头部偏向白热） ----------------
        // 命中后的"消失"是收束而不是整体变淡：按剩余比例从尾部裁掉一段，可见部分越来越短
        float remaining = Math.max(0.0f, Math.min(1.0f, state.fade));
        int start = remaining >= 1.0f
                ? 0
                : Math.min(count - 1, (int) ((1.0f - remaining) * (count - 1)));
        float[] innerHsv = rgbToHsv(FieldClientConfig.trailInnerRgb);
        float innerHue = innerHsv[0];
        float innerSaturation = innerHsv[1];
        float[] innerWidth = new float[count];
        int[] innerColors = new int[count];
        float hueShift = HUE_CYCLE_SECONDS > 0.0f
                ? (Util.getMillis() / 1000.0f % HUE_CYCLE_SECONDS) / HUE_CYCLE_SECONDS * 360.0f
                : 0.0f;
        for (int i = 0; i < count; i++) {
            float t = (float) i / (count - 1);
            innerWidth[i] = TAIL_HALF_WIDTH + (HEAD_HALF_WIDTH - TAIL_HALF_WIDTH) * t * t;
            // 尾部别直接归零，否则短轨迹时几乎什么都看不到
            int alpha = (int) (MAX_ALPHA * (0.30f + 0.70f * t * t));
            // 头部接近白热、尾部用配置里的饱和度：看起来像一道带颜色的热光
            float hue = innerHue + HUE_SPREAD * (t - 0.5f) + hueShift;
            float saturation = innerSaturation + (SATURATION_HEAD - innerSaturation) * t;
            innerColors[i] = hsvToArgb(hue, saturation, 1.0f, alpha);
        }

        // ---------------- 外层：更粗、颜色来自配置、边扭边转 ----------------
        float[] outerWidth = new float[count];
        int[] outerColors = new int[count];
        int outerRgb = FieldClientConfig.trailOuterRgb;
        for (int i = 0; i < count; i++) {
            float t = (float) i / (count - 1);
            outerWidth[i] = OUTER_TAIL_HALF_WIDTH + (OUTER_HEAD_HALF_WIDTH - OUTER_TAIL_HALF_WIDTH) * t * t;
            int alpha = (int) (OUTER_MAX_ALPHA * (0.25f + 0.75f * t * t));
            outerColors[i] = (alpha << 24) | outerRgb;
        }

        // 外层截面沿轨迹逐渐拧转，再叠加一点随时间自转，看起来像一圈绕着光柱转的方框
        float twist = OUTER_TWIST_TURNS * (float) (Math.PI * 2.0);
        float spin = OUTER_SPIN_TURNS_PER_SECOND > 0.0f
                ? (Util.getMillis() / 1000.0f) * OUTER_SPIN_TURNS_PER_SECOND * (float) (Math.PI * 2.0)
                : 0.0f;
        float[] onx = new float[count];
        float[] ony = new float[count];
        float[] onz = new float[count];
        float[] obx = new float[count];
        float[] oby = new float[count];
        float[] obz = new float[count];
        buildTwistedFrames(nx, ny, nz, bx, by, bz, count, twist, spin, onx, ony, onz, obx, oby, obz);

        if (debugCount < 3) {
            debugCount++;
            FieldMod.LOGGER.info(
                    "[field] 轨迹棱柱 #{}: 采样点={} 细分后={} 内层头半宽={} 外层头半宽={} 外层扭转={} 圈 外层自转={} 圈/秒",
                    debugCount, raw.size(), count, innerWidth[count - 1], outerWidth[count - 1],
                    OUTER_TWIST_TURNS, OUTER_SPIN_TURNS_PER_SECOND);
        }

        collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, buffer) -> {
            emitTube(buffer, pose, px, py, pz, nx, ny, nz, bx, by, bz, count, start, innerWidth, innerColors);
            emitTube(buffer, pose, px, py, pz, onx, ony, onz, obx, oby, obz, count, start, outerWidth, outerColors);

            if (!lambdaLogged) {
                lambdaLogged = true;
                FieldMod.LOGGER.info("[field] 轨迹棱柱: lambda 已执行，起点={} 可见段={} 个（内层+外层）",
                        start, (count - 1 - start) * 8);
            }
        });
    }

    /**
     * 把一段方形棱柱的所有侧面写进缓冲。
     *
     * @param nx/ny/nz 截面「法向」轴
     * @param bx/by/bz 截面「副法向」轴（与法向一起张成截面平面）
     * @param start    从第几个点开始画；命中收束时这里会逐渐向后移，可见部分越来越短
     */
    private static void emitTube(VertexConsumer buffer, PoseStack.Pose pose,
                                 float[] px, float[] py, float[] pz,
                                 float[] nx, float[] ny, float[] nz,
                                 float[] bx, float[] by, float[] bz,
                                 int count, int start, float[] halfWidth, int[] colors) {
        for (int i = start; i < count - 1; i++) {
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
    }

    /** 把基础坐标系绕切向旋转 {@code twistTotal * t + spin}，得到外层的截面坐标系。 */
    private static void buildTwistedFrames(float[] nx, float[] ny, float[] nz,
                                           float[] bx, float[] by, float[] bz,
                                           int count, float twistTotal, float spin,
                                           float[] onx, float[] ony, float[] onz,
                                           float[] obx, float[] oby, float[] obz) {
        for (int i = 0; i < count; i++) {
            float t = count == 1 ? 0.0f : (float) i / (count - 1);
            float angle = twistTotal * t + spin;
            float c = (float) Math.cos(angle);
            float s = (float) Math.sin(angle);
            onx[i] = nx[i] * c + bx[i] * s;
            ony[i] = ny[i] * c + by[i] * s;
            onz[i] = nz[i] * c + bz[i] * s;
            obx[i] = -nx[i] * s + bx[i] * c;
            oby[i] = -ny[i] * s + by[i] * c;
            obz[i] = -nz[i] * s + bz[i] * c;
        }
    }

    /**
     * RGB → HSV（返回值数组：h 度、s 0..1、v 0..1）。
     *
     * <p>配置里给的是 #RRGGBB，而内层的光效是按「色相 + 饱和度」插值的，
     * 所以渲染前先换算一次。</p>
     */
    private static float[] rgbToHsv(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;

        float hue;
        if (delta < 1.0e-6f) {
            hue = 0.0f;
        } else if (max == r) {
            hue = 60.0f * (((g - b) / delta) % 6.0f);
        } else if (max == g) {
            hue = 60.0f * ((b - r) / delta + 2.0f);
        } else {
            hue = 60.0f * ((r - g) / delta + 4.0f);
        }
        if (hue < 0.0f) {
            hue += 360.0f;
        }
        float saturation = max <= 0.0f ? 0.0f : delta / max;
        return new float[]{hue, saturation, max};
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

    /**
     * HSV → ARGB。色相可以超出 0..360，内部取模；饱和度和明度会被夹到 0..1。
     *
     * <p>自己实现而不是用 {@code java.awt.Color}，免得给客户端代码引入 AWT 依赖。</p>
     */
    private static int hsvToArgb(float hueDegrees, float saturation, float value, int alpha) {
        float hue = (hueDegrees % 360.0f + 360.0f) % 360.0f / 60.0f;
        float s = Math.max(0.0f, Math.min(1.0f, saturation));
        float v = Math.max(0.0f, Math.min(1.0f, value));

        int sector = (int) hue;
        float f = hue - sector;
        float p = v * (1.0f - s);
        float q = v * (1.0f - s * f);
        float t = v * (1.0f - s * (1.0f - f));

        float r;
        float g;
        float b;
        switch (sector) {
            case 0 -> {
                r = v;
                g = t;
                b = p;
            }
            case 1 -> {
                r = q;
                g = v;
                b = p;
            }
            case 2 -> {
                r = p;
                g = v;
                b = t;
            }
            case 3 -> {
                r = p;
                g = q;
                b = v;
            }
            case 4 -> {
                r = t;
                g = p;
                b = v;
            }
            default -> {
                r = v;
                g = p;
                b = q;
            }
        }
        return ((alpha & 0xFF) << 24)
                | ((int) (r * 255.0f) << 16)
                | ((int) (g * 255.0f) << 8)
                | (int) (b * 255.0f);
    }
}
