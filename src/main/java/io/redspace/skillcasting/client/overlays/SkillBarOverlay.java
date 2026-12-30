package io.redspace.skillcasting.client.overlays;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import io.redspace.skillcasting.Skillcasting;
import io.redspace.skillcasting.client.keybinds.KeyMappings;
import io.redspace.skillcasting.config.SkillcastingClientConfig;
import io.redspace.skillcasting.selection.SkillSelectionPriority;
import io.redspace.skillcasting.skill.AbstractSkill;
import io.redspace.skillcasting.client.render.ClientRenderCache;
import io.redspace.skillcasting.skill.SkillData;
import io.redspace.skillcasting.cast.SkillcastingData;
import io.redspace.skillcasting.selection.SkillSelectionManager;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec2;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

@ApiStatus.Internal
public final class SkillBarOverlay implements LayeredDraw.Layer {
    public static final SkillBarOverlay instance = new SkillBarOverlay();

    public static final ResourceLocation TEXTURE = Skillcasting.id("textures/gui/icons.png");
    static final int IMAGE_HEIGHT = 21;
    static final int CONTEXTUAL_FADE_WAIT = 80;
    static final int SLOT_SIZE = 22;
    static final ResourceLocation KEY_SPRITE = Skillcasting.id("key");
    static final ResourceLocation MOUSE_SPRITE = Skillcasting.id("mouse");
    static final ResourceLocation MOUSE_LEFT_SPRITE = Skillcasting.id("mouse_left");
    static final ResourceLocation MOUSE_RIGHT_SPRITE = Skillcasting.id("mouse_right");
    static final ResourceLocation MOUSE_MIDDLE_SPRITE = Skillcasting.id("mouse_middle");
    static final ResourceLocation SMALL_KEY_FONT = Skillcasting.id("small_keys");
    static final String ACCENTED_KEY_CHARACTERS = "ÀÁÂÃÄÅĀĂĆĈĊČĎÈÉÊËĒĖĚĜĞĠĤÌÍÎÏĨĪİĴĹÑŃŇÒÓÔÕÖŌŐŔŘŚŜŠŤÙÚÛÜŨŪŬŮŰŴÝŶŸŹŻŽΪΫЙЁЃЇЌЎ";
    static final int MAX_KEY_NAME_LENGTH = 3;
    static final int KEY_HEIGHT = 9;
    static final int KEY_PADDING = 2;
    static final int KEY_ACCENT_HEIGHT = 2;
    static final int KEY_OVERHANG = 2;
    static final int MOUSE_WIDTH = 7;
    static final int MOUSE_HEIGHT = 10;
    static final int EDGE_MARGIN = 6;
    static float alpha = 1f;
    static int lastSkillCount;
    static int fadeoutDelay;
    static int lastTick;

    public enum Display {
        Never,
        Always,
        Contextual
    }

    public enum Anchor {
        Hotbar(0, 0),
        TopLeft(0, 0),
        TopRight(1, 0),
        BottomLeft(0, 1),
        BottomRight(1, 1);
        final int m1, m2;

        Anchor(int mx, int my) {
            this.m1 = mx;
            this.m2 = my;
        }
    }

    public enum KeyLabels {
        Never,
        Always,
        WhileSkillBarKeyHeld
    }

    public enum KeyLabelStyle {
        KeyCap,
        Text
    }

    public enum KeyLabelAnchor {
        TopLeft(0, 0),
        Top(.5f, 0),
        TopRight(1, 0),
        BottomLeft(0, 1),
        Bottom(.5f, 1),
        BottomRight(1, 1);
        final float x, y;

