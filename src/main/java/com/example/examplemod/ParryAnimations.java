package com.example.examplemod;

import dev.kosmx.playerAnim.api.IPlayable;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.AnimationFormat;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import dev.kosmx.playerAnim.minecraftApi.layers.LeftHandedHelperModifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Animation giơ đỡ bằng thư viện Player Animator.
 * CHỈ được load khi mod "playeranimator" có mặt (xem ExampleModClient), nên không gây crash khi thiếu thư viện.
 *
 * Thứ tự chọn animation:
 *   1. File assets/parryplus/player_animations/guard.json (nếu bạn tự làm bằng Blockbench)
 *   2. Các kiểu parry dựng sẵn trong code bên dưới, đổi luân phiên mỗi lần giơ đỡ
 */
public class ParryAnimations {
    private static final ResourceLocation LAYER_ID =
            ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "guard_layer");
    private static final ResourceLocation GUARD_ID =
            ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "guard");

    // ====== CÁC KIỂU PARRY (radian; giả định người chơi thuận tay phải) ======
    // Mỗi kiểu gồm 2 tư thế: {THẾ KHỞI ĐẦU, THẾ CHẮN}
    // Mỗi tư thế có 12 số, thứ tự:
    //   tay phải (pitch, yaw, roll), tay trái (pitch, yaw, roll),
    //   thân (pitch, yaw, roll), đầu (pitch, yaw, roll)
    // Toàn bộ số là PLACEHOLDER, chỉ riêng thế chắn của kiểu 1 lấy từ thế bạn đang thích.
    // Thêm/bớt kiểu: thêm/xóa một khối {{...},{...}}, code tự đếm số lượng.
    private static final float[][][] STYLES = {
            // Kiểu 1: Gạt ngang, kiếm từ hông phải gạt sang trái trước ngực
            {
                    { -0.4F,  0.5F,  0.5F,   -0.9F,  0.5F, -0.2F,   0.05F,  0.20F, 0.0F,   0.0F, -0.2F, 0.0F },
                    { -0.9F, -0.7F,  0.2F,   -1.4F,  0.4F, -0.2F,   0.08F, -0.35F, 0.0F,   0.0F,  0.3F, 0.0F },
            },
            // Kiểu 2: Chém ép từ trên xuống, kiếm từ trên cao chém chéo xuống trước ngực trái
            // (thế chắn: nâng tay, roll về 0 để kiếm dựng chéo lên thay vì nằm ngang)
            {
                    { -2.2F,  0.3F,  0.2F,   -1.0F,  0.5F, -0.3F,  -0.05F, -0.10F, 0.0F,   0.0F,  0.1F, 0.0F },
                    { -1.3F, -1.0F,  0.0F,   -1.4F,  0.3F, -0.2F,   0.10F, -0.30F, 0.0F,   0.0F,  0.3F, 0.0F },
            },
            // Kiểu 3: Hất ngược từ dưới lên, kiếm từ hông trái hất chéo lên vai phải
            // (thế chắn: hạ tay thấp hơn, roll lớn hơn để kiếm nghiêng chéo, không dựng thẳng lên trời)
            {
                    { -0.3F, -0.9F,  0.4F,   -0.8F,  0.6F, -0.3F,   0.10F, -0.30F, 0.0F,   0.1F,  0.2F, 0.0F },
                    { -1.2F,  0.1F,  0.6F,   -1.3F,  0.3F, -0.2F,   0.10F, -0.20F, 0.0F,  -0.1F,  0.2F, 0.0F },
            },
    };

    // Vị trí vệt chém SWEEP_ATTACK so với ngực: {lệch ngang (âm = trái), lệch cao}
    private static final float[][] SLASH_OFFSET = {
            { -0.25F,  0.00F },
            { -0.10F,  0.25F },
            {  0.20F, -0.20F },
    };

    // Độ đung đưa nhẹ khi giữ thế chắn (radian). 0 = đứng yên.
    private static final float SWAY = 0.06F;

    // Mốc thời gian (tick): giữ thế khởi đầu tới WINDUP_END, gạt tới thế chắn ở GUARD_TICK
    private static final int WINDUP_END = 2;
    private static final int GUARD_TICK = 5;

    // Hai lần "bắt đầu giơ đỡ" cách nhau ít hơn số tick này thì coi là một (tránh 2 vệt chém, nhảy cóc kiểu)
    private static final int DUPLICATE_GAP_TICKS = 6;
    // =====================================================================================

    private static KeyframeAnimation[] builtIn;
    // Mỗi người chơi (theo entityId) có bộ đếm riêng để biết tới kiểu thứ mấy
    private static final Map<Integer, Integer> NEXT_STYLE = new HashMap<>();
    private static final Map<Integer, Integer> CURRENT_STYLE = new HashMap<>();
    private static final Map<Integer, Boolean> ACTIVE = new HashMap<>();
    private static final Map<Integer, Long> LAST_START = new HashMap<>();

    /** Đăng ký layer animation. Gọi một lần lúc client setup. */
    public static void init() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, 900, player -> {
            ModifierLayer<IAnimation> layer = new ModifierLayer<>();
            layer.addModifierLast(new LeftHandedHelperModifier(player));
            return layer;
        });
        ClientGuardState.listener = ParryAnimations::onGuardChanged;
    }

    @SuppressWarnings("unchecked")
    private static void onGuardChanged(int entityId, boolean guarding) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (!(mc.level.getEntity(entityId) instanceof AbstractClientPlayer player)) return;

        IAnimation raw = PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
        if (!(raw instanceof ModifierLayer)) return;
        ModifierLayer<IAnimation> layer = (ModifierLayer<IAnimation>) raw;

        if (guarding) {
            // Chỉ chuyển sang kiểu kế tiếp khi vừa BẮT ĐẦU giơ đỡ thật sự:
            // chưa đang giơ đỡ, và không phải lần gọi lặp sát ngay sau lần bắt đầu trước
            boolean wasActive = ACTIVE.getOrDefault(entityId, false);
            long now = mc.level.getGameTime();
            Long lastStart = LAST_START.get(entityId);
            boolean duplicate = lastStart != null && now - lastStart < DUPLICATE_GAP_TICKS;
            boolean isNewGuard = !wasActive && !duplicate;

            int index;
            if (isNewGuard) {
                index = Math.floorMod(NEXT_STYLE.getOrDefault(entityId, 0), STYLES.length);
                NEXT_STYLE.put(entityId, index + 1);
                CURRENT_STYLE.put(entityId, index);
                LAST_START.put(entityId, now);
            } else {
                index = CURRENT_STYLE.getOrDefault(entityId, 0);
            }
            ACTIVE.put(entityId, true);

            IAnimation anim = createGuardAnimation(index);
            if (anim != null) {
                // Fade ngắn (2 tick) để thế khởi đầu hiện ra nhanh, không nuốt mất nhát gạt
                layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(2, Ease.OUTSINE), anim);
            }
            if (isNewGuard) {
                spawnSlash(mc, player, index);
                // DEBUG: ghi "Kiểu N" vào chat để đối chiếu với ảnh. Test xong thì xóa 3 dòng này (và import Component).
                if (player == mc.player) {
                    player.displayClientMessage(Component.literal("Kiểu " + (index + 1)), false);
                }
            }
        } else {
            ACTIVE.put(entityId, false);
            layer.setAnimation(null);
        }
    }

    // Vệt chém tạm: particle SWEEP_ATTACK ngay trước ngực lúc bắt đầu gạt (chỉ chạy phía client)
    private static void spawnSlash(Minecraft mc, AbstractClientPlayer player, int index) {
        if (mc.level == null) return;
        Vec3 look = Vec3.directionFromRotation(0.0F, player.getYRot());
        Vec3 right = new Vec3(-look.z, 0, look.x);
        Vec3 p = player.position()
                .add(0, player.getBbHeight() * 0.65 + SLASH_OFFSET[index][1], 0)
                .add(look.scale(0.9))
                .add(right.scale(SLASH_OFFSET[index][0]));
        mc.level.addParticle(ParticleTypes.SWEEP_ATTACK, p.x, p.y, p.z, 0, 0, 0);
    }

    private static IAnimation createGuardAnimation(int index) {
        IPlayable fromFile = PlayerAnimationRegistry.getAnimation(GUARD_ID);
        if (fromFile != null) {
            return withFirstPerson(fromFile.playAnimation());
        }
        if (builtIn == null) {
            builtIn = new KeyframeAnimation[STYLES.length];
        }
        if (builtIn[index] == null) {
            builtIn[index] = buildStyle(STYLES[index][0], STYLES[index][1]);
        }
        return withFirstPerson(builtIn[index].playAnimation());
    }

    // Hiện animation ở cả góc nhìn thứ nhất: vẽ tay + kiếm của mô hình góc 3
    private static IAnimation withFirstPerson(IAnimation anim) {
        if (anim instanceof KeyframeAnimationPlayer p) {
            p.setFirstPersonMode(FirstPersonMode.THIRD_PERSON_MODEL);
            // thứ tự: tay phải, tay trái, kiếm tay phải, vật tay trái
            p.setFirstPersonConfiguration(new FirstPersonConfiguration(true, true, true, false));
        }
        return anim;
    }

    private static KeyframeAnimation buildStyle(float[] start, float[] guard) {
        KeyframeAnimation.AnimationBuilder b = new KeyframeAnimation.AnimationBuilder(AnimationFormat.JSON_EMOTECRAFT);
        b.beginTick = 0;
        b.endTick = 40;
        b.stopTick = 43;
        b.isLooped = true;
        b.returnTick = GUARD_TICK; // vòng lặp quay về thế chắn, không lặp lại nhát gạt

        // Tay trái đung đưa ngược chiều tay phải cho tự nhiên
        pose(b.rightArm, start, guard, 0, SWAY);
        pose(b.leftArm, start, guard, 3, -SWAY);
        // Thân nhấp nhô rất nhẹ như thở; đầu giữ yên
        pose(b.body, start, guard, 6, SWAY * 0.5F);
        pose(b.head, start, guard, 9, 0.0F);
        return b.build();
    }

    private static void pose(KeyframeAnimation.StateCollection part, float[] start, float[] guard, int i, float sway) {
        key(part.pitch, start[i], guard[i], sway);
        key(part.yaw, start[i + 1], guard[i + 1], sway);
        key(part.roll, start[i + 2], guard[i + 2], 0.0F);
    }

    private static void key(KeyframeAnimation.StateCollection.State state, float start, float guard, float sway) {
        state.addKeyFrame(0, start, Ease.INOUTSINE);
        state.addKeyFrame(WINDUP_END, start, Ease.INOUTSINE);   // giữ thế khởi đầu
        state.addKeyFrame(GUARD_TICK, guard, Ease.OUTSINE);     // gạt nhanh rồi chậm dần tới thế chắn
        state.addKeyFrame(24, guard + sway, Ease.INOUTSINE);    // đung đưa nhẹ
        state.addKeyFrame(40, guard, Ease.INOUTSINE);           // về lại thế chắn (khớp tick GUARD_TICK để lặp mượt)
        state.setEnabled(true);
    }
}