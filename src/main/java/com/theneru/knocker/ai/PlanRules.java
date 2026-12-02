package com.theneru.knocker.ai;

/**
 * Decides, from real game facts, what Knocker does with a requested action:
 * accept it, refuse it for a reason rooted in his phase and feelings, or report it as impossible.
 * Pure logic: the game builds {@link Facts}, the eval harness builds them from scenarios.
 */
public final class PlanRules {
    public record Facts(
        int phase, boolean sameDimension, float distance, boolean away, boolean sulking,
        double trust, boolean homeKnown, boolean hostileNear, boolean endingActive
    ) {
    }

    public enum Verdict { NONE, ACCEPT, REFUSE, IMPOSSIBLE }

    /**
     * @param action   what will actually run (may differ from the request: "hug" from afar becomes "come")
     * @param cautious phase 1 approach: stops a few blocks away
     */
    public record Decision(Verdict verdict, AiAction requested, AiAction action, String target, String reason, boolean cautious) {
    }

    private PlanRules() {
    }

    public static Decision decide(AiAction a, String target, Facts f) {
        if (a == null || a == AiAction.NONE) {
            return none();
        }
        // "Follow me to the mine" is an escort when a destination is named.
        if (a == AiAction.FOLLOW && target != null && !target.isBlank()) {
            a = AiAction.ESCORT;
        }
        // Turning to look only makes sense when the player is in sight range.
        if (a == AiAction.LOOK && (!f.sameDimension() || f.away() || f.distance() > 48.0F)) {
            return none();
        }
        if (f.endingActive()) {
            return impossible(a, target, "сейчас происходят события концовки");
        }
        if (a.physical()) {
            if (f.away()) {
                return impossible(a, target, "ты сейчас далеко отсюда, бродишь сам по себе");
            }
            if (!f.sameDimension()) {
                return impossible(a, target, "вы в разных измерениях, ты не можешь дойти до игрока");
            }
        }
        if (f.sulking() && a != AiAction.STOP && a != AiAction.GIVE_SPACE && a != AiAction.LOOK && a != AiAction.STAY) {
            return refuse(a, target, "ты обижен на игрока и пока не хочешь ничего для него делать");
        }
        if (f.phase() < a.minPhase) {
            return refuse(a, target, phaseReason(a));
        }
        boolean touch = a == AiAction.HUG || a == AiAction.HOLD_HAND || a == AiAction.SIT || a == AiAction.DANCE;
        if (touch && f.trust() < 30.0) {
            return refuse(a, target, "ты ещё недостаточно доверяешь игроку для этого");
        }
        int d = Math.round(f.distance());
        switch (a) {
            case COME -> {
                if (f.distance() > 160.0F) {
                    return impossible(a, target, "игрок слишком далеко (" + d + " блоков), ты не дойдёшь");
                }
                if (f.distance() <= 3.0F) {
                    return new Decision(Verdict.ACCEPT, a, AiAction.LOOK, target, "ты и так стоишь рядом с игроком", false);
                }
                return new Decision(Verdict.ACCEPT, a, a, target, "", f.phase() == 0);
            }
            case FOLLOW, ESCORT -> {
                if (f.distance() > 48.0F) {
                    return impossible(a, target, "ты далеко от игрока (" + d + " блоков), сначала надо подойти");
                }
            }
            case GO_HOME -> {
                if (!f.homeKnown()) {
                    return impossible(a, target, "ты не знаешь, где дом игрока: он ещё ни разу не спал при тебе");
                }
            }
            case PROTECT -> {
                if (!f.hostileNear()) {
                    return impossible(a, target, "рядом с игроком нет враждебных мобов");
                }
            }
            case HUG, SIT, DANCE, GIFT_FOOD, HOLD_HAND -> {
                float reach = a == AiAction.HOLD_HAND ? 10.0F : a == AiAction.GIFT_FOOD ? 6.0F : 5.0F;
                if (f.distance() > reach) {
                    if (f.distance() <= 96.0F) {
                        // Too far for the request itself: walk over first instead of pretending.
                        return new Decision(Verdict.ACCEPT, a, AiAction.COME, target, "сначала идёшь к игроку, чтобы потом " + verb(a), f.phase() == 0);
                    }
                    return impossible(a, target, "ты слишком далеко от игрока (" + d + " блоков)");
                }
            }
            default -> {
            }
        }
        return new Decision(Verdict.ACCEPT, a, a, target, "", false);
    }

    /** What to tell the speech step about the decision. */
    public static String describe(Decision d, String outcome) {
        return switch (d.verdict()) {
            case NONE -> "игрок ни о чём не просит в игре — просто ответь ему.";
            case ACCEPT -> {
                String what = d.action() == d.requested() ? d.requested().description : d.reason();
                if (d.action() == AiAction.LOOK && d.requested() == AiAction.COME) {
                    what = "ты и так стоишь рядом с игроком, просто поворачиваешься к нему";
                }
                String how = d.cautious() ? " (осторожно: остановишься в нескольких шагах, ближе пока не подходишь)" : "";
                yield "ты согласился и УЖЕ делаешь это: " + what + how + (outcome == null || outcome.isEmpty() ? "" : " — " + outcome) + ". Скажи об этом как о том, что происходит прямо сейчас.";
            }
            case REFUSE -> "ты НЕ будешь (" + d.requested().description + "). Причина: " + d.reason() + ". Скажи, что не будешь, и назови эту причину своими словами.";
            case IMPOSSIBLE -> "ты НЕ можешь (" + d.requested().description + "). Причина: " + d.reason() + ". Честно скажи, что не можешь, и назови причину.";
        };
    }

    private static String phaseReason(AiAction a) {
        return switch (a) {
            case FOLLOW, ESCORT, GO_HOME -> "ты пока только наблюдаешь издалека и не готов ходить рядом с игроком";
            case HUG, HOLD_HAND, SIT -> "ты ещё слишком дикий и осторожный для прикосновений";
            case DANCE -> "ты ещё не понимаешь, что такое танец, и стесняешься";
            case GIFT_FOOD -> "ты ещё не понимаешь, зачем отдавать свои вещи";
            case PROTECT -> "ты ещё боишься вмешиваться в чужие драки";
            default -> "ты к такому ещё не готов";
        };
    }

    private static String verb(AiAction a) {
        return switch (a) {
            case HUG -> "обнять его";
            case SIT -> "сесть рядом";
            case DANCE -> "потанцевать рядом";
            case GIFT_FOOD -> "отдать еду";
            case HOLD_HAND -> "взять его за руку";
            default -> "сделать то, что он просит";
        };
    }

    private static Decision none() {
        return new Decision(Verdict.NONE, AiAction.NONE, AiAction.NONE, "", "", false);
    }

    private static Decision refuse(AiAction a, String target, String reason) {
        return new Decision(Verdict.REFUSE, a, AiAction.NONE, target, reason, false);
    }

    private static Decision impossible(AiAction a, String target, String reason) {
        return new Decision(Verdict.IMPOSSIBLE, a, AiAction.NONE, target, reason, false);
    }
}
