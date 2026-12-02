package com.theneru.knocker.ai;

/** One action through its lifecycle: proposed → checked → accepted → running → done / failed / cancelled. */
public final class ActionRecord {
    public enum Status {
        PROPOSED("предложено"),
        CHECKING("проверяется"),
        ACCEPTED("принято"),
        RUNNING("выполняется"),
        DONE("выполнено"),
        PAUSED("приостановлено"),
        CANCELLED("отменено"),
        FAILED("не удалось"),
        REJECTED("невозможно");

        public final String ru;

        Status(String ru) {
            this.ru = ru;
        }

        public boolean finished() {
            return this == DONE || this == CANCELLED || this == FAILED || this == REJECTED;
        }
    }

    public final AiAction action;
    public final String target;
    public final int startedTick;
    private Status status = Status.PROPOSED;
    private String detail = "";
    private int updatedTick;

    public ActionRecord(AiAction action, String target, int tick) {
        this.action = action;
        this.target = target == null ? "" : target;
        this.startedTick = tick;
        this.updatedTick = tick;
    }

    public Status status() {
        return status;
    }

    public String detail() {
        return detail;
    }

    public int updatedTick() {
        return updatedTick;
    }

    public ActionRecord set(Status status, String detail, int tick) {
        this.status = status;
        this.detail = detail == null ? "" : detail;
        this.updatedTick = tick;
        return this;
    }

    /** "come → выполняется (иду к игроку пешком)" */
    public String describe() {
        String t = target.isEmpty() ? "" : " " + target;
        return action.id + t + " → " + status.ru + (detail.isEmpty() ? "" : " (" + detail + ")");
    }
}
