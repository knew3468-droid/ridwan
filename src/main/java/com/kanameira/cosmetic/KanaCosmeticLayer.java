package com.kanameira.cosmetic;

import com.kanameira.KanaMeiraClient;
import com.kanameira.config.KanaMeiraConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.AxolotlEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.AxolotlEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

public class KanaCosmeticLayer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    private static final Identifier WHITE_TEX = Identifier.of(KanaMeiraClient.MOD_ID, "textures/misc/white.png");
    private static final Identifier AXOLOTL_BLUE = Identifier.ofVanilla("textures/entity/axolotl/axolotl_blue.png");
    private static final Identifier AXOLOTL_LUCY = Identifier.ofVanilla("textures/entity/axolotl/axolotl_lucy.png");
    private static final Identifier AXOLOTL_GOLD = Identifier.ofVanilla("textures/entity/axolotl/axolotl_gold.png");
    private static final Identifier AXOLOTL_CYAN = Identifier.ofVanilla("textures/entity/axolotl/axolotl_cyan.png");
    private static final Identifier AXOLOTL_WILD = Identifier.ofVanilla("textures/entity/axolotl/axolotl_wild.png");

    private static AxolotlEntityModel axolotlModel;
    private static final AxolotlEntityRenderState AXO_STATE = new AxolotlEntityRenderState();

    public KanaCosmeticLayer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        KanaMeiraConfig cfg = KanaMeiraConfig.get();
        String petId = cfg.cosmeticPetId;
        if (petId == null || petId.isBlank() || "none".equalsIgnoreCase(petId)) return;
        if (state.invisible || state.spectator) return;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) return;

        Entity entity = client.world.getEntityById(state.id);
        if (!(entity instanceof PlayerEntity player)) return;

        boolean isSelf = (player == client.player);
        if (!isSelf && !cfg.showCosmeticsOnOthers) return;
        if (isSelf && cfg.hideCosmeticInFirstPerson && client.options.getPerspective().isFirstPerson()) {
            return;
        }

        CosmeticCatalog.MountPoint mount = CosmeticCatalog.MountPoint.fromId(cfg.cosmeticMount);
        float userScale = Math.max(0.4f, Math.min(2.0f, cfg.cosmeticScale));
        boolean hasHelmet = !player.getEquippedStack(EquipmentSlot.HEAD).isEmpty();
        double timeSec = (System.nanoTime() / 1_000_000_000.0) % 10000.0;

        matrices.push();
        applyMountTransform(matrices, mount, hasHelmet, timeSec);
        matrices.scale(userScale, userScale, userScale);

        if (petId.startsWith("axolotl_")) {
            renderVanillaAxolotl(matrices, queue, light, petId, timeSec);
        } else {
            RenderLayer layer = RenderLayers.entityCutoutNoCull(WHITE_TEX);
            queue.submitCustom(matrices, layer, (entry, vc) ->
                    renderArticulatedPet(vc, entry, petId, light, timeSec)
            );
        }

        matrices.pop();
    }

    private void applyMountTransform(MatrixStack matrices, CosmeticCatalog.MountPoint mount, boolean hasHelmet, double timeSec) {
        PlayerEntityModel model = this.getContextModel();
        float bob = (float) Math.sin(timeSec * 3.2) * 0.025f;

        switch (mount) {
            case HEAD -> {
                if (model.head.visible) {
                    model.head.applyTransform(matrices);
                }
                float headOffsetY = (hasHelmet ? -0.56f : -0.50f) + (bob * 0.4f);
                matrices.translate(0.0f, headOffsetY, 0.0f);
            }
            case SHOULDER_LEFT -> {
                if (model.body.visible) {
                    model.body.applyTransform(matrices);
                }
                matrices.translate(0.38f, -0.02f + (bob * 0.35f), 0.02f);
            }
            case SHOULDER_RIGHT -> {
                if (model.body.visible) {
                    model.body.applyTransform(matrices);
                }
                matrices.translate(-0.38f, -0.02f + (bob * 0.35f), 0.02f);
            }
            case ORBIT -> {
                if (model.head.visible) {
                    model.head.applyTransform(matrices);
                }
                float angle = (float) (timeSec * 1.6);
                float ox = (float) Math.cos(angle) * 0.62f;
                float oz = (float) Math.sin(angle) * 0.62f;
                matrices.translate(ox, -0.35f + bob, oz);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) Math.toDegrees(-angle)));
            }
        }
    }

    private void renderVanillaAxolotl(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, String petId, double timeSec) {
        try {
            if (axolotlModel == null) {
                axolotlModel = new AxolotlEntityModel(
                        MinecraftClient.getInstance().getLoadedEntityModels().getModelPart(EntityModelLayers.AXOLOTL)
                );
            }
            AXO_STATE.inWaterValue = 1.0f;
            AXO_STATE.onGroundValue = 0.0f;
            AXO_STATE.isMovingValue = 0.35f;
            AXO_STATE.playingDeadValue = 0.0f;
            AXO_STATE.age = (float) (timeSec * 20.0);
            axolotlModel.setAngles(AXO_STATE);

            Identifier tex = switch (petId) {
                case "axolotl_lucy" -> AXOLOTL_LUCY;
                case "axolotl_gold" -> AXOLOTL_GOLD;
                case "axolotl_cyan" -> AXOLOTL_CYAN;
                case "axolotl_wild" -> AXOLOTL_WILD;
                default -> AXOLOTL_BLUE;
            };

            matrices.push();
            matrices.scale(0.55f, 0.55f, 0.55f);
            matrices.translate(0.0f, -1.28f, 0.0f);
            queue.submitModelPart(
                    axolotlModel.getRootPart(),
                    matrices,
                    RenderLayers.entityCutoutNoCull(tex),
                    light,
                    OverlayTexture.DEFAULT_UV,
                    null
            );
            matrices.pop();
        } catch (Throwable ignored) {
        }
    }

    private void renderArticulatedPet(VertexConsumer vc, MatrixStack.Entry entry, String petId, int light, double timeSec) {
        float wingFlap = (float) Math.sin(timeSec * 14.0) * 0.06f;
        float fastWing = (float) Math.sin(timeSec * 28.0) * 0.07f;
        float earWiggle = (float) Math.sin(timeSec * 5.0) * 0.02f;

        switch (petId) {
            case "allay" -> {
                box(vc, entry, -0.10f, -0.34f, -0.10f, 0.10f, -0.14f, 0.10f, 0xFF38BDF8, light);
                box(vc, entry, -0.07f, -0.27f, -0.105f, -0.03f, -0.21f, -0.095f, 0xFFE0F2FE, light);
                box(vc, entry, 0.03f, -0.27f, -0.105f, 0.07f, -0.21f, -0.095f, 0xFFE0F2FE, light);
                box(vc, entry, -0.06f, -0.14f, -0.05f, 0.06f, -0.02f, 0.05f, 0xFF0284C7, light);
                box(vc, entry, -0.26f, -0.24f + wingFlap, 0.02f, -0.06f, -0.10f + wingFlap, 0.05f, 0xFFBAE6FD, light);
                box(vc, entry, 0.06f, -0.24f + wingFlap, 0.02f, 0.26f, -0.10f + wingFlap, 0.05f, 0xFFBAE6FD, light);
            }
            case "parrot_red", "parrot_green" -> {
                int primary = "parrot_green".equals(petId) ? 0xFF22C55E : 0xFFEF4444;
                int wingCol = "parrot_green".equals(petId) ? 0xFF15803D : 0xFF2563EB;
                box(vc, entry, -0.07f, -0.22f, -0.07f, 0.07f, -0.02f, 0.07f, primary, light);
                box(vc, entry, -0.065f, -0.33f, -0.065f, 0.065f, -0.22f, 0.065f, primary, light);
                box(vc, entry, -0.025f, -0.30f, -0.11f, 0.025f, -0.25f, -0.065f, 0xFFFACC15, light);
                box(vc, entry, -0.015f, -0.39f, -0.03f, 0.015f, -0.33f, 0.04f, 0xFFF97316, light);
                box(vc, entry, -0.095f, -0.21f + wingFlap * 0.5f, -0.05f, -0.07f, -0.06f, 0.06f, wingCol, light);
                box(vc, entry, 0.07f, -0.21f + wingFlap * 0.5f, -0.05f, 0.095f, -0.06f, 0.06f, wingCol, light);
                box(vc, entry, -0.03f, -0.08f, 0.07f, 0.03f, 0.03f, 0.14f, wingCol, light);
            }
            case "bee" -> {
                box(vc, entry, -0.11f, -0.24f, -0.14f, 0.11f, -0.04f, 0.14f, 0xFFFACC15, light);
                box(vc, entry, -0.112f, -0.242f, -0.05f, 0.112f, -0.038f, 0.01f, 0xFF1E293B, light);
                box(vc, entry, -0.112f, -0.242f, 0.06f, 0.112f, -0.038f, 0.12f, 0xFF1E293B, light);
                box(vc, entry, -0.09f, -0.21f, -0.145f, -0.04f, -0.14f, -0.135f, 0xFF0F172A, light);
                box(vc, entry, 0.04f, -0.21f, -0.145f, 0.09f, -0.14f, -0.135f, 0xFF0F172A, light);
                box(vc, entry, -0.06f, -0.30f, -0.18f, -0.04f, -0.24f, -0.13f, 0xFF1E293B, light);
                box(vc, entry, 0.04f, -0.30f, -0.18f, 0.06f, -0.24f, -0.13f, 0xFF1E293B, light);
                box(vc, entry, -0.27f, -0.26f + fastWing, -0.04f, -0.08f, -0.24f + fastWing, 0.08f, 0xFFF1F5F9, light);
                box(vc, entry, 0.08f, -0.26f + fastWing, -0.04f, 0.27f, -0.24f + fastWing, 0.08f, 0xFFF1F5F9, light);
            }
            case "slime" -> {
                float squish = (float) Math.abs(Math.sin(timeSec * 4.0)) * 0.03f;
                box(vc, entry, -0.14f - squish, -0.26f + squish, -0.14f - squish, 0.14f + squish, 0.0f, 0.14f + squish, 0xFF4ADE80, light);
                box(vc, entry, -0.09f, -0.21f + squish, -0.09f, 0.09f, -0.05f, 0.09f, 0xFF15803D, light);
                box(vc, entry, -0.09f, -0.19f + squish, -0.145f - squish, -0.04f, -0.14f + squish, -0.135f - squish, 0xFF052E16, light);
                box(vc, entry, 0.04f, -0.19f + squish, -0.145f - squish, 0.09f, -0.14f + squish, -0.135f - squish, 0xFF052E16, light);
                box(vc, entry, -0.03f, -0.11f + squish, -0.145f - squish, 0.03f, -0.07f + squish, -0.135f - squish, 0xFF052E16, light);
            }
            case "magma_cube" -> {
                float hop = (float) Math.abs(Math.sin(timeSec * 4.5)) * 0.04f;
                box(vc, entry, -0.13f, -0.26f - hop, -0.13f, 0.13f, -0.02f - hop, 0.13f, 0xFF292524, light);
                box(vc, entry, -0.135f, -0.17f - hop, -0.135f, 0.135f, -0.13f - hop, 0.135f, 0xFFF97316, light);
                box(vc, entry, -0.08f, -0.21f - hop, -0.136f, -0.03f, -0.17f - hop, -0.125f, 0xFFFACC15, light);
                box(vc, entry, 0.03f, -0.21f - hop, -0.136f, 0.08f, -0.17f - hop, -0.125f, 0xFFFACC15, light);
            }
            case "rabbit" -> {
                box(vc, entry, -0.09f, -0.16f, -0.10f, 0.09f, 0.0f, 0.12f, 0xFFF8FAFC, light);
                box(vc, entry, -0.08f, -0.28f, -0.14f, 0.08f, -0.14f, -0.02f, 0xFFF8FAFC, light);
                box(vc, entry, -0.06f, -0.42f + earWiggle, -0.09f, -0.02f, -0.28f, -0.05f, 0xFFF8FAFC, light);
                box(vc, entry, 0.02f, -0.42f - earWiggle, -0.09f, 0.06f, -0.28f, -0.05f, 0xFFF8FAFC, light);
                box(vc, entry, -0.05f, -0.40f + earWiggle, -0.092f, -0.03f, -0.29f, -0.085f, 0xFFF472B6, light);
                box(vc, entry, 0.03f, -0.40f - earWiggle, -0.092f, 0.05f, -0.29f, -0.085f, 0xFFF472B6, light);
                box(vc, entry, -0.082f, -0.23f, -0.11f, -0.06f, -0.19f, -0.08f, 0xFFDC2626, light);
                box(vc, entry, 0.06f, -0.23f, -0.11f, 0.082f, -0.19f, -0.08f, 0xFFDC2626, light);
                box(vc, entry, -0.02f, -0.20f, -0.145f, 0.02f, -0.17f, -0.135f, 0xFFF472B6, light);
                box(vc, entry, -0.04f, -0.12f, 0.12f, 0.04f, -0.05f, 0.17f, 0xFFFFFFFF, light);
            }
            case "frog" -> {
                box(vc, entry, -0.12f, -0.14f, -0.12f, 0.12f, 0.0f, 0.12f, 0xFF65A30D, light);
                box(vc, entry, -0.10f, -0.06f, -0.125f, 0.10f, -0.01f, -0.08f, 0xFFFEF08A, light);
                box(vc, entry, -0.10f, -0.20f, -0.09f, -0.04f, -0.14f, -0.03f, 0xFF84CC16, light);
                box(vc, entry, 0.04f, -0.20f, -0.09f, 0.10f, -0.14f, -0.03f, 0xFF84CC16, light);
                box(vc, entry, -0.09f, -0.19f, -0.095f, -0.05f, -0.15f, -0.085f, 0xFF0F172A, light);
                box(vc, entry, 0.05f, -0.19f, -0.095f, 0.09f, -0.15f, -0.085f, 0xFF0F172A, light);
            }
            case "bat" -> {
                box(vc, entry, -0.07f, -0.22f, -0.06f, 0.07f, -0.06f, 0.06f, 0xFF57534E, light);
                box(vc, entry, -0.08f, -0.34f, -0.07f, 0.08f, -0.22f, 0.07f, 0xFF78716C, light);
                box(vc, entry, -0.08f, -0.41f, -0.02f, -0.04f, -0.34f, 0.02f, 0xFF57534E, light);
                box(vc, entry, 0.04f, -0.41f, -0.02f, 0.08f, -0.34f, 0.02f, 0xFF57534E, light);
                box(vc, entry, -0.28f, -0.24f + wingFlap, -0.02f, -0.07f, -0.10f + wingFlap, 0.02f, 0xFF44403C, light);
                box(vc, entry, 0.07f, -0.24f + wingFlap, -0.02f, 0.28f, -0.10f + wingFlap, 0.02f, 0xFF44403C, light);
            }
            case "baby_pig" -> {
                box(vc, entry, -0.09f, -0.16f, -0.08f, 0.09f, -0.04f, 0.12f, 0xFFF9A8D4, light);
                box(vc, entry, -0.08f, -0.04f, -0.07f, -0.04f, 0.0f, -0.03f, 0xFFF472B6, light);
                box(vc, entry, 0.04f, -0.04f, -0.07f, 0.08f, 0.0f, -0.03f, 0xFFF472B6, light);
                box(vc, entry, -0.08f, -0.04f, 0.07f, -0.04f, 0.0f, 0.11f, 0xFFF472B6, light);
                box(vc, entry, 0.04f, -0.04f, 0.07f, 0.08f, 0.0f, 0.11f, 0xFFF472B6, light);
                box(vc, entry, -0.13f, -0.36f, -0.19f, 0.13f, -0.12f, 0.03f, 0xFFFBCFE8, light);
                box(vc, entry, -0.06f, -0.23f, -0.23f, 0.06f, -0.15f, -0.19f, 0xFFF472B6, light);
                box(vc, entry, -0.11f, -0.27f, -0.195f, -0.07f, -0.23f, -0.185f, 0xFF0F172A, light);
                box(vc, entry, 0.07f, -0.27f, -0.195f, 0.11f, -0.23f, -0.185f, 0xFF0F172A, light);
                box(vc, entry, -0.04f, -0.20f, -0.235f, -0.02f, -0.17f, -0.225f, 0xFF9D174D, light);
                box(vc, entry, 0.02f, -0.20f, -0.235f, 0.04f, -0.17f, -0.225f, 0xFF9D174D, light);
            }
            case "baby_zombie" -> {
                box(vc, entry, -0.06f, -0.08f, -0.03f, -0.01f, 0.0f, 0.03f, 0xFF3730A3, light);
                box(vc, entry, 0.01f, -0.08f, -0.03f, 0.06f, 0.0f, 0.03f, 0xFF3730A3, light);
                box(vc, entry, -0.07f, -0.20f, -0.04f, 0.07f, -0.08f, 0.04f, 0xFF06B6D4, light);
                box(vc, entry, -0.11f, -0.19f, -0.14f, -0.07f, -0.14f, 0.02f, 0xFF65A30D, light);
                box(vc, entry, 0.07f, -0.19f, -0.14f, 0.11f, -0.14f, 0.02f, 0xFF65A30D, light);
                box(vc, entry, -0.12f, -0.42f, -0.12f, 0.12f, -0.20f, 0.12f, 0xFF65A30D, light);
                box(vc, entry, -0.09f, -0.33f, -0.125f, -0.04f, -0.29f, -0.115f, 0xFF0F172A, light);
                box(vc, entry, 0.04f, -0.33f, -0.125f, 0.09f, -0.29f, -0.115f, 0xFF0F172A, light);
            }
            case "baby_cow" -> {
                box(vc, entry, -0.09f, -0.17f, -0.08f, 0.09f, -0.05f, 0.12f, 0xFF78350F, light);
                box(vc, entry, -0.05f, -0.172f, -0.02f, 0.06f, -0.08f, 0.08f, 0xFFF8FAFC, light);
                box(vc, entry, -0.08f, -0.05f, -0.07f, -0.04f, 0.0f, -0.03f, 0xFF78350F, light);
                box(vc, entry, 0.04f, -0.05f, -0.07f, 0.08f, 0.0f, -0.03f, 0xFF78350F, light);
                box(vc, entry, -0.08f, -0.05f, 0.07f, -0.04f, 0.0f, 0.11f, 0xFF78350F, light);
                box(vc, entry, 0.04f, -0.05f, 0.07f, 0.08f, 0.0f, 0.11f, 0xFF78350F, light);
                box(vc, entry, -0.12f, -0.37f, -0.18f, 0.12f, -0.14f, 0.02f, 0xFF92400E, light);
                box(vc, entry, -0.08f, -0.22f, -0.20f, 0.08f, -0.15f, -0.17f, 0xFFFDE68A, light);
                box(vc, entry, -0.14f, -0.41f, -0.10f, -0.11f, -0.35f, -0.07f, 0xFFE2E8F0, light);
                box(vc, entry, 0.11f, -0.41f, -0.10f, 0.14f, -0.35f, -0.07f, 0xFFE2E8F0, light);
                box(vc, entry, -0.10f, -0.29f, -0.185f, -0.06f, -0.25f, -0.175f, 0xFF0F172A, light);
                box(vc, entry, 0.06f, -0.29f, -0.185f, 0.10f, -0.25f, -0.175f, 0xFF0F172A, light);
            }
            case "baby_wolf" -> {
                box(vc, entry, -0.08f, -0.15f, -0.06f, 0.08f, -0.04f, 0.12f, 0xFFCBD5E1, light);
                box(vc, entry, -0.07f, -0.04f, -0.05f, -0.03f, 0.0f, -0.01f, 0xFF94A3B8, light);
                box(vc, entry, 0.03f, -0.04f, -0.05f, 0.07f, 0.0f, -0.01f, 0xFF94A3B8, light);
                box(vc, entry, -0.07f, -0.04f, 0.07f, -0.03f, 0.0f, 0.11f, 0xFF94A3B8, light);
                box(vc, entry, 0.03f, -0.04f, 0.07f, 0.07f, 0.0f, 0.11f, 0xFF94A3B8, light);
                box(vc, entry, -0.09f, -0.17f, -0.08f, 0.09f, -0.12f, -0.03f, 0xFFEF4444, light);
                box(vc, entry, -0.11f, -0.35f, -0.17f, 0.11f, -0.15f, 0.01f, 0xFFE2E8F0, light);
                box(vc, entry, -0.05f, -0.23f, -0.23f, 0.05f, -0.16f, -0.17f, 0xFFCBD5E1, light);
                box(vc, entry, -0.10f, -0.40f, -0.08f, -0.05f, -0.35f, -0.04f, 0xFF94A3B8, light);
                box(vc, entry, 0.05f, -0.40f, -0.08f, 0.10f, -0.35f, -0.04f, 0xFF94A3B8, light);
                box(vc, entry, -0.09f, -0.28f, -0.175f, -0.05f, -0.24f, -0.165f, 0xFF0F172A, light);
                box(vc, entry, 0.05f, -0.28f, -0.175f, 0.09f, -0.24f, -0.165f, 0xFF0F172A, light);
                box(vc, entry, -0.02f + earWiggle, -0.15f, 0.12f, 0.02f + earWiggle, -0.08f, 0.22f, 0xFFCBD5E1, light);
            }
            case "baby_fox" -> {
                box(vc, entry, -0.08f, -0.14f, -0.06f, 0.08f, -0.03f, 0.12f, 0xFFF97316, light);
                box(vc, entry, -0.07f, -0.03f, -0.05f, -0.03f, 0.0f, -0.01f, 0xFF1E293B, light);
                box(vc, entry, 0.03f, -0.03f, -0.05f, 0.07f, 0.0f, -0.01f, 0xFF1E293B, light);
                box(vc, entry, -0.12f, -0.33f, -0.17f, 0.12f, -0.14f, 0.01f, 0xFFFB923C, light);
                box(vc, entry, -0.122f, -0.20f, -0.172f, 0.122f, -0.14f, -0.08f, 0xFFF8FAFC, light);
                box(vc, entry, -0.05f, -0.21f, -0.23f, 0.05f, -0.15f, -0.17f, 0xFFFB923C, light);
                box(vc, entry, -0.11f, -0.39f, -0.09f, -0.05f, -0.33f, -0.05f, 0xFFEA580C, light);
                box(vc, entry, 0.05f, -0.39f, -0.09f, 0.11f, -0.33f, -0.05f, 0xFFEA580C, light);
                box(vc, entry, -0.09f, -0.26f, -0.175f, -0.05f, -0.22f, -0.165f, 0xFF0F172A, light);
                box(vc, entry, 0.05f, -0.26f, -0.175f, 0.09f, -0.22f, -0.165f, 0xFF0F172A, light);
                box(vc, entry, -0.04f, -0.13f, 0.12f, 0.04f, -0.05f, 0.22f, 0xFFF97316, light);
                box(vc, entry, -0.042f, -0.132f, 0.22f, 0.042f, -0.048f, 0.27f, 0xFFFFFFFF, light);
            }
            case "baby_cat" -> {
                box(vc, entry, -0.07f, -0.14f, -0.06f, 0.07f, -0.03f, 0.12f, 0xFFFDE68A, light);
                box(vc, entry, -0.06f, -0.03f, -0.05f, -0.02f, 0.0f, -0.01f, 0xFFFFFFFF, light);
                box(vc, entry, 0.02f, -0.03f, -0.05f, 0.06f, 0.0f, -0.01f, 0xFFFFFFFF, light);
                box(vc, entry, -0.11f, -0.33f, -0.16f, 0.11f, -0.14f, 0.01f, 0xFFFEF3C7, light);
                box(vc, entry, -0.10f, -0.38f, -0.09f, -0.05f, -0.33f, -0.05f, 0xFFF59E0B, light);
                box(vc, entry, 0.05f, -0.38f, -0.09f, 0.10f, -0.33f, -0.05f, 0xFFF59E0B, light);
                box(vc, entry, -0.08f, -0.26f, -0.165f, -0.04f, -0.22f, -0.155f, 0xFF10B981, light);
                box(vc, entry, 0.04f, -0.26f, -0.165f, 0.08f, -0.22f, -0.155f, 0xFF10B981, light);
                box(vc, entry, -0.02f, -0.21f, -0.175f, 0.02f, -0.18f, -0.16f, 0xFFF472B6, light);
                box(vc, entry, -0.015f + earWiggle, -0.22f, 0.12f, 0.015f + earWiggle, -0.08f, 0.16f, 0xFFF59E0B, light);
            }
            default -> box(vc, entry, -0.10f, -0.20f, -0.10f, 0.10f, 0.0f, 0.10f, 0xFF60A5FA, light);
        }
    }

    private void box(VertexConsumer vc, MatrixStack.Entry entry,
                     float x1, float y1, float z1,
                     float x2, float y2, float z2,
                     int argb, int light) {
        int topCol = shade(argb, 1.00f);
        int northSouthCol = shade(argb, 0.86f);
        int eastWestCol = shade(argb, 0.78f);
        int bottomCol = shade(argb, 0.65f);

        quad(vc, entry, x1, y1, z2, x2, y1, z2, x2, y1, z1, x1, y1, z1, 0f, -1f, 0f, topCol, light);
        quad(vc, entry, x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2, 0f, 1f, 0f, bottomCol, light);
        quad(vc, entry, x1, y1, z1, x2, y1, z1, x2, y2, z1, x1, y2, z1, 0f, 0f, -1f, northSouthCol, light);
        quad(vc, entry, x2, y1, z2, x1, y1, z2, x1, y2, z2, x2, y2, z2, 0f, 0f, 1f, northSouthCol, light);
        quad(vc, entry, x1, y1, z2, x1, y1, z1, x1, y2, z1, x1, y2, z2, -1f, 0f, 0f, eastWestCol, light);
        quad(vc, entry, x2, y1, z1, x2, y1, z2, x2, y2, z2, x2, y2, z1, 1f, 0f, 0f, eastWestCol, light);
    }

    private void quad(VertexConsumer vc, MatrixStack.Entry entry,
                      float x1, float y1, float z1,
                      float x2, float y2, float z2,
                      float x3, float y3, float z3,
                      float x4, float y4, float z4,
                      float nx, float ny, float nz,
                      int argb, int light) {
        vert(vc, entry, x1, y1, z1, nx, ny, nz, argb, light);
        vert(vc, entry, x2, y2, z2, nx, ny, nz, argb, light);
        vert(vc, entry, x3, y3, z3, nx, ny, nz, argb, light);
        vert(vc, entry, x4, y4, z4, nx, ny, nz, argb, light);
    }

    private void vert(VertexConsumer vc, MatrixStack.Entry entry,
                      float x, float y, float z,
                      float nx, float ny, float nz,
                      int argb, int light) {
        vc.vertex(entry, x, y, z)
                .color(argb)
                .texture(0.5f, 0.5f)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(entry, nx, ny, nz);
    }

    private int shade(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, Math.round(((argb >>> 16) & 0xFF) * factor));
        int g = Math.min(255, Math.round(((argb >>> 8) & 0xFF) * factor));
        int b = Math.min(255, Math.round((argb & 0xFF) * factor));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
