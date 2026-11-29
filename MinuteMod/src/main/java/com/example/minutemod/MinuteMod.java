package com.example.minutemod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Клиентский мод (работает в одиночной игре): раз в минуту с игроком происходит
 * случайное безопасное событие. Действия выполняются на встроенном сервере.
 */
public class MinuteMod implements ClientModInitializer {

    private static final int INTERVAL_TICKS = 20 * 60; // 1 минута

    private record Action(String name, Consumer<ServerPlayer> run) {}

    private final Random rnd = new Random();
    private final List<Action> actions = new ArrayList<>();
    private int ticks = 0;
    private int lastIndex = -1;

    @Override
    public void onInitializeClient() {
        // 1. Левитация 5 сек, затем плавное падение ещё 4 сек (без урона от падения)
        actions.add(new Action("Левитация!", p -> {
            fx(p, MobEffects.LEVITATION, 5, 0);
            fx(p, MobEffects.SLOW_FALLING, 9, 0);   // 5 сек полёта + 4 сек мягкого спуска
            fx(p, MobEffects.FIRE_RESISTANCE, 20, 0); // чтобы не упасть в лаву
        }));
        // 2. Перемешивание инвентаря (основные 36 слотов, броня и левая рука не трогаются)
        actions.add(new Action("Инвентарь перемешан!", MinuteMod::shuffleInventory));
        // 3. Скорость
        actions.add(new Action("Ускорение!", p -> fx(p, MobEffects.SPEED, 15, 2)));
        // 4. Супер-прыжок + мягкое приземление
        actions.add(new Action("Супер-прыжок!", p -> {
            fx(p, MobEffects.JUMP_BOOST, 15, 4);
            fx(p, MobEffects.SLOW_FALLING, 20, 0);
        }));
        // 5. Ночное зрение
        actions.add(new Action("Ночное зрение!", p -> fx(p, MobEffects.NIGHT_VISION, 30, 0)));
        // 6. Свечение
        actions.add(new Action("Ты светишься!", p -> fx(p, MobEffects.GLOWING, 15, 0)));
        // 7. Быстрая добыча
        actions.add(new Action("Быстрая добыча!", p -> fx(p, MobEffects.HASTE, 20, 2)));
        // 8. Подводный режим
        actions.add(new Action("Подводный режим!", p -> {
            fx(p, MobEffects.WATER_BREATHING, 30, 0);
            fx(p, MobEffects.DOLPHINS_GRACE, 30, 0);
        }));
        // 9. Полная сытость
        actions.add(new Action("Ты сыт!", p -> p.getFoodData().setFoodLevel(20)));
        // 10. Регенерация
        actions.add(new Action("Исцеление!", p -> fx(p, MobEffects.REGENERATION, 8, 1)));

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.player == null || server == null) { ticks = 0; return; }
        if (mc.isPaused()) return;
        if (++ticks < INTERVAL_TICKS) return;
        ticks = 0;

        UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null || !p.isAlive()) return;
            int i;
            do { i = rnd.nextInt(actions.size()); } while (i == lastIndex && actions.size() > 1);
            lastIndex = i;
            Action a = actions.get(i);
            a.run().accept(p);
            p.displayClientMessage(Component.literal("Минута прошла: " + a.name()), true);
        });
    }

    private static void fx(ServerPlayer p, Holder<MobEffect> effect, int seconds, int amplifier) {
        p.addEffect(new MobEffectInstance(effect, seconds * 20, amplifier));
    }

    private static void shuffleInventory(ServerPlayer p) {
        var inv = p.getInventory();
        List<ItemStack> stacks = new ArrayList<>();
        for (int i = 0; i < 36; i++) stacks.add(inv.getItem(i));
        Collections.shuffle(stacks);
        for (int i = 0; i < 36; i++) inv.setItem(i, stacks.get(i));
        p.containerMenu.broadcastChanges();
    }
}
