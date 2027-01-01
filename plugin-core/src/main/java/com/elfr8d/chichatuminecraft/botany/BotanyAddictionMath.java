package com.elfr8d.chichatuminecraft.botany;

/**
 * Matemática pura (100% libre de Bukkit, testeable en JUnit 5) para la enfermedad
 * <b>Adicción</b> de Genética Botánica:
 * - Cuenta por porro entero (3 caladas = 1 porro; cogollo entero = 1 porro = 3 unidades).
 * - Al completar 4 porros seguidos (12 unidades) se contrae Adicción.
 * - A partir del 7.º porro seguido (21+ unidades), cada porro completado tiene 10% fijo de insta-kill.
 * - Abstinencia: tras 60s sin Viaje/Bajón, quita medio corazón (1.0 HP) cada 15s (piso 2.0 HP, nunca mata).
 * - Cura: aguantar 8 min (480s) sin fumar, o 40% al morir (100% si muere por sobredosis fatal).
 */
public final class BotanyAddictionMath {

    public static final int DEFAULT_PUFFS_PER_JOINT = 3;
    public static final int DEFAULT_ADDICTION_JOINTS = 4;
    public static final int DEFAULT_INSTAKILL_JOINTS = 7;
    public static final double DEFAULT_INSTAKILL_CHANCE = 0.10;
    public static final int DEFAULT_CURE_SECONDS = 480;
    public static final int DEFAULT_WITHDRAWAL_GRACE_SECONDS = 60;
    public static final int DEFAULT_WITHDRAWAL_INTERVAL_SECONDS = 15;
    public static final double DEFAULT_WITHDRAWAL_DAMAGE = 1.0;
    public static final double WITHDRAWAL_FLOOR_HP = 2.0;
    public static final double DEFAULT_DEATH_CURE_CHANCE = 0.40;

    private BotanyAddictionMath() {}

    public record AddictionState(
        int puffUnits,
        boolean addicted,
        long lastSmokeAtMs,
        long nextWithdrawalAtMs
    ) {
        public static final AddictionState EMPTY = new AddictionState(0, false, 0L, 0L);

        public AddictionState {
            puffUnits = Math.max(0, puffUnits);
            lastSmokeAtMs = Math.max(0L, lastSmokeAtMs);
            nextWithdrawalAtMs = Math.max(0L, nextWithdrawalAtMs);
        }

        public boolean isEmpty() {
            return puffUnits == 0 && !addicted;
        }

        public int jointsCompleted(int puffsPerJoint) {
            return puffUnits / Math.max(1, puffsPerJoint);
        }
    }

    public record SmokeAddictionResult(
        AddictionState nextState,
        boolean newlyAddicted,
        boolean fatalOverdose,
        int jointsCompleted
    ) {}

    public record WithdrawalTickResult(
        AddictionState nextState,
        boolean curedByAbstinence,
        boolean streakReset,
        boolean shouldDamage,
        double nextHealth,
        long remainingCureSeconds,
        boolean stateChanged
    ) {}

    public record DeathCureResult(
        AddictionState nextState,
        boolean cured
    ) {}

    public static SmokeAddictionResult onSmoke(
        AddictionState current,
        boolean isJointPuff,
        long nowMs,
        int puffsPerJoint,
        int addictionJoints,
        int instakillJoints,
        double instakillChance,
        int cureSeconds,
        double deathRoll01
    ) {
        int ppj = Math.max(1, puffsPerJoint);
        AddictionState base = current != null ? current : AddictionState.EMPTY;
        long cureMs = Math.max(1, cureSeconds) * 1000L;

        // Si no es adicto y ya pasó la ventana de cura, se limpia la racha previa
        if (!base.addicted() && base.lastSmokeAtMs() > 0L && nowMs - base.lastSmokeAtMs() >= cureMs) {
            base = AddictionState.EMPTY;
        }

        int delta = isJointPuff ? 1 : ppj;
        int nextPuffs = base.puffUnits() + delta;
        int joints = nextPuffs / ppj;
        boolean nowAddicted = base.addicted() || nextPuffs >= Math.max(1, addictionJoints) * ppj;
        boolean newlyAddicted = !base.addicted() && nowAddicted;

        boolean completedWholeJoint = !isJointPuff || (nextPuffs % ppj == 0);
        int instakillUnits = Math.max(1, instakillJoints) * ppj;
        boolean fatalOverdose = completedWholeJoint
            && nextPuffs >= instakillUnits
            && instakillChance > 0.0
            && Double.isFinite(deathRoll01)
            && deathRoll01 >= 0.0
            && deathRoll01 < instakillChance;

        AddictionState next = new AddictionState(nextPuffs, nowAddicted, nowMs, 0L);
        return new SmokeAddictionResult(next, newlyAddicted, fatalOverdose, joints);
    }