        KeyLabelAnchor(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    @Override
    public void render(GuiGraphics guiHelper, DeltaTracker deltaTracker) {
        if (Minecraft.getInstance().options.hideGui || Minecraft.getInstance().player.isSpectator()) {
            return;
        }
        int screenWidth = guiHelper.guiWidth();
        int screenHeight = guiHelper.guiHeight();
        Display display = SkillcastingClientConfig.SKILL_BAR_DISPLAY.get();
        if (display == Display.Never) {
            return;
        }
        Player player = Minecraft.getInstance().player;
        var data = SkillcastingData.get(player);
        SkillSelectionManager manager = data.selectionManager();
        if (manager.getSkillCount() != lastSkillCount) {
            lastSkillCount = manager.getSkillCount();
            ClientRenderCache.generateRelativeLocations(manager, 20, 22);
            fadeoutDelay = CONTEXTUAL_FADE_WAIT;
        }
        if (manager.getSkillCount() <= 0) {
            return;
        }
        if (display == Display.Contextual) {
            handleFading(player, data);
            if (fadeoutDelay <= 0) {
                return;
            }
        } else {
            alpha = 1f;
        }

        var options = manager.getAllOptions();
        var locations = ClientRenderCache.relativeSkillBarSlotLocations;
        int centerX;
        int centerY;
        Anchor anchor = SkillcastingClientConfig.SKILL_BAR_ANCHOR.get();
        if (anchor == Anchor.Hotbar) {
            int approximateWidth = locations.size() / 3;
            centerX = screenWidth / 2 - Math.max(110, screenWidth / 4) - approximateWidth * 5;
            centerY = screenHeight - Math.max(55, screenHeight / 8);
        } else {
            float minX = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE;
            float minY = Float.MAX_VALUE;
            float maxY = -Float.MAX_VALUE;
            for (Vec2 location : locations) {
                minX = Math.min(minX, location.x);
                maxX = Math.max(maxX, location.x + SLOT_SIZE);
                minY = Math.min(minY, location.y);
                maxY = Math.max(maxY, location.y + SLOT_SIZE);
            }
            if (anchor.m1 == 0) {
                centerX = (int) (EDGE_MARGIN - minX);
            } else {
                centerX = (int) (screenWidth - EDGE_MARGIN - maxX);
            }
            if (anchor.m2 == 0) {
                centerY = (int) (EDGE_MARGIN - minY);
            } else {
                centerY = (int) (screenHeight - EDGE_MARGIN - maxY);
            }
        }
        centerX += SkillcastingClientConfig.SKILL_BAR_X_OFFSET.get();
        centerY += SkillcastingClientConfig.SKILL_BAR_Y_OFFSET.get();
        int selectedSkillIndex = manager.getSelectionIndex();

        prepTranslucency();
        for (Vec2 location : locations) {
            guiHelper.blit(TEXTURE, centerX + (int) location.x, centerY + (int) location.y, 66, 84, 22, 22);
        }
        for (int i = 0; i < locations.size(); i++) {
            SkillData skillData = manager.getSkillData(i);
            if (skillData != null && skillData.getSkill() != null) {
                AbstractSkill skill = skillData.getSkill();
                guiHelper.blit(skill.getIconLocation(), centerX + (int) locations.get(i).x + 3, centerY + (int) locations.get(i).y + 3,
                        0, 0, 16, 16, 16, 16);
            }
        }
        for (int i = 0; i < locations.size(); i++) {
            if (i != selectedSkillIndex) {
                boolean primarySource = i < options.size()
                        && options.get(i).priority().equals(SkillSelectionPriority.PRIMARY_SKILL_SOURCE);
                guiHelper.blit(TEXTURE, centerX + (int) locations.get(i).x, centerY + (int) locations.get(i).y,
                        22 + (primarySource ? 0 : 110), 84, 22, 22);
            }
            SkillData skillData = manager.getSkillData(i);
            if (skillData != null && skillData.getSkill() != null) {
                float f = data.cooldowns().getCooldownPercent(skillData.getSkill());
                if (f > 0) {
                    int pixels = (int) (16 * f);
                    guiHelper.blit(TEXTURE, centerX + (int) locations.get(i).x + 3, centerY + (int) locations.get(i).y + 19 - pixels,
                            47, 87, 16, pixels);
                }
            }
        }
        for (int i = 0; i < locations.size(); i++) {
            if (i == selectedSkillIndex) {
                guiHelper.blit(TEXTURE, centerX + (int) locations.get(i).x, centerY + (int) locations.get(i).y, 0, 84, 22, 22);
            }
        }
        if (shouldShowKeys()) {
            for (int i = 0; i < locations.size(); i++) {
                KeyMapping key = keyForSlot(i);
                if (key != null) {
                    drawKey(guiHelper, key, centerX + (int) locations.get(i).x, centerY + (int) locations.get(i).y);
                }
            }
        }
        flushTranslucency();
    }

    private static boolean shouldShowKeys() {
        return switch (SkillcastingClientConfig.KEY_LABELS.get()) {
            case Never -> false;
            case Always -> true;
            case WhileSkillBarKeyHeld -> KeyMappings.SKILLBAR_SCROLL_MODIFIER_KEYMAP.isDown();
        };
    }

    private static @Nullable KeyMapping keyForSlot(int index) {
        KeyMapping[] hotbarKeys = Minecraft.getInstance().options.keyHotbarSlots;
        if (SkillcastingClientConfig.SHOW_HOTBAR_KEYS.get() && KeyMappings.SKILLBAR_SCROLL_MODIFIER_KEYMAP.isDown()
                && index < hotbarKeys.length && !hotbarKeys[index].isUnbound()) {
            return hotbarKeys[index];
        }
        if (SkillcastingClientConfig.SHOW_QUICK_CAST_KEYS.get()
                && index < KeyMappings.QUICK_CAST_MAPPINGS.size() && !KeyMappings.QUICK_CAST_MAPPINGS.get(index).isUnbound()) {
            return KeyMappings.QUICK_CAST_MAPPINGS.get(index);
        }
        return null;
    }

    private static void drawKey(GuiGraphics guiHelper, KeyMapping key, int slotX, int slotY) {
        // drawing text turns blending off
        prepTranslucency();
        boolean hasKeyCap = SkillcastingClientConfig.KEY_LABEL_STYLE.get() == KeyLabelStyle.KeyCap;
        if (hasKeyCap && key.getKey().getType() == InputConstants.Type.MOUSE && key.getKeyModifier() == KeyModifier.NONE) {
            drawMouse(guiHelper, key.getKey().getValue(), labelX(slotX, MOUSE_WIDTH), labelY(slotY, MOUSE_HEIGHT));
            return;
        }
        Font font = Minecraft.getInstance().font;
        String name = shortName(key);
        MutableComponent label = Component.literal(name);
        float scale = .5f;
        int accentHeight = 0;
        FontSet smallKeys = font.getFontSet(SMALL_KEY_FONT);
        if (name.codePoints().allMatch(character -> smallKeys.getGlyphInfo(character, false) != SpecialGlyphs.MISSING)) {
            label.withStyle(style -> style.withFont(SMALL_KEY_FONT));
            scale = 1;
            if (StringUtils.containsAny(name, ACCENTED_KEY_CHARACTERS)) {
                accentHeight = KEY_ACCENT_HEIGHT;
            }
        }
        int width = Mth.ceil((font.width(label) - 1) * scale) + 2 * KEY_PADDING;
        int x = labelX(slotX, width);
        int height = KEY_HEIGHT + accentHeight;
        int y = labelY(slotY, height);
        if (hasKeyCap) {
            guiHelper.blitSprite(KEY_SPRITE, x, y, width, height);
        }
        PoseStack poseStack = guiHelper.pose();
        poseStack.pushPose();
        poseStack.translate(x + KEY_PADDING, y + KEY_PADDING + accentHeight, 0);
        poseStack.scale(scale, scale, 1);
        if (!hasKeyCap) {
            // white text is lost on the selected slot's border
            for (Direction side : Direction.Plane.HORIZONTAL) {
                guiHelper.drawString(font, label, side.getStepX(), side.getStepZ(), 0x000000, false);
            }
        }
        guiHelper.drawString(font, label, 0, 0, 0xFFFFFF, false);
        poseStack.popPose();
    }

    private static void drawMouse(GuiGraphics guiHelper, int button, int x, int y) {
        ResourceLocation sprite = switch (button) {
            case GLFW.GLFW_MOUSE_BUTTON_LEFT -> MOUSE_LEFT_SPRITE;
            case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> MOUSE_RIGHT_SPRITE;
            case GLFW.GLFW_MOUSE_BUTTON_MIDDLE -> MOUSE_MIDDLE_SPRITE;
            default -> MOUSE_SPRITE;
        };
        guiHelper.blitSprite(sprite, x, y, MOUSE_WIDTH, MOUSE_HEIGHT);
        if (sprite == MOUSE_SPRITE) {
            Component number = Component.literal(String.valueOf(button + 1)).withStyle(style -> style.withFont(SMALL_KEY_FONT));
            guiHelper.drawString(Minecraft.getInstance().font, number, x + KEY_PADDING, y + KEY_PADDING + 1, 0xFFFFFF, false);
        }
    }

    private static int labelX(int slotX, int width) {
        float anchor = SkillcastingClientConfig.KEY_LABEL_ANCHOR.get().x;
        return slotX + (int) ((SLOT_SIZE - width) * anchor) + SkillcastingClientConfig.KEY_LABEL_X_OFFSET.get();
    }

    private static int labelY(int slotY, int height) {
        float anchor = SkillcastingClientConfig.KEY_LABEL_ANCHOR.get().y;
        return slotY - KEY_OVERHANG + (int) ((SLOT_SIZE + 2 * KEY_OVERHANG - height) * anchor) + SkillcastingClientConfig.KEY_LABEL_Y_OFFSET.get();
    }

    private static String shortName(KeyMapping key) {
        String modifier = switch (key.getKeyModifier()) {
            case CONTROL -> "C+";
            case SHIFT -> "S+";
            case ALT -> "A+";
            case NONE -> "";
        };
        return modifier + shortName(key.getKey());
    }

    private static String shortName(InputConstants.Key key) {
        if (key.getType() == InputConstants.Type.MOUSE) {
            return "M" + (key.getValue() + 1);
        }
        String[] words = key.getDisplayName().getString().toUpperCase(Locale.ROOT).split(" ");
        if (words.length == 1) {
            return StringUtils.left(words[0], MAX_KEY_NAME_LENGTH);
        }
        return Arrays.stream(words).map(word -> StringUtils.left(word, 1)).collect(Collectors.joining());
    }

    private static void handleFading(Player player, SkillcastingData data) {
        if (lastTick != player.tickCount) {
            lastTick = player.tickCount;
            if (data.isCasting() || data.cooldowns().hasCooldownsActive() || data.recasts().hasRecastsActive()
                    || KeyMappings.SKILLBAR_SCROLL_MODIFIER_KEYMAP.isDown()) {
                fadeoutDelay = CONTEXTUAL_FADE_WAIT;
            }
            if (fadeoutDelay > 0) {
                fadeoutDelay--;
            }
        }
        alpha = Mth.clamp(fadeoutDelay / 20f, 0, 1);
    }

    private static void prepTranslucency() {
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
    }

    private static void flushTranslucency() {
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }
}
