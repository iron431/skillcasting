package io.redspace.skillcasting.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.redspace.skillcasting.client.overlays.SkillWheelOverlay;
import io.redspace.skillcasting.cast.SkillcastingData;
import io.redspace.skillcasting.network.ServerboundCastSelectedSkillPacket;
import io.redspace.skillcasting.network.ServerboundQuickCastSkillPacket;
import io.redspace.skillcasting.selection.SkillSelectionManager;
import net.bettercombat.api.MinecraftClient_BetterCombat;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import org.jetbrains.annotations.ApiStatus;

import static io.redspace.skillcasting.client.keybinds.KeyMappings.CAST_SELECTED_SKILL_KEYMAP;
import static io.redspace.skillcasting.client.keybinds.KeyMappings.QUICK_CAST_MAPPINGS;
import static io.redspace.skillcasting.client.keybinds.KeyMappings.SKILLBAR_SCROLL_MODIFIER_KEYMAP;
import static io.redspace.skillcasting.client.keybinds.KeyMappings.SKILL_WHEEL_KEYMAP;
import static io.redspace.skillcasting.client.keybinds.KeyMappings.SKILL_WHEEL_TOGGLE_KEYMAP;

@ApiStatus.Internal
public final class SkillcastingInputEvents {
    private static boolean showExpandedTooltip;

    @SubscribeEvent
    public static void onMouseScrolled(InputEvent.MouseScrollingEvent event) {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        if (SKILLBAR_SCROLL_MODIFIER_KEYMAP.isDown()) {
            int direction = Mth.clamp((int) event.getScrollDeltaY(), -1, 1);
            if (handleSkillBarScrollModifier(direction)) {
                event.setCanceled(true);
            }
        }
    }

    public static boolean handleSkillBarScrollModifier(int direction) {
        SkillSelectionManager manager = SkillcastingData.get(Minecraft.getInstance().player).selectionManager();
        if (manager.getSkillCount() <= 0) {
            return false;
        }
        int skillCount = manager.getSkillCount();
        int scrollIndex = Mth.clamp(manager.getSelectionIndex(), 0, skillCount) - direction;
        int selectedIndex = (Mth.clamp(scrollIndex, -1, skillCount + 1) + skillCount) % skillCount;
        manager.makeSelection(selectedIndex);
        return true;
    }

    @SubscribeEvent
    public static void onInteractionInput(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isUseItem()) {
            if (ClientSkillCastHelper.shouldSuppressRightClicks()) {
                event.setSwingHand(false);
                event.setCanceled(true);
            }
        } else if (event.isAttack() && SkillcastingData.get(Minecraft.getInstance().player).isCasting()) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onClientTickStart(ClientTickEvent.Pre event) {
        handleHotbarKeys();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        handleKeybinds();
    }

    private static boolean wasSkillWheelDown;

    private static boolean isAllowedToCast() {
        return !ModList.get().isLoaded("bettercombat") || !((MinecraftClient_BetterCombat) Minecraft.getInstance()).isWeaponSwingInProgress();
    }

    private static void quickCast(int index) {
        if (isAllowedToCast()) {
            PacketDistributor.sendToServer(new ServerboundQuickCastSkillPacket(index));
        }
    }

    private static final boolean[] skillBarOwnsHotbarKey = new boolean[Inventory.getSelectionSize()];

    private static void handleHotbarKeys() {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        boolean isSkillBarInUse = SKILLBAR_SCROLL_MODIFIER_KEYMAP.isDown() && !SkillcastingData.get(player).selectionManager().isEmpty();
        KeyMapping[] hotbarKeys = Minecraft.getInstance().options.keyHotbarSlots;
        for (int i = 0; i < hotbarKeys.length; i++) {
            if (!isSkillBarInUse && !skillBarOwnsHotbarKey[i]) {
                continue;
            }
            // key repeat clicks too
            boolean clicked = false;
            while (hotbarKeys[i].consumeClick()) {
                clicked = true;
            }
            if (clicked && !skillBarOwnsHotbarKey[i]) {
                quickCast(i);
            }
            skillBarOwnsHotbarKey[i] = hotbarKeys[i].isDown();
        }
    }

    private static void handleKeybinds() {
        while (CAST_SELECTED_SKILL_KEYMAP.consume()) {
            if (isAllowedToCast()) {
                PacketDistributor.sendToServer(new ServerboundCastSelectedSkillPacket());
            }
        }
        while (SKILL_WHEEL_KEYMAP.consume()) {
            if (!wasSkillWheelDown) {
                SkillWheelOverlay.instance.open();
            }
        }
        handleSkillWheelRelease();
        while (SKILL_WHEEL_TOGGLE_KEYMAP.consume()) {
            if (SkillWheelOverlay.instance.active) {
                SkillWheelOverlay.instance.close();
            } else {
                SkillWheelOverlay.instance.open();
            }
        }
        for (int i = 0; i < QUICK_CAST_MAPPINGS.size(); i++) {
            if (QUICK_CAST_MAPPINGS.get(i).consume()) {
                quickCast(i);
                break;
            }
        }
        updateShowExpandedTooltip();
        handleUseRelease();
    }

    private static void handleSkillWheelRelease() {
        boolean isDown = SKILL_WHEEL_KEYMAP.isDown();
        if (wasSkillWheelDown && !isDown && SkillWheelOverlay.instance.active) {
            SkillWheelOverlay.instance.close();
        }
        wasSkillWheelDown = isDown;
    }

    private static void updateShowExpandedTooltip() {
        showExpandedTooltip = isKeyboardMouseInputDown(Minecraft.getInstance().options.keyShift.getDefaultKey());
    }

    private static boolean wasUseDown;

    private static void handleUseRelease() {
        boolean isDown = Minecraft.getInstance().options.keyUse.isDown();
        if (wasUseDown && !isDown) {
            ClientSkillCastHelper.setSuppressRightClicks(false);
        }
        wasUseDown = isDown;
    }

    public static boolean isShowExpandedTooltip() {
        return showExpandedTooltip;
    }

    public static boolean isUseKeyDown() {
        return isKeyboardMouseInputDown(Minecraft.getInstance().options.keyUse.getKey());
    }

    private static boolean isKeyboardMouseInputDown(InputConstants.Key key) {
        int keyValue = key.getValue();
        long windowPointer = Minecraft.getInstance().getWindow().getWindow();
        if (key.getType() == InputConstants.Type.KEYSYM) {
            return GLFW.glfwGetKey(windowPointer, keyValue) > 0;
        } else if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(windowPointer, keyValue) > 0;
        }
        return false;
    }
}
