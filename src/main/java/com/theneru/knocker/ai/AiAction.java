package com.theneru.knocker.ai;

import java.util.Locale;

/**
 * The fixed set of game actions the language model may choose from.
 * The model never runs commands or code: it names one of these, and
 * {@link ActionExecutor} validates it against the real game state.
 */
public enum AiAction {
    NONE("none", 0, "ничего не делать", "нет", "ничего"),
    COME("come", 1, "подойти к игроку пешком", "подойти", "иду", "approach", "go_to_player"),
    FOLLOW("follow", 1, "идти следом за игроком, пока он не скажет остановиться", "следовать", "follow_player"),
    STAY("stay", 0, "остаться на этом месте и ждать", "ждать", "wait", "стоять"),
    STOP("stop", 0, "прекратить то, что ты сейчас делаешь", "остановиться", "cancel"),
    GIVE_SPACE("give_space", 0, "отойти подальше и дать игроку побыть одному", "отойти", "leave", "go_away", "уйти"),
    LOOK("look", 0, "повернуться и посмотреть на игрока", "посмотреть", "look_at_player"),
    GO_HOME("go_home", 2, "пойти в дом игрока (если ты знаешь, где он)", "домой", "home"),
    ESCORT("escort", 1, "проводить игрока к месту; target: village, mineshaft, portal, ship или home", "проводить", "guide", "lead"),
    PROTECT("protect", 1, "защитить игрока от враждебного моба рядом", "защитить", "defend", "fight"),
    GIFT_FOOD("gift_food", 2, "принести игроку еду из своих запасов", "подарок", "gift", "give_food", "food"),
    HUG("hug", 2, "обнять игрока (нужно стоять рядом)", "обнять"),
    HOLD_HAND("hold_hand", 2, "взять игрока за руку и идти рядом", "за руку", "hand"),
    SIT("sit", 2, "сесть рядом с игроком", "сесть", "sit_down"),
    DANCE("dance", 3, "потанцевать рядом с игроком", "танцевать");

    public final String id;
    /** Lowest phase ordinal (0 = WATCHER) in which the action is offered. */
    public final int minPhase;
    public final String description;
    private final String[] aliases;

    AiAction(String id, int minPhase, String description, String... aliases) {
        this.id = id;
        this.minPhase = minPhase;
        this.description = description;
        this.aliases = aliases;
    }

    public boolean physical() {
        return this != NONE && this != LOOK && this != STOP;
    }

    public static AiAction parse(String raw) {
        if (raw == null) {
            return NONE;
        }
        String s = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        if (s.isEmpty()) {
            return NONE;
        }
        for (AiAction a : values()) {
            if (a.id.equals(s)) {
                return a;
            }
        }
        String spaced = s.replace('_', ' ');
        for (AiAction a : values()) {
            for (String alias : a.aliases) {
                String al = alias.replace('_', ' ');
                if (spaced.equals(al) || spaced.startsWith(al)) {
                    return a;
                }
            }
        }
        return NONE;
    }

    public static String[] ids() {
        AiAction[] v = values();
        String[] out = new String[v.length];
        for (int i = 0; i < v.length; i++) {
            out[i] = v[i].id;
        }
        return out;
    }
}