    public static WithdrawalTickResult tickWithdrawal(
        AddictionState current,
        boolean inTripOrCrash,
        long nowMs,
        double currentHp,
        int cureSeconds,
        int graceSeconds,
        int intervalSeconds,
        double damage
    ) {
        if (current == null || current.isEmpty()) {
            return new WithdrawalTickResult(AddictionState.EMPTY, false, false, false, currentHp, 0L, false);
        }

        long cureMs = Math.max(1, cureSeconds) * 1000L;
        long elapsed = current.lastSmokeAtMs() > 0L ? Math.max(0L, nowMs - current.lastSmokeAtMs()) : 0L;

        // Cura / reset tras completar el tiempo de abstinencia
        if (current.lastSmokeAtMs() > 0L && elapsed >= cureMs) {
            if (current.addicted()) {
                return new WithdrawalTickResult(AddictionState.EMPTY, true, false, false, currentHp, 0L, true);
            }
            return new WithdrawalTickResult(AddictionState.EMPTY, false, true, false, currentHp, 0L, true);
        }

        long remainingCureSec = Math.max(0L, (cureMs - elapsed + 999L) / 1000L);

        if (!current.addicted()) {
            return new WithdrawalTickResult(current, false, false, false, currentHp, remainingCureSec, false);
        }

        // Durante Viaje o Bajón, la abstinencia está pausada
        if (inTripOrCrash) {
            if (current.nextWithdrawalAtMs() != 0L) {
                AddictionState paused = new AddictionState(current.puffUnits(), true, current.lastSmokeAtMs(), 0L);
                return new WithdrawalTickResult(paused, false, false, false, currentHp, remainingCureSec, true);
            }
            return new WithdrawalTickResult(current, false, false, false, currentHp, remainingCureSec, false);
        }

        long graceMs = Math.max(0, graceSeconds) * 1000L;
        long intervalMs = Math.max(1, intervalSeconds) * 1000L;

        // Programar gracia inicial tras terminar Viaje/Bajón
        if (current.nextWithdrawalAtMs() == 0L) {
            long firstAt = Math.max(nowMs + graceMs, current.lastSmokeAtMs() + graceMs);
            AddictionState scheduled = new AddictionState(current.puffUnits(), true, current.lastSmokeAtMs(), firstAt);
            return new WithdrawalTickResult(scheduled, false, false, false, currentHp, remainingCureSec, true);
        }

        if (nowMs >= current.nextWithdrawalAtMs()) {
            AddictionState rescheduled = new AddictionState(
                current.puffUnits(), true, current.lastSmokeAtMs(), nowMs + intervalMs
            );
            boolean canHurt = damage > 0.0 && currentHp > WITHDRAWAL_FLOOR_HP;
            double nextHp = canHurt ? Math.max(WITHDRAWAL_FLOOR_HP, currentHp - damage) : currentHp;
            return new WithdrawalTickResult(rescheduled, false, false, canHurt, nextHp, remainingCureSec, true);
        }

        return new WithdrawalTickResult(current, false, false, false, currentHp, remainingCureSec, false);
    }

    public static DeathCureResult onPlayerDeath(
        AddictionState current,
        boolean wasFatalOverdose,
        double cureRoll01,
        double deathCureChance
    ) {
        if (current == null || !current.addicted()) {
            return new DeathCureResult(current != null ? current : AddictionState.EMPTY, false);
        }
        if (wasFatalOverdose) {
            return new DeathCureResult(AddictionState.EMPTY, true);
        }
        if (deathCureChance > 0.0 && Double.isFinite(cureRoll01) && cureRoll01 >= 0.0 && cureRoll01 < deathCureChance) {
            return new DeathCureResult(AddictionState.EMPTY, true);
        }
        // Sigue adicto, pero con periodo de gracia renovado al reaparecer
        return new DeathCureResult(
            new AddictionState(current.puffUnits(), true, current.lastSmokeAtMs(), 0L),
            false
        );
    }

    public static String formatMinutesSeconds(long seconds) {
        long safe = Math.max(0L, seconds);
        long mins = safe / 60L;
        long secs = safe % 60L;
        return String.format("%d:%02d", mins, secs);
    }
}
