package com.example.examplemod;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Toàn bộ thông số parry. File sinh ra tại config/parryplus-common.toml.
 * Đọc giá trị bằng Config.XXX.get() ở chỗ dùng (chỉ gọi sau khi config đã load, tức là trong event game).
 */
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // ---------- general ----------
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.BooleanValue SHOW_MESSAGES;

    // ---------- guard weight (nặng tay khi giơ đỡ) ----------
    public static final ModConfigSpec.DoubleValue GUARD_MOVE_PENALTY;

    // ---------- perfect parry ----------
    public static final ModConfigSpec.IntValue PERFECT_WINDOW_TICKS;
    public static final ModConfigSpec.DoubleValue PERFECT_HEAL_PERCENT;
    public static final ModConfigSpec.IntValue ABSORPTION_TICKS;
    public static final ModConfigSpec.IntValue ABSORPTION_LEVEL;
    public static final ModConfigSpec.DoubleValue PERFECT_KNOCKBACK;
    public static final ModConfigSpec.IntValue STUN_TICKS;
    public static final ModConfigSpec.IntValue PERFECT_COOLDOWN_TICKS;

    // ---------- block (đỡ thường) ----------
    public static final ModConfigSpec.DoubleValue BLOCK_DAMAGE_REDUCTION;
    public static final ModConfigSpec.DoubleValue BLOCK_KNOCKBACK;
    public static final ModConfigSpec.IntValue BLOCK_COOLDOWN_TICKS;

    // ---------- riposte (phản công) ----------
    public static final ModConfigSpec.IntValue RIPOSTE_TICKS;
    public static final ModConfigSpec.DoubleValue RIPOSTE_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue RIPOSTE_MAX_BONUS;

    // ---------- whiff (đỡ trượt) ----------
    public static final ModConfigSpec.IntValue WHIFF_COOLDOWN_TICKS;

    // ---------- effects ----------
    public static final ModConfigSpec.BooleanValue EFFECTS_ENABLED;
    public static final ModConfigSpec.DoubleValue EFFECT_INTENSITY;
    public static final ModConfigSpec.DoubleValue SOUND_VOLUME;

    // ---------- attack cancel ----------
    public static final ModConfigSpec.BooleanValue CANCEL_ON_ATTACK;
    public static final ModConfigSpec.IntValue ATTACK_CANCEL_COOLDOWN_TICKS;

    // ---------- detection ----------
    public static final ModConfigSpec.DoubleValue FRONT_DOT;
    public static final ModConfigSpec.IntValue HOLD_GAP_TICKS;

    public static final ModConfigSpec SPEC;

    static {
        BUILDER.push("general");
        ENABLED = BUILDER
                .comment("Master switch for the whole parry system.")
                .define("enabled", true);
        SHOW_MESSAGES = BUILDER
                .comment("Show action-bar messages (Guard!, Perfect Parry!, Blocked, Riposte!).")
                .define("showMessages", true);
        BUILDER.pop();

        BUILDER.push("guard_weight");
        GUARD_MOVE_PENALTY = BUILDER
                .comment("Movement speed reduction while holding the guard with a weapon (0.0 = none, 0.15 = 15% slower). Vanilla shield is far heavier.")
                .defineInRange("movePenalty", 0.15, 0.0, 0.9);
        BUILDER.pop();

        BUILDER.comment("Hit lands within this many ticks after raising the guard = perfect parry.").push("perfect_parry");
        PERFECT_WINDOW_TICKS = BUILDER
                .comment("Length of the perfect parry window in ticks (20 ticks = 1 second).")
                .defineInRange("windowTicks", 10, 1, 40);
        PERFECT_HEAL_PERCENT = BUILDER
                .comment("Fraction of max health restored on a perfect parry (0 = none, 1.0 = full heal).")
                .defineInRange("healPercent", 0.0, 0.0, 1.0);
        ABSORPTION_TICKS = BUILDER
                .comment("Duration of the Absorption (golden hearts) reward on a perfect parry, in ticks. 0 = disabled.")
                .defineInRange("absorptionTicks", 300, 0, 12000);
        ABSORPTION_LEVEL = BUILDER
                .comment("Absorption amplifier (0 = level I = 2 golden hearts, 1 = level II = 4 hearts...).")
                .defineInRange("absorptionLevel", 0, 0, 4);
        PERFECT_KNOCKBACK = BUILDER
                .comment("Knockback applied to the attacker on a perfect parry.")
                .defineInRange("knockback", 0.8, 0.0, 5.0);
        STUN_TICKS = BUILDER
                .comment("Hit-stop: the attacker is frozen in place and its attacks are cancelled for this many ticks after a perfect parry (0 = disabled).")
                .defineInRange("stunTicks", 20, 0, 200);
        PERFECT_COOLDOWN_TICKS = BUILDER
                .comment("Cooldown after a perfect parry, in ticks.")
                .defineInRange("cooldownTicks", 10, 0, 1200);
        BUILDER.pop();

        BUILDER.push("block");
        BLOCK_DAMAGE_REDUCTION = BUILDER
                .comment("Fraction of damage removed by a normal block (0.7 = 70% less damage).")
                .defineInRange("damageReduction", 0.7, 0.0, 1.0);
        BLOCK_KNOCKBACK = BUILDER
                .comment("Knockback applied to the attacker on a normal block.")
                .defineInRange("knockback", 0.4, 0.0, 5.0);
        BLOCK_COOLDOWN_TICKS = BUILDER
                .comment("Cooldown after a normal block, in ticks.")
                .defineInRange("cooldownTicks", 50, 0, 1200);
        BUILDER.pop();

        BUILDER.push("riposte");
        RIPOSTE_TICKS = BUILDER
                .comment("How long after a perfect parry the counter-attack bonus stays available, in ticks.")
                .defineInRange("durationTicks", 60, 0, 1200);
        RIPOSTE_MULTIPLIER = BUILDER
                .comment("Damage multiplier for the next player attack during the riposte window (1.3 = +30%).")
                .defineInRange("damageMultiplier", 1.3, 1.0, 10.0);
        RIPOSTE_MAX_BONUS = BUILDER
                .comment("Maximum extra damage the riposte can add (in health points, 2 = one heart).")
                .defineInRange("maxBonusDamage", 6.0, 0.0, 1000.0);
        BUILDER.pop();

        BUILDER.push("whiff");
        WHIFF_COOLDOWN_TICKS = BUILDER
                .comment("Cooldown when you raise the guard and release it without blocking anything, in ticks.")
                .defineInRange("cooldownTicks", 20, 0, 1200);
        BUILDER.pop();

        BUILDER.push("effects");
        EFFECTS_ENABLED = BUILDER
                .comment("Enable the extra spark / flash / shockwave particles and layered clash sounds.")
                .define("enableEffects", true);
        EFFECT_INTENSITY = BUILDER
                .comment("Multiplier for the number of effect particles (1.0 = default, 0.5 = half, 2.0 = double).")
                .defineInRange("intensity", 1.0, 0.1, 3.0);
        SOUND_VOLUME = BUILDER
                .comment("Volume multiplier for all parry sounds (1.0 = default, 0.5 = half, 0 = mute).")
                .defineInRange("soundVolume", 1.0, 0.0, 1.0);
        BUILDER.pop();

        BUILDER.push("attack_cancel");
        CANCEL_ON_ATTACK = BUILDER
                .comment("Attacking an entity while holding the guard cancels the guard (prevents guarding and attacking at the same time).")
                .define("cancelOnAttack", true);
        ATTACK_CANCEL_COOLDOWN_TICKS = BUILDER
                .comment("Cooldown applied when the guard is cancelled by attacking, in ticks. Stops instant re-guarding after a hit.")
                .defineInRange("cooldownTicks", 10, 0, 1200);
        BUILDER.pop();

        BUILDER.push("detection");
        FRONT_DOT = BUILDER
                .comment("How far in front the attacker must be. 0.5 is roughly a 120 degree cone, 1.0 is straight ahead only, -1.0 blocks from every direction.")
                .defineInRange("frontDot", 0.5, -1.0, 1.0);
        HOLD_GAP_TICKS = BUILDER
                .comment("Holding right-click repeats the click about every 4 ticks. No click for this many ticks = guard released.")
                .defineInRange("holdGapTicks", 6, 2, 20);
        BUILDER.pop();

        SPEC = BUILDER.build();
    }
}