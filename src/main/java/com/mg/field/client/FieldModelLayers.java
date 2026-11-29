package com.mg.field.client;

import com.mg.field.FieldMod;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.Identifier;

/** 自定义模型层。 */
public final class FieldModelLayers {

    /** 铁球：暂时化用硫方怪的模型。 */
    public static final ModelLayerLocation IRON_BALL = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(FieldMod.MODID, "iron_ball"), "main");

    private FieldModelLayers() {
    }
}
