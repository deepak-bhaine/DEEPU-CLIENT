 package com.example;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class ExampleModClient implements ClientModInitializer {
    static final MinecraftClient mc = MinecraftClient.getInstance();
    public static final String NAME = "DEEPU CLIENT";
    public static final List<Module> MODULES = new ArrayList<>();

    public static abstract class Module {
        public final String name; public boolean on;
        Module(String name) { this.name = name; }
        void onEnable() {}
        void onDisable() {}
        void tick(MinecraftClient mc, PlayerEntity p) {}
        void toggle() { on = !on; if (on) onEnable(); else onDisable(); }
    }

    @Override
    public void onInitializeClient() {
        MODULES.add(new Module("Killaura") {
            void tick(MinecraftClient mc, PlayerEntity p) {
                Entity best = null; double bd = 4.2;
                for (Entity e : mc.world.getEntities()) {
                    if (e == p || !(e instanceof LivingEntity le) || !le.isAlive()) continue;
                    if (!(e instanceof PlayerEntity || e instanceof HostileEntity)) continue;
                    double d = p.distanceTo(e);
                    if (d < bd) { bd = d; best = e; }
                }
                if (best != null && p.getAttackCooldownProgress(0.5f) >= 1f) {
                    mc.interactionManager.attackEntity(p, best);
                    p.swingHand(Hand.MAIN_HAND);
                }
            }
        });
        MODULES.add(new Module("Auto Totem") {
            void tick(MinecraftClient mc, PlayerEntity p) {
                if (p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING) || mc.currentScreen != null) return;
                for (int i = 9; i <= 44; i++) {
                    if (p.playerScreenHandler.getSlot(i).getStack().isOf(Items.TOTEM_OF_UNDYING)) {
                        mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, i, 40, SlotActionType.SWAP, p);
                        return;
                    }
                }
            }
        });
        MODULES.add(new Module("Player ESP") {
            void tick(MinecraftClient mc, PlayerEntity p) {
                for (PlayerEntity o : mc.world.getPlayers()) if (o != p) o.setGlowing(true);
            }
            void onDisable() {
                if (mc.world != null) for (PlayerEntity o : mc.world.getPlayers()) o.setGlowing(false);
            }
        });
        MODULES.add(new Module("Fullbright") {
            void tick(MinecraftClient mc, PlayerEntity p) {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 1000, 0, false, false, false));
            }
            void onDisable() { if (mc.player != null) mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION); }
        });
        MODULES.add(new Module("Sprint") {
            void tick(MinecraftClient mc, PlayerEntity p) {
                if (mc.player.input.movementForward > 0 && !p.isSneaking() && p.getHungerManager().getFoodLevel() > 6)
                    p.setSprinting(true);
            }
        });
        MODULES.add(new Module("Flight") {
            void tick(MinecraftClient mc, PlayerEntity p) { p.getAbilities().allowFlying = true; }
            void onDisable() {
                PlayerEntity p = mc.player;
                if (p != null && !p.isCreative() && !p.isSpectator()) {
                    p.getAbilities().allowFlying = false; p.getAbilities().flying = false;
                }
            }
        });
        MODULES.add(new Module("NoFall") {
            void tick(MinecraftClient mc, PlayerEntity p) {
                if (p.fallDistance > 2f && !p.getAbilities().flying)
                    mc.player.networkHandler.sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(true, false));
            }
        });
        MODULES.add(new Module("Step") {
            void tick(MinecraftClient mc, PlayerEntity p) {
                var a = p.getAttributeInstance(EntityAttributes.STEP_HEIGHT);
                if (a != null && a.getBaseValue() != 1.0) a.setBaseValue(1.0);
            }
            void onDisable() {
                if (mc.player == null) return;
                var a = mc.player.getAttributeInstance(EntityAttributes.STEP_HEIGHT);
                if (a != null) a.setBaseValue(0.6);
            }
        });
        MODULES.add(new Module("Speed") {
            void tick(MinecraftClient mc, PlayerEntity p) {
                if (!p.isOnGround() || mc.player.input.movementForward <= 0) return;
                Vec3d v = p.getVelocity();
                if (Math.hypot(v.x, v.z) < 0.35) p.setVelocity(v.x * 1.25, v.y, v.z * 1.25);
            }
        });
        MODULES.add(new Module("Spider") {
            void tick(MinecraftClient mc, PlayerEntity p) {
                if (p.horizontalCollision) {
                    Vec3d v = p.getVelocity();
                    p.setVelocity(v.x, 0.2, v.z);
                }
            }
        });

        KeyBinding menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.deepuclient.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT,
            KeyBinding.Category.create(Identifier.of("deepuclient", "main"))));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.wasPressed()) client.setScreen(new MenuScreen());
            if (client.player == null || client.world == null) return;
            for (Module m : MODULES) if (m.on) m.tick(client, client.player);
        });

        HudElementRegistry.addLast(Identifier.of("deepuclient", "hud"), (ctx, tick) -> {
            ctx.drawTextWithShadow(mc.textRenderer, NAME, 4, 4, 0xFFFF5555);
            int y = 16;
            for (Module m : MODULES) if (m.on) {
                ctx.drawTextWithShadow(mc.textRenderer, m.name, 4, y, 0xFF55FF55);
                y += 10;
            }
        });
    }

    static class MenuScreen extends Screen {
        MenuScreen() { super(Text.literal(NAME)); }

        @Override
        protected void init() {
            int w = 120, h = 20, cols = 2;
            int x0 = width / 2 - w - 2, y0 = height / 2 - 60;
            for (int i = 0; i < MODULES.size(); i++) {
                Module m = MODULES.get(i);
                int x = x0 + (i % cols) * (w + 4), y = y0 + (i / cols) * (h + 4);
                addDrawableChild(ButtonWidget.builder(label(m), b -> {
                    m.toggle(); b.setMessage(label(m));
                }).dimensions(x, y, w, h).build());
            }
        }

        static Text label(Module m) { return Text.literal(m.name + ": " + (m.on ? "ON" : "OFF")); }
    }
								   }
