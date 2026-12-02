package com.theneru.knocker.client;

import com.theneru.knocker.entity.KnockerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.render.entity.EntityRendererFactory.Context;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;

public class KnockerRenderer extends GeoEntityRenderer<KnockerEntity> {
    public KnockerRenderer(Context context) {
        super(context, new KnockerModel());
        this.shadowRadius = 0.5F;
        this.addRenderLayer(new AutoGlowingGeoLayer(this));
        this.addRenderLayer(
            new BlockAndItemGeoLayer<KnockerEntity>(this) {
                @Nullable
                protected ItemStack getStackForBone(GeoBone bone, KnockerEntity animatable) {
                    String var3 = bone.getName();

                    return switch (var3) {
                        case "rightItem" -> animatable.getMainHandStack();
                        case "leftItem" -> animatable.getOffHandStack();
                        default -> null;
                    };
                }

                protected ModelTransformationMode getTransformTypeForStack(GeoBone bone, ItemStack stack, KnockerEntity animatable) {
                    return bone.getName().equals("leftItem") ? ModelTransformationMode.THIRD_PERSON_LEFT_HAND : ModelTransformationMode.THIRD_PERSON_RIGHT_HAND;
                }

                protected void renderStackForBone(
                    MatrixStack poseStack,
                    GeoBone bone,
                    ItemStack stack,
                    KnockerEntity animatable,
                    VertexConsumerProvider bufferSource,
                    float partialTick,
                    int packedLight,
                    int packedOverlay
                ) {
                    poseStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90.0F));
                    super.renderStackForBone(poseStack, bone, stack, animatable, bufferSource, partialTick, packedLight, packedOverlay);
                }
            }
        );
    }
}
