package com.example.examplemod;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Phía client: danh sách entity đang giơ đỡ. Chỉ chứa dữ liệu thuần, an toàn khi nằm ở code chung. */
public class ClientGuardState {
    // Chỉ để log 1 lần xác nhận mixin tư thế đang chạy
    public static boolean poseLogged = false;
    public static boolean mixinLogged = false;

    /** Callback khi trạng thái giơ đỡ đổi (ParryAnimations gắn vào nếu có Player Animator). */
    public interface GuardListener {
        void onChange(int entityId, boolean guarding);
    }

    public static volatile GuardListener listener = null;

    private static final Set<Integer> GUARDING = ConcurrentHashMap.newKeySet();

    public static void handle(GuardPayload payload, IPayloadContext context) {
        if (payload.guarding()) {
            GUARDING.add(payload.entityId());
        } else {
            GUARDING.remove(payload.entityId());
        }
        GuardListener l = listener;
        if (l != null) {
            l.onChange(payload.entityId(), payload.guarding());
        }
    }

    public static boolean isGuarding(int entityId) {
        return GUARDING.contains(entityId);
    }

    public static void clear() {
        GUARDING.clear();
    }
}