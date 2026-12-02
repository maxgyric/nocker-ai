package com.theneru.knocker.ai;

import com.theneru.knocker.entity.KnockerEntity;
import com.theneru.knocker.entity.KnockerMood;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Runs an action that {@link PlanRules} accepted, through the mod's existing mechanics,
 * before Knocker says anything about it. Server thread only.
 */
public final class ActionExecutor {
    private ActionExecutor() {
    }

    public static ActionRecord execute(KnockerEntity k, PlayerEntity p, PlanRules.Decision d) {
        int now = k.tickCounter;
        AiAction a = d.action();
        ActionRecord r = new ActionRecord(a, d.target(), now).set(ActionRecord.Status.ACCEPTED, "", now);
        if (a.physical() || a == AiAction.LOOK) {
            // Early-phase scares (peeking from trees, vanishing when looked at, far teleports)
            // must not cancel something Knocker has just agreed to do.
            k.beginAgreedAction(20 * 60);
        }
        switch (a) {
            case NONE:
                return r.set(ActionRecord.Status.DONE, "", now);
            case COME:
                k.getNav().startComeAction(p, d.cautious());
                return r.set(ActionRecord.Status.RUNNING, d.cautious() ? "осторожно иду к игроку, остановлюсь в нескольких шагах" : "иду к игроку пешком", now);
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
                return r.set(ActionRecord.Status.DONE, "смотрю на игрока", now);
            case GO_HOME:
                return k.getNav().goHomeAction(p)
                    ? r.set(ActionRecord.Status.RUNNING, "иду к дому", now)
                    : r.set(ActionRecord.Status.FAILED, "дом не найден", now);
            case ESCORT: {
                String err = k.getNav().escortTo(p, d.target());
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
                    : r.set(ActionRecord.Status.FAILED, "недавно уже дарил, сейчас нечего", now);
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
                return r.set(ActionRecord.Status.DONE, "танцую", now);
            default:
                return r.set(ActionRecord.Status.CANCELLED, "неизвестное действие", now);
        }
    }

    /** Body language for a line: gesture animation and a lasting mood tint. */
    public static void express(KnockerEntity k, Emotion emotion, Gesture gesture) {
        switch (gesture) {
            case NOD_YES -> k.getGestures().nod(1);
            case NOD_NO -> k.getGestures().nod(2);
            case NONE -> {
            }
            default -> k.playAction(gesture.animation);
        }
        if (k.getMood().isSulking()) {
            return;
        }
        switch (emotion) {
            case JOY, GRATEFUL, PLAYFUL, PROUD, TENDER -> k.getMood().set(KnockerMood.Mood.HAPPY, 90);
            case SAD, NOSTALGIC -> k.getMood().set(KnockerMood.Mood.SAD, 90);
            case ANGRY, IRRITATED -> k.getMood().set(KnockerMood.Mood.ANGRY, 60);
            default -> {
            }
        }
    }
}
