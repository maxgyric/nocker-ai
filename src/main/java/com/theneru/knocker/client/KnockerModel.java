package com.theneru.knocker.client;

import com.theneru.knocker.entity.KnockerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

public class KnockerModel extends GeoModel<KnockerEntity> {
    private static final Identifier MODEL = Identifier.of("aiknocker", "geo/entity/knocker.geo.json");
    private static final Identifier ANIMATIONS = Identifier.of("aiknocker", "animations/entity/knocker.animation.json");
    private static final Identifier DEFAULT = tex("knocker");
    private static final Identifier ANGRY = tex("knocker_angry");
    private static final Identifier THEFT = tex("knocker_theft");
    private static final Identifier PYRO = tex("knocker_pyro");
    private static final Identifier PSY = tex("knocker_psy");
    private static final float CROUCH_TILT = -0.45F;

    private static Identifier tex(String name) {
        return Identifier.of("aiknocker", "textures/entity/" + name + ".png");
    }

    public Identifier getModelResource(KnockerEntity animatable) {
        return MODEL;
    }

    public Identifier getTextureResource(KnockerEntity animatable) {
        return switch (animatable.getLook()) {
            case DEFAULT -> DEFAULT;
            case ANGRY -> ANGRY;
            case THEFT -> THEFT;
            case PYRO -> PYRO;
            case PSY -> PSY;
        };
    }

    public Identifier getAnimationResource(KnockerEntity animatable) {
        return ANIMATIONS;
    }

    public void setCustomAnimations(KnockerEntity animatable, long instanceId, AnimationState<KnockerEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);
        GeoBone head = this.getAnimationProcessor().getBone("head");
        if (head != null && !animatable.isDead()) {
            float yaw = MathHelper.wrapDegrees(animatable.getHeadYaw() - animatable.getBodyYaw());
            float pitch = animatable.getPitch();
            head.setRotY(head.getRotY() + yaw * (float) (Math.PI / 180.0));
            head.setRotX(head.getRotX() + pitch * (float) (Math.PI / 180.0));
            float t = (float)animatable.age + animationState.getPartialTick();
            int nod = animatable.getNod();
            if (nod == 1) {
                head.setRotX(head.getRotX() + MathHelper.sin(t * 0.7F) * 0.35F);
            } else if (nod == 2) {
                head.setRotY(head.getRotY() + MathHelper.sin(t * 0.7F) * 0.45F);
            }

            if (animatable.isCrouchingDown()) {
                GeoBone waist = this.getAnimationProcessor().getBone("waist");
                if (waist != null) {
                    waist.setRotX(waist.getRotX() + -0.45F);
                }

                head.setRotX(head.getRotX() - -0.45F);
            }
        }
    }
}
