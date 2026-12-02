package com.theneru.knocker.ai;

import com.theneru.knocker.entity.KnockerEntity;
import com.theneru.knocker.entity.KnockerNav;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;

/**
 * Working memory between replies: actions and their real outcomes, short notes about
 * what just happened, the conversation language, and which dimensions Knocker has
 * personally visited (as opposed to merely knowing they exist).
 */
public final class KnockerMind {
    private static final int NOTE_TTL = 20 * 60 * 3;

    private record Note(String text, int tick) {
    }

    private final KnockerEntity knocker;
    private final Deque<ActionRecord> actions = new ArrayDeque<>();
    private final Deque<Note> notes = new ArrayDeque<>();
    private final Set<String> visitedDims = new LinkedHashSet<>();
    private Lang lang = Lang.RU;

    public KnockerMind(KnockerEntity knocker) {
        this.knocker = knocker;
    }

    public Lang lang() {
        return lang;
    }

    public Lang updateLang(String playerText) {
        Lang forced = Lang.fromConfig(com.theneru.knocker.KnockerConfig.replyLanguage, null);
        lang = forced != null ? forced : Lang.detect(playerText, lang);
        return lang;
    }

    public void note(String text) {
        notes.addLast(new Note(text, knocker.tickCounter));
        while (notes.size() > 5) {
            notes.removeFirst();
        }
    }

    public ActionRecord record(ActionRecord r) {
        actions.addLast(r);
        while (actions.size() > 6) {
            actions.removeFirst();
        }
        return diag(r);
    }

    private static ActionRecord diag(ActionRecord r) {
        AiDiagnostics.lastAction = r.action.id + (r.target.isEmpty() ? "" : " " + r.target);
        AiDiagnostics.lastActionResult = r.status().ru + (r.detail().isEmpty() ? "" : ": " + r.detail());
        return r;
    }

    public String visitedDimensions() {
        return visitedDims.isEmpty() ? "пока только здесь" : String.join(", ", visitedDims);
    }

    /** Lines for the СЕЙЧАС block of the prompt. */
    public List<String> contextLines(int now) {
        List<String> out = new ArrayList<>();
        for (ActionRecord r : actions) {
            if (now - r.updatedTick() < 20 * 60 * 5) {
                out.add("Твоё действие: " + r.describe());
            }
        }
        for (Note n : notes) {
            if (now - n.tick() < NOTE_TTL) {
                out.add(n.text());
            }
        }
        return out;
    }

    /** Called once a second: follows running actions to their real result. */
    public void tick(PlayerEntity player) {
        if (knocker.tickCounter % 20 != 0) {
            return;
        }
        visitedDims.add(WorldSnapshot.dimensionName(knocker.getWorld().getRegistryKey()));
        KnockerNav.Mode mode = knocker.getNav().getMode();
        for (ActionRecord r : actions) {
            if (r.status() != ActionRecord.Status.RUNNING) {
                continue;
            }
            int now = knocker.tickCounter;
            switch (r.action) {
                case COME -> {
                    if (mode != KnockerNav.Mode.COME) {
                        boolean near = player != null && WorldSnapshot.sameDimension(knocker, player) && knocker.distanceTo(player) <= 4.5F;
                        diag(r.set(near ? ActionRecord.Status.DONE : ActionRecord.Status.FAILED, near ? "дошёл до игрока" : "не смог дойти", now));
                    }
                }
                case FOLLOW -> {
                    if (mode != KnockerNav.Mode.FOLLOW) {
                        diag(r.set(ActionRecord.Status.DONE, "перестал идти следом", now));
                    }
                }
                case STAY -> {
                    if (mode != KnockerNav.Mode.STAY) {
                        diag(r.set(ActionRecord.Status.DONE, "больше не ждёт на месте", now));
                    }
                }
                case GO_HOME -> {
                    if (mode != KnockerNav.Mode.HOME) {
                        diag(r.set(ActionRecord.Status.DONE, "дошёл до дома или прекратил", now));
                    }
                }
                case ESCORT -> {
                    if (mode != KnockerNav.Mode.ESCORT) {
                        diag(r.set(ActionRecord.Status.DONE, "провёл или прекратил", now));
                    }
                }
                case HOLD_HAND -> {
                    if (mode != KnockerNav.Mode.HAND) {
                        diag(r.set(ActionRecord.Status.DONE, "отпустил руку", now));
                    }
                }
                case GIVE_SPACE -> {
                    if (now - r.startedTick > 60) {
                        diag(r.set(ActionRecord.Status.DONE, "отошёл в сторону", now));
                    }
                }
                default -> {
                }
            }
        }
    }

    public void writeNbt(NbtCompound nbt) {
        NbtList list = new NbtList();
        for (String d : visitedDims) {
            list.add(NbtString.of(d));
        }
        NbtCompound mind = new NbtCompound();
        mind.put("VisitedDims", list);
        mind.putString("Lang", lang.name());
        nbt.put("KnockerMind", mind);
    }

    public void readNbt(NbtCompound nbt) {
        if (!nbt.contains("KnockerMind")) {
            return;
        }
        NbtCompound mind = nbt.getCompound("KnockerMind");
        visitedDims.clear();
        NbtList list = mind.getList("VisitedDims", NbtElement.STRING_TYPE);
        for (int i = 0; i < list.size(); i++) {
            visitedDims.add(list.getString(i));
        }
        try {
            lang = Lang.valueOf(mind.getString("Lang"));
        } catch (IllegalArgumentException e) {
            lang = Lang.RU;
        }
    }
}
