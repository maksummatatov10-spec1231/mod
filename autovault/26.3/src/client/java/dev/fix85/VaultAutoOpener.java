package dev.fix85;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultSharedData;
import net.minecraft.world.level.block.entity.vault.VaultState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.item.component.SwingAnimation;

/** Автоматически открывает сейфы (vault), если в них лежит подходящий предмет. */
public final class VaultAutoOpener {
    private static final int OPEN_COOLDOWN_TICKS = 8;
    private static final InteractionHand[] HAND_ORDER = {InteractionHand.MAIN_HAND, InteractionHand.OFF_HAND};

    private static int cooldown;
    private static Level lastLevel;
    private static BlockPos hudPos;
    private static String hudItem = "";

    private VaultAutoOpener() {}

    public static void onClientTick(Minecraft client) {
        if (cooldown > 0) {
            cooldown--;
        }

        Level level = client.level;
        if (level != lastLevel) {
            lastLevel = level;
            cooldown = 0;
            clearHud();
        }

        if (level == null || client.player == null || client.gameMode == null) {
            clearHud();
            return;
        }

        // Не работаем, пока открыт любой экран (инвентарь, чат, настройки): иначе
        // клиент отправляет взаимодействия из меню и это рассинхронизирует игру.
        if (client.gui.screen() != null) {
            clearHud();
            return;
        }

        if (!Config.get().enabled) {
            clearHud();
            return;
        }

        HitResult hitResult = client.hitResult;
        if (!(hitResult instanceof BlockHitResult blockHit)) {
            clearHud();
            return;
        }

        BlockPos pos = blockHit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof VaultBlock)) {
            clearHud();
            return;
        }

        if (state.getValue(VaultBlock.STATE) != VaultState.ACTIVE) {
            clearHud();
            return;
        }

        boolean ominous = state.getValue(VaultBlock.OMINOUS);
        if (ominous ? !Config.get().openOminous : !Config.get().openNormal) {
            clearHud();
            return;
        }

        LocalPlayer player = client.player;
        ItemStack display = getDisplayItem(level, pos);
        String displayId = itemId(display);

        // Один поиск предмета на тик: и HUD, и фильтр используют один и тот же результат.
        updateHud(player, pos, display, displayId);

        if (cooldown > 0) {
            return;
        }

        InteractionHand hand = findMatchingKeyHand(player, ominous);
        if (hand == null) {
            return;
        }

        if (Config.get().useFilter && !displayPassesFilter(display, displayId)) {
            return;
        }

        InteractionResult actionResult = client.gameMode.useItemOn(player, hand, blockHit);
        if (actionResult.consumesAction()) {
            player.swing(hand, SwingAnimation.DEFAULT, true);
            cooldown = OPEN_COOLDOWN_TICKS;
        }
    }

    private static void updateHud(LocalPlayer player, BlockPos pos, ItemStack display, String displayId) {
        if (display == null || display.isEmpty()) {
            clearHud();
            return;
        }
        // Раньше сообщение отправлялось каждый тик и мигало. Теперь — только при смене цели.
        if (pos.equals(hudPos) && displayId.equals(hudItem)) {
            return;
        }
        hudPos = pos;
        hudItem = displayId;

        Component name = display.getHoverName();
        boolean windBurst = "minecraft:enchanted_book".equals(displayId) && hasWindBurst(display);
        player.sendOverlayMessage(Component.translatable(
                windBurst ? "autovault.hud.spinning_item_wind_burst" : "autovault.hud.spinning_item", name));
    }

    private static void clearHud() {
        hudPos = null;
        hudItem = "";
    }

    /** Ищет руку, в которой лежит ключ, подходящий именно к этому типу сейфа. */
    private static InteractionHand findMatchingKeyHand(Player player, boolean ominous) {
        for (InteractionHand hand : HAND_ORDER) {
            if (keyMatchesVault(player.getItemInHand(hand), ominous)) {
                return hand;
            }
        }
        return null;
    }

    private static boolean keyMatchesVault(ItemStack stack, boolean ominousVault) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return stack.getItem() == (ominousVault ? Items.OMINOUS_TRIAL_KEY : Items.TRIAL_KEY);
    }

    private static ItemStack getDisplayItem(Level level, BlockPos pos) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof VaultBlockEntity vault)) {
            return null;
        }
        VaultSharedData shared = vault.getSharedData();
        if (shared == null || !shared.hasDisplayItem()) {
            return null;
        }
        return shared.getDisplayItem();
    }

    private static String itemId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id == null ? "" : id.toString();
    }

    private static boolean displayPassesFilter(ItemStack display, String displayId) {
        if (display == null || display.isEmpty() || displayId.isEmpty()) {
            return false;
        }
        Config config = Config.get();
        if (!config.filter.contains(displayId)) {
            return false;
        }
        if ("minecraft:enchanted_book".equals(displayId) && config.requireWindBurstOnBook) {
            return hasWindBurst(display);
        }
        return true;
    }

    private static boolean hasWindBurst(ItemStack stack) {
        ItemEnchantments enchantments = stack.get(DataComponents.STORED_ENCHANTMENTS);
        if (enchantments == null) {
            return false;
        }
        for (var entry : enchantments.entrySet()) {
            if (entry.getKey().is(Enchantments.WIND_BURST)) {
                return true;
            }
        }
        return false;
    }
}
