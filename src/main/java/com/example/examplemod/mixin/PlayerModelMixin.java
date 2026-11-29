package com.example.examplemod.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.example.examplemod.ClientGuardState;
import com.example.examplemod.ExampleMod;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;

/**
 * Tư thế giơ đỡ kiểu "kiếm thủ": kiếm dựng trước người, tay kia mở ra phía trước.
 * Chạy ở cuối setupAnim nên ghi đè góc tay mà game vừa tính (đơn vị: radian).
 * Khi Player Animator đã đăng ký (ClientGuardState.listener != null) thì mixin nhường lại.
 */
@Mixin(PlayerModel.class)
public class PlayerModelMixin {

    // ====== CHỈNH TƯ THẾ Ở ĐÂY ======
    // Tay cầm kiếm: xRot càng âm thì tay giơ càng cao (-1.57 = thẳng ngang, kiếm dựng đứng)
    private static final float MAIN_X = -1.25F;
    // Tay cầm kiếm xoay vào giữa người (độ lớn; dấu tự đảo theo tay thuận)
    private static final float MAIN_YAW_IN = 0.5F;
    // Độ nghiêng sang bên của tay cầm kiếm
    private static final float MAIN_Z = 0.0F;
    // Tay còn lại: giơ ra trước + hơi mở ra ngoài
    private static final float OFF_X = -0.35F;
    private static final float OFF_YAW_OUT = 0.35F;
    // =================================

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void parryplus$guardPose(LivingEntity entity, float limbSwing, float limbSwingAmount,
                                     float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        // Log 1: mixin đã gắn vào PlayerModel (chạy ngay khi có người chơi được vẽ, kể cả trong màn hình túi đồ)
        if (!ClientGuardState.mixinLogged) {
            ClientGuardState.mixinLogged = true;
            ExampleMod.LOGGER.info("[ParryPlus] STEP1 PlayerModel mixin is attached");
        }

        // Có Player Animator -> để thư viện lo tư thế, mixin không ghi đè
        if (ClientGuardState.listener != null) return;

        if (!ClientGuardState.isGuarding(entity.getId())) return;

        if (!ClientGuardState.poseLogged) {
            ClientGuardState.poseLogged = true;
            ExampleMod.LOGGER.info("[ParryPlus] STEP2 guard pose is being applied");
        }

        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        boolean rightHanded = entity.getMainArm() == HumanoidArm.RIGHT;
        // +1 nếu thuận tay phải, -1 nếu thuận tay trái (để pose đối xứng)
        float side = rightHanded ? 1.0F : -1.0F;

        ModelPart main = rightHanded ? model.rightArm : model.leftArm;
        ModelPart off = rightHanded ? model.leftArm : model.rightArm;

        // Ngẩng/cúi đầu kéo tay theo một chút cho tự nhiên
        float headTilt = Mth.clamp(model.head.xRot, -0.8F, 0.4F) * 0.5F;

        main.xRot = MAIN_X + headTilt;
        main.yRot = -MAIN_YAW_IN * side;
        main.zRot = MAIN_Z * side;

        off.xRot = OFF_X + headTilt;
        off.yRot = -OFF_YAW_OUT * side;
        off.zRot = 0.0F;

        // Lớp áo tay phải đi theo tay (PlayerModel đã copy xong trước khi mình sửa)
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
    }
}