package com.kanameira;

import com.kanameira.config.KanaMeiraConfig;
import com.kanameira.cosmetic.CosmeticCatalog;
import com.kanameira.cosmetic.KanaCosmeticLayer;
import com.kanameira.media.KanaAudioEngine;
import com.kanameira.social.LocalGalleryService;
import com.kanameira.ui.CoverArtCache;
import com.kanameira.ui.DynamicIslandHud;
import com.kanameira.ui.KanaMeiraScreen;
import com.kanameira.wiki.MinecraftWikiService;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class KanaMeiraClient implements ClientModInitializer {
    public static final String MOD_ID = "kanameira";
    public static KeyBinding OPEN_HUB_KEY;
    public static KeyBinding CYCLE_COSMETIC_KEY;

    @Override
    public void onInitializeClient() {
        KanaMeiraConfig.get();
        LocalGalleryService.getCustomPhotosDir();
        MinecraftWikiService.getCacheDir();

        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of(MOD_ID, "general"));
        OPEN_HUB_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.kanameira.open",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_M,
                category
        ));
        CYCLE_COSMETIC_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.kanameira.cycle_cosmetic",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_K,
                category
        ));

        // 1. Registrasi Layer Kosmetik 3D pada PlayerEntityRenderer (1.21.11)
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((entityType, entityRenderer, registrationHelper, context) -> {
            if (entityRenderer instanceof PlayerEntityRenderer playerRenderer) {
                registrationHelper.register(new KanaCosmeticLayer(playerRenderer));
            }
        });

        // 2. Keybind Tick & Gamma Boost
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (OPEN_HUB_KEY.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(new KanaMeiraScreen());
                }
            }
            while (CYCLE_COSMETIC_KEY.wasPressed()) {
                KanaMeiraConfig cfg = KanaMeiraConfig.get();
                cfg.cosmeticPetId = CosmeticCatalog.cycleNext(cfg.cosmeticPetId);
                cfg.save();
                if (client.player != null) {
                    CosmeticCatalog.CosmeticPet pet = CosmeticCatalog.byId(cfg.cosmeticPetId);
                    client.player.sendMessage(Text.literal("§d[Kana Meira]§f Companion: §b" + pet.name()), true);
                }
            }
            if (KanaMeiraConfig.get().gammaBoost && client.options != null) {
                if (client.options.getGamma().getValue() < 8.0) {
                    client.options.getGamma().setValue(10.0);
                }
            }
        });

        // 3. Dynamic Island / Notch HUD + Synced Lyrics + Pinned Gallery Photo Overlay
        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.of(MOD_ID, "hud_overlay"),
                (drawContext, tickCounter) -> {
                    MinecraftClient client = MinecraftClient.getInstance();
                    if (client.currentScreen == null) {
                        DynamicIslandHud.renderHud(drawContext, client, false);
                    }
                }
        );

        // 4. Kontrol Sentuh Ekspansi Dynamic Island & Overlay Foto saat Menu Chat terbuka
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof ChatScreen) {
                ScreenEvents.afterRender(screen).register((scr, drawContext, mouseX, mouseY, tickDelta) ->
                        DynamicIslandHud.renderHud(drawContext, client, true)
                );

                ScreenMouseEvents.allowMouseClick(screen).register((scr, click) -> {
                    if (DynamicIslandHud.handleChatTouchClick(scaledWidth, scaledHeight, click.x(), click.y())) {
                        return false;
                    }
                    return true;
                });
            }
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            KanaAudioEngine.get().shutdown();
            CoverArtCache.clear();
        });
    }
}
