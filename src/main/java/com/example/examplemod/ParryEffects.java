package com.example.examplemod;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Hiệu ứng hình ảnh và âm thanh khi parry (chạy phía server, client tự nhận gói particle/sound). */
public class ParryEffects {

    private static int scale(int base) {
        return Math.max(1, Math.round(base * Config.EFFECT_INTENSITY.get().floatValue()));
    }

    // Pitch dao động nhẹ ±0.05 mỗi lần phát để âm không bị lặp y hệt
    // Âm lượng được nhân thêm với Config.SOUND_VOLUME (0 = tắt tiếng)
    private static void sound(ServerLevel level, Vec3 p, SoundEvent sound, float volume, float pitch) {
        float v = volume * Config.SOUND_VOLUME.get().floatValue();
        if (v <= 0.0F) return;
        float jitter = (level.random.nextFloat() - 0.5F) * 0.1F;
        level.playSound(null, p.x, p.y, p.z, sound, SoundSource.PLAYERS, v, pitch + jitter);
    }

    // Hướng ngang từ người chơi tới kẻ tấn công (nếu dính sát thì dùng hướng nhìn)
    private static Vec3 flatDirection(Player player, LivingEntity attacker) {
        Vec3 d = attacker.position().subtract(player.position());
        Vec3 flat = new Vec3(d.x, 0, d.z);
        if (flat.lengthSqr() > 1.0E-4) return flat.normalize();
        return Vec3.directionFromRotation(0.0F, player.getYRot());
    }

    // Điểm va chạm: ngang ngực, phía trước mặt hướng về kẻ tấn công
    private static Vec3 contactPoint(Player player, LivingEntity attacker) {
        return player.position()
                .add(0, player.getBbHeight() * 0.65, 0)
                .add(flatDirection(player, attacker).scale(0.9));
    }

    // Perfect parry: chớp sáng + vòng xung kích + tia lửa điện + tiếng "keng" nhiều lớp
    public static void perfect(Player player, LivingEntity attacker) {
        if (!(player.level() instanceof ServerLevel level)) return;
        Vec3 c = contactPoint(player, attacker);

        // Tiếng chính, nổi bật nhất: kiếm parry (ngân nhẹ rồi tắt dần)
        sound(level, c, ParrySounds.PARRY_SWORD.get(), 0.9F, 1.0F);
        if (!Config.EFFECTS_ENABLED.get()) return;

        // Lớp hỗ trợ: file kiếm va chạm (nhỏ hơn)
        sound(level, c, ParrySounds.PARRY_CLASH.get(), 0.45F, 1.0F);
        // Lớp nền vanilla: khiên, đe trầm, tiếng đập, thạch anh/chuông
        sound(level, c, SoundEvents.SHIELD_BLOCK, 0.3F, 1.2F);
        sound(level, c, SoundEvents.ANVIL_LAND, 0.35F, 0.7F);
        sound(level, c, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.45F, 0.9F);
        sound(level, c, SoundEvents.AMETHYST_BLOCK_CHIME, 0.2F, 1.8F);

        // Chớp sáng tại điểm va chạm
        level.sendParticles(ParticleTypes.FLASH, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        // Tia lửa điện tung toé mọi hướng + mảnh crit
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, scale(30), 0.1, 0.1, 0.1, 0.6);
        level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, scale(15), 0.2, 0.2, 0.2, 0.5);

        // Vòng xung kích: nằm trong mặt phẳng vuông góc hướng nhìn, tỏa ra ngoài
        Vec3 f = Vec3.directionFromRotation(0.0F, player.getYRot());
        Vec3 right = new Vec3(-f.z, 0, f.x);
        int n = scale(16);
        for (int i = 0; i < n; i++) {
            double a = 2.0 * Math.PI * i / n;
            Vec3 d = right.scale(Math.cos(a)).add(0, Math.sin(a), 0);
            // count = 0: delta là hướng bay, speed là tốc độ
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 0, d.x, d.y, d.z, 0.25);
        }

        // Vài tia dài bắn thẳng về phía kẻ tấn công
        Vec3 toward = flatDirection(player, attacker);
        RandomSource r = level.random;
        for (int i = 0; i < scale(6); i++) {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 0,
                    toward.x + (r.nextDouble() - 0.5) * 0.4,
                    (r.nextDouble() - 0.3) * 0.4,
                    toward.z + (r.nextDouble() - 0.5) * 0.4, 1.0);
        }
    }

    // Đỡ thường: vài tia lửa nhỏ, không chớp sáng để phân biệt với perfect
    public static void block(Player player, LivingEntity attacker) {
        if (!(player.level() instanceof ServerLevel level)) return;
        Vec3 c = contactPoint(player, attacker);

        sound(level, c, SoundEvents.SHIELD_BLOCK, 0.8F, 0.8F);
        if (!Config.EFFECTS_ENABLED.get()) return;

        // Đỡ thường: file riêng nhỏ và trầm hơn + tiếng đập nhẹ
        sound(level, c, ParrySounds.PARRY_CLASH.get(), 0.3F, 0.85F);
        sound(level, c, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.5F, 0.8F);

        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, scale(8), 0.05, 0.05, 0.05, 0.35);
        level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, scale(4), 0.1, 0.1, 0.1, 0.3);
    }

    // Nhát phản công trúng: nổ tia lửa tại mục tiêu
    public static void riposte(LivingEntity target) {
        if (!Config.EFFECTS_ENABLED.get()) return;
        if (!(target.level() instanceof ServerLevel level)) return;
        Vec3 p = target.position().add(0, target.getBbHeight() * 0.6, 0);

        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, scale(20), 0.25, 0.25, 0.25, 0.5);
        level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, scale(10), 0.3, 0.3, 0.3, 0.4);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y, p.z, 1, 0, 0, 0, 0);
    }
}