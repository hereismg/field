package com.mg.field.core;

/**
 * 六种方块种类，以及在 demo 里验证过的默认规格。
 *
 * <p>纯数据：具体怎么把 spec 算成格子上的向量，在 M1 实现。</p>
 */
public enum FieldKind {
    /** 吸引：指向方块，恒定强度。 */
    A("吸引", new FieldSpec(3, FieldSpec.Mode.RADIAL, 1f, 1f, FieldSpec.Falloff.CONSTANT)),
    /** 排斥：背离方块。 */
    R("排斥", new FieldSpec(3, FieldSpec.Mode.RADIAL, -1f, 1f, FieldSpec.Falloff.CONSTANT)),
    /** 旋度：绕方块切向。 */
    C("旋度", new FieldSpec(3, FieldSpec.Mode.TANGENTIAL, 1f, 1f, FieldSpec.Falloff.CONSTANT)),
    /** 长程：1/r。 */
    L("长程", new FieldSpec(3, FieldSpec.Mode.RADIAL, 1f, 1f, FieldSpec.Falloff.INVERSE)),
    /** 短程：1/r²。 */
    S("短程", new FieldSpec(3, FieldSpec.Mode.RADIAL, 1f, 1f, FieldSpec.Falloff.INVERSE_SQUARE)),
    /** 黏滞：只写标量场 B。 */
    B("黏滞", new FieldSpec(3, FieldSpec.Mode.SCALAR, 1f, 1f, FieldSpec.Falloff.LINEAR));

    private final String label;
    private final FieldSpec spec;

    FieldKind(String label, FieldSpec spec) {
        this.label = label;
        this.spec = spec;
    }

    /** 中文名，用于命令输出和物品提示。 */
    public String label() {
        return label;
    }

    public FieldSpec spec() {
        return spec;
    }

    /** 所有种类的规格，采样时用来确定扫描半径。 */
    public static java.util.List<FieldSpec> specs() {
        FieldKind[] all = values();
        java.util.List<FieldSpec> list = new java.util.ArrayList<>(all.length);
        for (FieldKind kind : all) {
            list.add(kind.spec());
        }
        return list;
    }
}
