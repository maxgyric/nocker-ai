package com.theneru.knocker.ai;

import com.theneru.knocker.entity.KnockerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Validates an action chosen by the model against the real game state and, if it is possible,
 * runs it through the mod's existing mechanics. Runs on the server thread only.
 */
public final class ActionExecutor {
    private ActionExecutor() {
    }

    /** @return null when the action is possible, otherwise a short reason for the model and diagnostics. */
    public static String validate(KnockerEntity k, PlayerEntity p, AiAction a, String target) {
        if (a == AiAction.NONE) {
            return null;
        }
        int phase = k.getPhase().ordinal();
        if (phase < a.minPhase) {
            return "в этой фазе ты так ещё не делаешь";
        }
        if (k.getEnding().isActive()) {
            return "сейчас идут события концовки";
        }
        if (a.physical()) {
            if (k.isAway()) {
                return "ты сейчас далеко, бродишь сам по себе";
            }
            if (!WorldSnapshot.sameDimension(k, p)) {
                return "вы в разных измерениях";
            }
        }
        float dist = WorldSnapshot.sameDimension(k, p) ? k.distanceTo(p) : Float.MAX_VALUE;
        switch (a) {
            case COME:
                if (dist > 160.0F) {
                    return "слишком далеко, чтобы дойти";
                }
                break;
            case FOLLOW:
            case ESCORT:
                if (dist > 48.0F) {
                    return "ты слишком далеко от игрока, сначала нужно подойти";
                }
                break;
            case GO_HOME:
                if (k.getHomePos() == null) {
                    return "ты не знаешь, где дом игрока";
                }
                break;
            case PROTECT:
                if (p.getWorld().getOtherEntities(p, p.getBoundingBox().expand(16.0), e -> e instanceof Monster && e.isAlive()).isEmpty()) {
                    return "рядом с игроком нет враждебных мобов";
                }
                break;
            case GIFT_FOOD:
                if (dist > 6.0F) {
                    return "ты далеко от игрока, сначала нужно подойти";
                }
                break;
            case HUG:
            case SIT:
            case DANCE:
                if (k.getMind().personality().get(Personality.Trait.TRUST) < 30.0) {
                    return "ты ещё не настолько доверяешь игроку";
                }
                if (dist > 5.0F) {
                    return "ты далеко от игрока, сначала нужно подойти";
                }
                if (k.getMood().isSulking()) {
                    return "ты обижен";
                }
                break;
            case HOLD_HAND:
                if (k.getMind().personality().get(Personality.Trait.TRUST) < 30.0) {
                    return "ты ещё не настолько доверяешь игроку";
                }
                if (dist > 10.0F) {
                    return "ты далеко от игрока, сначала нужно подойти";
                }
                break;
            default:
                break;
        }
        return null;
    }

    public static ActionRecord run(KnockerEntity k, PlayerEntity p, AiAction a, String target) {
        int now = k.tickCounter;
        ActionRecord r = new ActionRecord(a, target, now).set(ActionRecord.Status.CHECKING, "", now);
        String why = validate(k, p, a, target);
        if (why != null) {
            return r.set(ActionRecord.Status.REJECTED, why, now);
        }
        r.set(ActionRecord.Status.ACCEPTED, "", now);
        switch (a) {
            case NONE:
                return r.set(ActionRecord.Status.DONE, "", now);
            case COME:
                if (k.distanceTo(p) <= 3.0F) {
                    k.getLookControl().lookAt(p, 30.0F, 30.0F);
                    return r.set(ActionRecord.Status.DONE, "уже рядом", now);
                }
                k.getNav().startComeAction(p);
                return r.set(ActionRecord.Status.RUNNING, "иду к игроку пешком", now);
            case FOLLOW:
                k.getNav().startFollow(p, 20 * 60 * 3);
                return r.set(ActionRecord.Status.RUNNING, "иду следом", now);
            case STAY:
                k.getNav().stay(p);
                return r.set(ActionRecord.Status.RUNNING, "жду на месте", now);
            case STOP:
                k.getNav().stop();
                k.getNavigation().stop();
                return r.set(ActionRecord.Status.DONE, "остановился", now);
            case GIVE_SPACE:
                k.getNav().stop();
                k.getKnockerMovement().pauseFollow(p, 20 * 60);
                return r.set(ActionRecord.Status.RUNNING, "отхожу", now);
            case LOOK:
                k.getLookControl().lookAt(p, 30.0F, 30.0F);
                return r.set(ActionRecord.Status.DONE, "посмотрел на игрока", now);
            case GO_HOME:
                return k.getNav().goHomeAction(p)
                    ? r.set(ActionRecord.Status.RUNNING, "иду к дому", now)
                    : r.set(ActionRecord.Status.FAILED, "дом не найден", now);
            case ESCORT: {
                String err = k.getNav().escortTo(p, target);
                return err == null
                    ? r.set(ActionRecord.Status.RUNNING, "веду игрока", now)
                    : r.set(ActionRecord.Status.FAILED, err, now);
            }
            case PROTECT:
                return k.getGuard().help(p)
                    ? r.set(ActionRecord.Status.DONE, "напал на моба", now)
                    : r.set(ActionRecord.Status.FAILED, "угрозы не нашлось", now);
            case GIFT_FOOD:
                return k.getItems().aiGift(p)
                    ? r.set(ActionRecord.Status.DONE, "отдал игроку еду", now)
                    : r.set(ActionRecord.Status.FAILED, "сейчас нечего дарить, недавно уже дарил", now);
            case HUG:
                k.getActions().performQuiet(p, 0);
                return r.set(ActionRecord.Status.DONE, "обнял", now);
            case HOLD_HAND:
                k.getActions().performQuiet(p, 1);
                return r.set(ActionRecord.Status.RUNNING, "держу за руку", now);
            case SIT:
                k.getActions().performQuiet(p, 2);
                return r.set(ActionRecord.Status.DONE, "сел рядом", now);
            case DANCE:
                k.getActions().performQuiet(p, 3);
                return r.set(ActionRecord.Status.DONE, "потанцевал", now);
            default:
                return r.set(ActionRecord.Status.CANCELLED, "неизвестное действие", now);
        }
    }

    /** Applies the body-language part of a decision: gesture animation and lasting mood. */
    public static void express(KnockerEntity k, KnockerDecision d) {
        switch (d.gesture()) {
            case NOD_YES -> k.getGestures().nod(1);
            case NOD_NO -> k.getGestures().nod(2);
            case NONE -> {
            }
            default -> k.playAction(d.gesture().animation);
        }
        if (k.getMood().isSulking()) {
            return;
        }
        switch (d.emotion()) {
            case JOY, GRATEFUL, PLAYFUL, PROUD, TENDER -> k.getMood().set(com.theneru.knocker.entity.KnockerMood.Mood.HAPPY, 90);
            case SAD, NOSTALGIC -> k.getMood().set(com.theneru.knocker.entity.KnockerMood.Mood.SAD, 90);
            case ANGRY, IRRITATED -> k.getMood().set(com.theneru.knocker.entity.KnockerMood.Mood.ANGRY, 60);
            default -> {
            }
        }
    }

    static boolean isHostile(Entity e) {
        return e instanceof Monster;
    }
}
