package dev.fix85.gui;

import dev.fix85.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Экран настроек.
 *
 * <p>Виджеты создаются один раз в {@link #init()}, дальше только обновляются их подписи —
 * никаких {@code rebuildWidgets()} из обработчиков кнопок (это ломало фокус в поле ввода и
 * могло приводить к {@code ConcurrentModificationException}). Раскладка центрируется по высоте.</p>
 */
public class AutoVaultConfigScreen extends Screen {
    private static final int ROW_H = 20;
    private static final int ROW_STEP = 25;
    private static final int CUSTOM_ROWS = 3;
    private static final int DESIGN_HEIGHT = 200;

    private final Screen parent;

    private EditBox customItemField;
    private Button enabledBtn;
    private Button normalBtn;
    private Button ominousBtn;
    private Button filterBtn;
    private Button windBurstBtn;
    private Button tridentBtn;
    private Button maceBtn;
    private Button coreBtn;
    private Button bookBtn;
    private Button addRemoveBtn;

    private final Button[] customButtons = new Button[CUSTOM_ROWS];
    private final String[] customIds = new String[CUSTOM_ROWS];

    private int titleY;
    private int headerY;
    private int footerY;
    private int leftCenter;
    private int midCenter;
    private int rightCenter;

    private int extraCustomCount;
    private Component statusLine;

    public AutoVaultConfigScreen(Screen parent) {
        super(Component.translatable("autovault.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int top = Math.max(20, (this.height - DESIGN_HEIGHT) / 2);

        titleY = top;
        headerY = top + 30;
        int y1 = top + 43;
        int y2 = y1 + ROW_STEP;
        int y3 = y2 + ROW_STEP;
        int y4 = y3 + ROW_STEP;
        footerY = y4 + 45;

        int leftX = cx - 180;
        int leftW = 110;
        leftCenter = leftX + leftW / 2;

        int midX = cx - 55;
        int midW = 110;
        midCenter = midX + midW / 2;

        int rightX = cx + 70;
        int rightW = 115;
        rightCenter = rightX + rightW / 2;

        enabledBtn = addRenderableWidget(Button.builder(Component.empty(), b -> {
            Config.get().enabled = !Config.get().enabled;
            apply();
        }).bounds(leftX, y1, leftW, ROW_H)
                .tooltip(Tooltip.create(Component.translatable("autovault.gui.tooltip.enabled")))
                .build());

        normalBtn = addRenderableWidget(Button.builder(Component.empty(), b -> {
            Config.get().openNormal = !Config.get().openNormal;
            apply();
        }).bounds(leftX, y2, leftW, ROW_H)
                .tooltip(Tooltip.create(Component.translatable("autovault.gui.tooltip.normal")))
                .build());

        ominousBtn = addRenderableWidget(Button.builder(Component.empty(), b -> {
            Config.get().openOminous = !Config.get().openOminous;
            apply();
        }).bounds(leftX, y3, leftW, ROW_H)
                .tooltip(Tooltip.create(Component.translatable("autovault.gui.tooltip.ominous")))
                .build());

        filterBtn = addRenderableWidget(Button.builder(Component.empty(), b -> {
            Config.get().useFilter = !Config.get().useFilter;
            apply();
        }).bounds(midX, y1, midW, ROW_H)
                .tooltip(Tooltip.create(Component.translatable("autovault.gui.tooltip.use_filter")))
                .build());

        int itemW = 53;
        tridentBtn = addRenderableWidget(Button.builder(Component.empty(), b -> toggleItem("minecraft:trident"))
                .bounds(midX, y2, itemW, ROW_H)
                .tooltip(Tooltip.create(Component.translatable("autovault.gui.tooltip.trident")))
                .build());

        maceBtn = addRenderableWidget(Button.builder(Component.empty(), b -> toggleItem("minecraft:mace"))
                .bounds(midX + 57, y2, itemW, ROW_H)
                .tooltip(Tooltip.create(Component.translatable("autovault.gui.tooltip.mace")))
                .build());

        coreBtn = addRenderableWidget(Button.builder(Component.empty(), b -> toggleItem("minecraft:heavy_core"))
                .bounds(midX, y3, itemW, ROW_H)
                .tooltip(Tooltip.create(Component.translatable("autovault.gui.tooltip.core")))
                .build());

        bookBtn = addRenderableWidget(Button.builder(Component.empty(), b -> toggleItem("minecraft:enchanted_book"))
                .bounds(midX + 57, y3, itemW, ROW_H)
                .tooltip(Tooltip.create(Component.translatable("autovault.gui.tooltip.book")))
                .build());

        windBurstBtn = addRenderableWidget(Button.builder(Component.empty(), b -> {
            Config.get().requireWindBurstOnBook = !Config.get().requireWindBurstOnBook;
            apply();
        }).bounds(midX, y4, midW, ROW_H)
                .tooltip(Tooltip.create(Component.translatable("autovault.gui.tooltip.wind_burst")))
                .build());

        customItemField = addRenderableWidget(new EditBox(this.font, rightX, y1, rightW, ROW_H,
                Component.translatable("autovault.gui.custom_input")));
        customItemField.setHint(Component.literal("minecraft:diamond"));
        customItemField.setMaxLength(64);

        addRemoveBtn = addRenderableWidget(Button.builder(Component.translatable("autovault.gui.add_remove"),
                        b -> addOrRemove())
                .bounds(rightX, y2, rightW, ROW_H)
                .tooltip(Tooltip.create(Component.translatable("autovault.gui.tooltip.add_remove_btn")))
                .build());

        for (int i = 0; i < CUSTOM_ROWS; i++) {
            final int index = i;
            customButtons[i] = addRenderableWidget(Button.builder(Component.empty(), b -> {
                String id = customIds[index];
                if (id != null) {
                    Config.get().filter.remove(id);
                    apply();
                }
            }).bounds(rightX, y3 + i * ROW_H, rightW, ROW_H - 2).build());
        }

        addRenderableWidget(Button.builder(Component.translatable("autovault.gui.clear_list"), b -> {
            Config.get().filter.removeIf(id -> !Config.PRESETS.contains(id));
            apply();
        }).bounds(rightX, footerY, rightW, ROW_H)
                .tooltip(Tooltip.create(Component.translatable("autovault.gui.tooltip.clear_list")))
                .build());

        addRenderableWidget(Button.builder(Component.translatable("autovault.gui.reset"), b -> {
            Config.resetToDefaults();
            apply();
        }).bounds(cx - 110, footerY, 105, ROW_H)
                .tooltip(Tooltip.create(Component.translatable("autovault.gui.tooltip.reset")))
                .build());

        addRenderableWidget(Button.builder(Component.translatable("autovault.gui.done"), b -> onClose())
                .bounds(cx + 5, footerY, 105, ROW_H)
                .tooltip(Tooltip.create(Component.translatable("autovault.gui.tooltip.done")))
                .build());

        syncWidgets();
    }

    private void toggleItem(String id) {
        if (!Config.get().filter.remove(id)) {
            Config.get().filter.add(id);
        }
        apply();
    }

    private void addOrRemove() {
        String raw = customItemField.getValue().trim();
        if (raw.isEmpty()) {
            return;
        }
        String normalized = raw.toLowerCase(Locale.ROOT);
        Identifier identifier = Identifier.tryParse(normalized);
        if (identifier == null) {
            statusLine = Component.translatable("autovault.gui.invalid_id", raw);
            return;
        }
        String id = identifier.toString();
        if (!Config.get().filter.remove(id)) {
            Config.get().filter.add(id);
        }
        customItemField.setValue("");
        apply();
    }

    /** Единственное место, где настройки пишутся на диск, и подписи обновляются без пересборки виджетов. */
    private void apply() {
        Config.save();
        statusLine = null;
        syncWidgets();
    }

    private void syncWidgets() {
        Config config = Config.get();

        enabledBtn.setMessage(toggleLabel("autovault.gui.auto_vault", config.enabled));
        normalBtn.setMessage(toggleLabel("autovault.gui.normal_vaults", config.openNormal));
        ominousBtn.setMessage(toggleLabel("autovault.gui.ominous_vaults", config.openOminous));
        filterBtn.setMessage(toggleLabel("autovault.gui.use_filter", config.useFilter));
        windBurstBtn.setMessage(toggleLabel("autovault.gui.wind_burst_only", config.requireWindBurstOnBook));
        windBurstBtn.active = config.useFilter && config.filter.contains("minecraft:enchanted_book");

        tridentBtn.setMessage(itemLabel("autovault.gui.trident", "minecraft:trident"));
        maceBtn.setMessage(itemLabel("autovault.gui.mace", "minecraft:mace"));
        coreBtn.setMessage(itemLabel("autovault.gui.core", "minecraft:heavy_core"));
        bookBtn.setMessage(itemLabel("autovault.gui.book", "minecraft:enchanted_book"));

        List<String> custom = new ArrayList<>();
        for (String id : config.filter) {
            if (!Config.PRESETS.contains(id)) {
                custom.add(id);
            }
        }
        extraCustomCount = Math.max(0, custom.size() - CUSTOM_ROWS);
        for (int i = 0; i < CUSTOM_ROWS; i++) {
            Button button = customButtons[i];
            if (i < custom.size()) {
                String id = custom.get(i);
                customIds[i] = id;
                button.visible = true;
                button.active = true;
                button.setMessage(Component.literal("\u00a7c\u2716 \u00a77" + shorten(id)));
            } else {
                customIds[i] = null;
                button.visible = false;
                button.active = false;
            }
        }
    }

    private static String shorten(String id) {
        String name = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
        return name.length() > 13 ? name.substring(0, 11) + ".." : name;
    }

    private Component toggleLabel(String key, boolean value) {
        return Component.translatable(key)
                .append(Component.literal(": "))
                .append(Component.translatable(value ? "autovault.state.on" : "autovault.state.off"));
    }

    private Component itemLabel(String key, String id) {
        boolean has = Config.get().filter.contains(id);
        return Component.literal(has ? "\u00a7a\u2714 " : "\u00a7c\u2716 ")
                .append(Component.translatable(key));
    }

    @Override
    public void onClose() {
        Config.save();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(parent);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float delta) {
        super.extractRenderState(extractor, mouseX, mouseY, delta);
        int cx = this.width / 2;

        extractor.centeredText(this.font, this.title, cx, titleY, 0xFFFFFF);
        extractor.centeredText(this.font, Component.translatable("autovault.gui.general"), leftCenter, headerY, 0xAAAAAA);
        extractor.centeredText(this.font, Component.translatable("autovault.gui.presets"), midCenter, headerY, 0xAAAAAA);
        extractor.centeredText(this.font, Component.translatable("autovault.gui.custom_list"), rightCenter, headerY, 0xAAAAAA);

        if (extraCustomCount > 0) {
            extractor.centeredText(this.font,
                    Component.translatable("autovault.gui.more_items", String.valueOf(extraCustomCount)),
                    rightCenter, footerY - 15, 0x888888);
        }

        Component line = statusLine;
        if (line == null) {
            line = Component.translatable("autovault.gui.active_filter", filterSummary());
        }
        extractor.centeredText(this.font, line, cx, this.height - 18, 0xAAAAAA);
    }

    /** Короткая сводка фильтра: длинный список больше не растягивается за края экрана. */
    private String filterSummary() {
        Config config = Config.get();
        if (config.filter.isEmpty()) {
            return Component.translatable("autovault.gui.filter_empty").getString();
        }
        StringBuilder builder = new StringBuilder();
        int shown = 0;
        for (String id : config.filter) {
            if (shown == 4) {
                builder.append(", ...");
                break;
            }
            if (shown > 0) {
                builder.append(", ");
            }
            String name = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
            builder.append(name);
            shown++;
        }
        return builder.toString();
    }
}
