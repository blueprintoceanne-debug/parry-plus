package com.example.examplemod;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public class ParryHandler {
    public static final String TAG_GUARD_START = "parryplus_guard_start";
    public static final String TAG_LAST_CLICK = "parryplus_last_click";
    public static final String TAG_COOLDOWN_UNTIL = "parryplus_cooldown_until";
    public static final String TAG_RIPOSTE = "parryplus_riposte_until";
    // true = đang giữ đỡ và chưa đỡ trúng đòn nào (dùng để phát hiện đỡ trượt)
    public static final String TAG_GUARD_ACTIVE = "parryplus_guard_active";
    // true = đã báo cho client hiển thị tư thế giơ đỡ
    public static final String TAG_VISUAL = "parryplus_guard_visual";
    // Tick mà chính mod này gọi swing() lúc giơ đỡ (để không tính nhầm là người chơi vung vũ khí)
    public static final String TAG_OWN_SWING = "parryplus_own_swing";
    // Kẻ tấn công bị choáng đến tick này (đòn của nó bị hủy)
    public static final String TAG_STUN_UNTIL = "parryplus_stun_until";

    // ID cố định của modifier tốc độ "nặng tay" khi giơ đỡ (không bao giờ cộng dồn)
    private static final ResourceLocation GUARD_WEIGHT_ID =
            ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "guard_weight");

    // Tag item (data pack): món đặc biệt/tên lạ thêm tay, và món loại trừ
    public static final TagKey<Item> CAN_PARRY = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "can_parry"));
    public static final TagKey<Item> CANNOT_PARRY = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "cannot_parry"));

    // Ưu tiên: tag loại trừ > tag thêm tay > tự nhận diện theo chỉ số sát thương cận chiến
    public static boolean isMeleeWeapon(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.is(CANNOT_PARRY)) return false;
        if (stack.is(CAN_PARRY)) return true;
        // Tool đào và cung/nỏ kế thừa vanilla có gắn chỉ số sát thương vẫn bị loại
        Item item = stack.getItem();
        if (item instanceof PickaxeItem || item instanceof ShovelItem || item instanceof HoeItem
                || item instanceof ProjectileWeaponItem) {
            return false;
        }
        return stack.getAttributeModifiers().modifiers().stream()
                .anyMatch(entry -> entry.attribute().equals(Attributes.ATTACK_DAMAGE));
    }

    // Chỉ tính là cận chiến nếu là đòn đánh tay của quái hoặc người chơi
    public static boolean isMeleeHit(DamageSource source) {
        return source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)
                || source.is(DamageTypes.PLAYER_ATTACK);
    }

    private static void message(Player player, String text) {
        if (Config.SHOW_MESSAGES.get()) {
            player.displayClientMessage(Component.literal(text), true);
        }
    }

    // ---------- "Nặng tay" khi giơ đỡ: giảm nhẹ tốc độ đi (không phải hiệu ứng thuốc) ----------

    private static void applyGuardWeight(Player player) {
        double penalty = Config.GUARD_MOVE_PENALTY.get();
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        if (penalty <= 0.0) { // đã chỉnh về 0 giữa chừng thì gỡ luôn
            speed.removeModifier(GUARD_WEIGHT_ID);
            return;
        }
        AttributeModifier current = speed.getModifier(GUARD_WEIGHT_ID);
        // Đã có đúng mức rồi thì thôi; khác mức (đổi config) thì đặt lại
        if (current != null && Math.abs(current.amount() + penalty) < 1.0E-6) return;
        speed.removeModifier(GUARD_WEIGHT_ID);
        speed.addTransientModifier(new AttributeModifier(
                GUARD_WEIGHT_ID, -penalty, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static void clearGuardWeight(Player player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(GUARD_WEIGHT_ID);
    }

    // Báo client bắt đầu hiển thị tư thế giơ đỡ
    private static void startGuardVisual(Player player, CompoundTag data) {
        data.putBoolean(TAG_VISUAL, true);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new GuardPayload(player.getId(), true));
    }

    // Kết thúc thế đỡ: xóa cờ đang đỡ, gỡ "nặng tay" và báo client bỏ tư thế.
    // Mọi đường thoát (thả chuột, đỡ xong, hủy do đánh) đều đi qua hàm này.
    private static void endGuard(Player player, CompoundTag data) {
        data.remove(TAG_GUARD_ACTIVE);
        clearGuardWeight(player);
        if (data.getBoolean(TAG_VISUAL)) {
            data.remove(TAG_VISUAL);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new GuardPayload(player.getId(), false));
        }
    }

    // Mỗi lần chuột phải (kể cả khi giữ chuột, game lặp cú bấm)
    @SubscribeEvent
    public void onRightClick(PlayerInteractEvent.RightClickItem event) {
        if (!Config.ENABLED.get()) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        Player player = event.getEntity();
        if (player.level().isClientSide()) return;
        if (!isMeleeWeapon(event.getItemStack())) return;

        CompoundTag data = player.getPersistentData();
        long now = player.level().getGameTime();

        // Đang cooldown thì không đỡ được (và không làm mới mốc giữ chuột)
        if (data.contains(TAG_COOLDOWN_UNTIL) && now < data.getLong(TAG_COOLDOWN_UNTIL)) return;

        long lastClick = data.contains(TAG_LAST_CLICK) ? data.getLong(TAG_LAST_CLICK) : -1000L;
        // Cách cú bấm trước đủ lâu = lần giơ mới, mở cửa sổ perfect
        if (now - lastClick > Config.HOLD_GAP_TICKS.get()) {
            data.putLong(TAG_GUARD_START, now);
            data.putBoolean(TAG_GUARD_ACTIVE, true);
            data.putLong(TAG_OWN_SWING, now);
            startGuardVisual(player, data);
            applyGuardWeight(player);
            player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8F, 1.4F);
            message(player, "Guard!");
            // Vệt chém SWEEP_ATTACK lúc giơ đỡ giờ do ParryAnimations (phía client) vẽ theo từng kiểu parry
        }
        data.putLong(TAG_LAST_CLICK, now);
    }

    // Đang giữ đỡ mà đánh/vung thì hủy thế đỡ (nhát đánh vẫn trúng bình thường).
    // Không phạt khi đang cooldown, để đòn phản công sau perfect parry/đỡ thường không bị ảnh hưởng.
    private void cancelGuardByAttack(Player player) {
        if (!Config.ENABLED.get() || !Config.CANCEL_ON_ATTACK.get()) return;

        CompoundTag data = player.getPersistentData();
        if (!data.contains(TAG_LAST_CLICK)) return;

        long now = player.level().getGameTime();
        if (data.contains(TAG_COOLDOWN_UNTIL) && now < data.getLong(TAG_COOLDOWN_UNTIL)) return;
        // Không còn giữ đỡ (đã thả chuột) thì thôi
        if (now - data.getLong(TAG_LAST_CLICK) > Config.HOLD_GAP_TICKS.get()) return;

        // Hủy thế đỡ: xóa mốc giữ chuột và cờ đang đỡ (để không bị tính thêm phạt đỡ trượt)
        data.remove(TAG_LAST_CLICK);
        endGuard(player, data);
        startCooldown(player, data, now, Config.ATTACK_CANCEL_COOLDOWN_TICKS.get());
    }

    // Đánh trúng thực thể
    @SubscribeEvent
    public void onPlayerAttack(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) return;
        cancelGuardByAttack(player);
    }

    // Mỗi tick: phát hiện vung vũ khí vào không khí + phát hiện đỡ trượt
    @SubscribeEvent
    public void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) return;

        CompoundTag data = player.getPersistentData();
        long now = player.level().getGameTime();

        // Lớp bảo hiểm: không còn cờ đang đỡ thì chắc chắn không được dính "nặng tay"
        // (cứu các trường hợp chết/respawn/đổi dimension/mod khác can thiệp...).
        // Có cờ đang đỡ thì giữ modifier (idempotent, cũng áp lại nếu đổi config).
        if (data.getBoolean(TAG_GUARD_ACTIVE)) {
            applyGuardWeight(player);
        } else {
            clearGuardWeight(player);
        }

        // Vừa bắt đầu một cú vung tay chính (swingTime == 0 là tick đầu sau khi swing()).
        // Bỏ qua cú vung do chính mod gọi lúc giơ đỡ.
        if (player.swinging && player.swingTime == 0 && player.swingingArm == InteractionHand.MAIN_HAND
                && now - data.getLong(TAG_OWN_SWING) > 2) {
            cancelGuardByAttack(player);
        }

        // Đỡ trượt: đã thả chuột mà chưa đỡ trúng đòn nào thì phạt cooldown
        if (!data.getBoolean(TAG_GUARD_ACTIVE)) return;
        if (now - data.getLong(TAG_LAST_CLICK) <= Config.HOLD_GAP_TICKS.get()) return;

        endGuard(player, data);
        int whiff = Config.WHIFF_COOLDOWN_TICKS.get();
        if (whiff > 0) {
            startCooldown(player, data, now, whiff);
        }
    }

    // Khi người chơi bị đánh: đỡ thường hoặc perfect parry
    @SubscribeEvent
    public void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!Config.ENABLED.get()) return;
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;

        // Đang cầm món không phải vũ khí thì không đỡ
        if (!isMeleeWeapon(player.getMainHandItem())) return;

        // Chỉ đỡ đòn đánh tay của sinh vật
        DamageSource source = event.getSource();
        if (!isMeleeHit(source)) return;
        if (!(source.getEntity() instanceof LivingEntity attacker)) return;

        CompoundTag data = player.getPersistentData();
        if (!data.contains(TAG_LAST_CLICK) || !data.contains(TAG_GUARD_START)) return;

        long now = player.level().getGameTime();
        // Đang cooldown thì không đỡ được
        if (data.contains(TAG_COOLDOWN_UNTIL) && now < data.getLong(TAG_COOLDOWN_UNTIL)) return;
        // Đã thả chuột (quá lâu không có cú bấm) thì không đỡ
        if (now - data.getLong(TAG_LAST_CLICK) > Config.HOLD_GAP_TICKS.get()) return;

        // Kẻ tấn công phải ở phía trước mặt (theo hướng quay thân, không phụ thuộc cúi/ngẩng đầu)
        Vec3 lookFlat = Vec3.directionFromRotation(0.0F, player.getYRot());
        Vec3 toAttacker = attacker.position().subtract(player.position());
        Vec3 toFlat = new Vec3(toAttacker.x, 0, toAttacker.z);
        // Quái dính sát người thì không xác định được hướng, cho đỡ luôn
        if (toFlat.lengthSqr() > 1.0E-4) {
            if (lookFlat.dot(toFlat.normalize()) < Config.FRONT_DOT.get()) return;
        }

        boolean perfect = now - data.getLong(TAG_GUARD_START) <= Config.PERFECT_WINDOW_TICKS.get();
        double dx = player.getX() - attacker.getX();
        double dz = player.getZ() - attacker.getZ();

        if (perfect) {
            // Perfect parry: hủy đòn, đẩy lùi mạnh, máu vàng (hồi máu tùy chọn), mở cửa sổ phản công, cooldown ngắn
            event.setCanceled(true);
            attacker.knockback(Config.PERFECT_KNOCKBACK.get(), dx, dz);
            // Choáng kiểu hit-stop: đứng khựng và đòn bị hủy trong stunTicks
            int stun = Config.STUN_TICKS.get();
            if (stun > 0) {
                attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stun, 6, false, false));
                attacker.getPersistentData().putLong(TAG_STUN_UNTIL, now + stun);
            }
            ParryEffects.perfect(player, attacker);
            message(player, "Perfect Parry!");
            float heal = player.getMaxHealth() * Config.PERFECT_HEAL_PERCENT.get().floatValue();
            if (heal > 0.0F) player.heal(heal);
            int absorption = Config.ABSORPTION_TICKS.get();
            if (absorption > 0) {
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, absorption, Config.ABSORPTION_LEVEL.get()));
            }
            int riposte = Config.RIPOSTE_TICKS.get();
            if (riposte > 0) data.putLong(TAG_RIPOSTE, now + riposte);
            endGuard(player, data);
            startCooldown(player, data, now, Config.PERFECT_COOLDOWN_TICKS.get());
        } else {
            // Đỡ thường: giảm sát thương, đẩy lùi nhẹ, cooldown dài, không có thưởng
            event.setAmount(event.getAmount() * (1.0F - Config.BLOCK_DAMAGE_REDUCTION.get().floatValue()));
            attacker.knockback(Config.BLOCK_KNOCKBACK.get(), dx, dz);
            ParryEffects.block(player, attacker);
            message(player, "Blocked");
            endGuard(player, data);
            startCooldown(player, data, now, Config.BLOCK_COOLDOWN_TICKS.get());
        }
    }

    // Đặt cooldown đỡ và làm icon vũ khí mờ đi trong lúc hồi
    private void startCooldown(Player player, CompoundTag data, long now, int ticks) {
        if (ticks <= 0) return;
        data.putLong(TAG_COOLDOWN_UNTIL, now + ticks);
        ItemStack held = player.getMainHandItem();
        // Chỉ làm mờ icon nếu đang cầm vũ khí (tránh dính cooldown lên món khác như đồ ăn)
        if (isMeleeWeapon(held)) {
            player.getCooldowns().addCooldown(held.getItem(), ticks);
        }
    }

    // Khi người chơi đánh: nếu đang trong khoảng phản công thì tăng sát thương
    @SubscribeEvent
    public void onPlayerHits(LivingIncomingDamageEvent event) {
        if (!Config.ENABLED.get()) return;
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;
        if (!source.is(DamageTypes.PLAYER_ATTACK)) return;

        CompoundTag data = player.getPersistentData();
        if (!data.contains(TAG_RIPOSTE)) return;

        long now = player.level().getGameTime();
        boolean active = now <= data.getLong(TAG_RIPOSTE);
        // Dùng một lần là hết, hoặc hết giờ thì xóa luôn
        data.remove(TAG_RIPOSTE);
        if (!active) return;

        float base = event.getAmount();
        float bonus = Math.min(base * (Config.RIPOSTE_MULTIPLIER.get().floatValue() - 1.0F),
                Config.RIPOSTE_MAX_BONUS.get().floatValue());
        event.setAmount(base + bonus);
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0F, 1.0F);
        message(player, "Riposte!");
        ParryEffects.riposte(event.getEntity());
    }

    // Kẻ tấn công đang bị choáng thì đòn đánh bị hủy
    @SubscribeEvent
    public void onStunnedAttack(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker)) return;
        if (attacker.level().isClientSide()) return;

        CompoundTag data = attacker.getPersistentData();
        if (!data.contains(TAG_STUN_UNTIL)) return;
        if (attacker.level().getGameTime() < data.getLong(TAG_STUN_UNTIL)) {
            event.setCanceled(true);
        } else {
            data.remove(TAG_STUN_UNTIL);
        }
    }
}