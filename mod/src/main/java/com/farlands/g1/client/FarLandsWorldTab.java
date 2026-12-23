package com.farlands.g1.client;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.Unlock;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * The single FarLands page on the create-world screen: every per-world setting
 * lives here (mode, noise, fluid ticks, sidecar auto-save). Global settings (logging,
 * test harness) are on the title-screen settings page instead.
 */
public class FarLandsWorldTab extends GridLayoutTab {

    public FarLandsWorldTab() {
        super(FarLandsI18n.t("FarLands", "FarLands"));
        Font font = Minecraft.getInstance().font;
        Properties d = WorldDraft.get();
        GridLayout.RowHelper h = this.layout.columnSpacing(8).rowSpacing(4).createRowHelper(4);
        List<AbstractWidget> inputs = new ArrayList<>();

        h.addChild(warn(font,
            "\u26a0 \u8bf7\u5148\u9605\u8bfb\u624b\u518c docs/CONFIG.md\uff1b\u8fd9\u4e9b\u662f\u4e16\u754c\u7ea7\u8bbe\u7f6e\u3002",
            "\u26a0 Read docs/CONFIG.md first; these are per-world settings."), 4);
        Checkbox ack = Checkbox.builder(
                FarLandsI18n.t("\u6211\u5df2\u9605\u8bfb\u624b\u518c\uff0c\u5e76\u7167\u624b\u518c\u586b\u5199",
                    "I have read the manual and filled per it"),
                font)
            .selected(false)
            .onValueChange((cb, val) -> inputs.forEach(w -> {
                w.active = val;
                if (w instanceof EditBox e) {
                    e.setEditable(val);
                }
            }))
            .build();
        h.addChild(ack, 4);

        CycleButton<String> farMode = CycleButton.builder(s -> Component.literal(s),
                d.getProperty("mode", "aligned"))
            .withValues("vanilla", "native", "aligned")
            .create(0, 0, 116, 20, Component.literal("mode"),
                (btn, val) -> WorldDraft.put("mode", val));
        inputs.add(farMode);
        pair(h, font, "\u6a21\u5f0f", "Mode",
            "mode\uff1avanilla / native / aligned\u3002",
            "mode: vanilla / native / aligned.",
            farMode);

        java.util.List<com.farlands.g1.worldgen.generatorlab.GeneratorLibrary.ProviderOption> providers =
                com.farlands.g1.worldgen.generatorlab.GeneratorLibrary.providerOptions();
        java.util.Map<String, String> noiseLabels = new java.util.HashMap<>();
        for (var provider : providers) {
            noiseLabels.put(provider.value(), provider.label());
        }
        java.util.List<com.generatorlab.core.terrain.TerrainPack> terrainPacks;
        try {
            terrainPacks = com.generatorlab.core.terrain.TerrainLibrary.list(
                    com.farlands.g1.worldgen.generatorlab.GeneratorLibrary.root());
        } catch (RuntimeException e) {
            terrainPacks = java.util.List.of();
        }
        java.util.Map<String, String> terrainLabels = new java.util.HashMap<>();
        java.util.List<String> terrainValues = new java.util.ArrayList<>();
        for (var pack : terrainPacks) {
            String value = "terrain:" + pack.id() + "@" + pack.hash();
            terrainLabels.put(value, "Terrain " + pack.name() + " @ " + pack.hash().substring(0, 8));
            terrainValues.add(value);
        }
        String terrainDraft = d.getProperty("terrain", "").trim();
        String terrainInitial = terrainDraft.isEmpty() ? "off" : "terrain:" + terrainDraft;
        java.util.List<String> noiseValues = new java.util.ArrayList<>(
                java.util.List.of("pre118", "post118", "mc263", "mc263_debug", "cwg"));
        noiseValues.addAll(providers.stream()
                .map(com.farlands.g1.worldgen.generatorlab.GeneratorLibrary.ProviderOption::value).toList());
        if (!terrainDraft.isEmpty() && !terrainLabels.containsKey(terrainInitial)) {
            terrainLabels.put(terrainInitial, terrainInitial + " (missing)");
            terrainValues.add(terrainInitial);
        }
        java.util.List<String> terrainOptions = new java.util.ArrayList<>();
        terrainOptions.add("off");
        terrainOptions.addAll(terrainValues);
        CycleButton<String>[] noiseRef = new CycleButton[1];
        CycleButton<String>[] terrainRef = new CycleButton[1];
        CycleButton<String> noise = CycleButton.builder(
                value -> Component.literal(noiseLabels.getOrDefault(value, value)),
                d.getProperty(FarConfig.NOISE, FarConfig.DEFAULT_NOISE))
            .withValues(noiseValues.toArray(String[]::new))
            .create(0, 0, 116, 20, FarLandsI18n.t("噪声", "Noise"),
                (btn, val) -> {
                    WorldDraft.selectNoise(val);
                    if (!val.equals("mc263") && terrainRef[0] != null) terrainRef[0].setValue("off");
                });
        noiseRef[0] = noise;
        inputs.add(noise);
        pair(h, font, "噪声", "Noise",
            "pre118 使用 1.12.2 的主世界基础地形与表层。post118 使用 26.2 折叠和采样。mc263_debug 需要 JVM 参数 "
                + "-DMC_DEBUG_ENABLED=true -DMC_DEBUG_ENABLE_FARLANDS=true。",
            "pre118 uses 1.12.2 overworld terrain and surfaces. post118 uses 26.2 folding and sampling. cwg uses CubicWorldGen overworld density. mc263_debug requires JVM arguments "
                + "-DMC_DEBUG_ENABLED=true -DMC_DEBUG_ENABLE_FARLANDS=true.",
            noise);

        CycleButton<String> terrain = CycleButton.builder(
                value -> value.equals("off")
                        ? FarLandsI18n.t("原版地形（关）", "Vanilla terrain (off)")
                        : Component.literal(terrainLabels.getOrDefault(value, value)),
                terrainInitial)
            .withValues(terrainOptions.toArray(String[]::new))
            .create(0, 0, 116, 20, FarLandsI18n.t("自定义地形", "Terrain"),
                (btn, val) -> {
                    WorldDraft.selectTerrain(val);
                    if (val.startsWith("terrain:") && noiseRef[0] != null) noiseRef[0].setValue("mc263");
                });
        terrainRef[0] = terrain;
        inputs.add(terrain);
        pair(h, font, "自定义地形", "Terrain",
            "选择 GeneratorLab Terrain pack 替换主世界；off 为原版地形。",
            "Select a GeneratorLab Terrain pack to replace the overworld; off returns to vanilla terrain.",
            terrain);

        pair(h, font, "\u6d41\u4f53 tick \u9650\u5236", "Fluid ticks",
            "fluid_tick_limit\uff1a\u6bcf tick \u6d41\u4f53 tick \u4e0a\u9650\uff080 = \u4e0d\u9650\uff09\u3002",
            "fluid_tick_limit: max fluid ticks per game tick (0 = unlimited).",
            text(font, d, "fluid_tick_limit", Unlock.enabled() ? "0" : "2000", inputs));

        Checkbox wideSave = Checkbox.builder(
                FarLandsI18n.t("\u8fdc\u533a\u5757\u4fa7\u8f66\u81ea\u52a8\u4fdd\u5b58", "Auto-save far chunk sidecars"),
                font)
            .selected(Boolean.parseBoolean(d.getProperty("wide_chunk_save", "false")))
            .onValueChange((cb, val) -> WorldDraft.put("wide_chunk_save", Boolean.toString(val)))
            .tooltip(Tooltip.create(FarLandsI18n.t(
                "wide_chunk_save\uff1a\u5143\u6570\u636e\u8fbe\u5230 FULL \u65f6\u5199\u5165\u4fa7\u8f66\u6587\u4ef6\u3002",
                "wide_chunk_save: write the sidecar once a chunk reaches FULL.")))
            .build();
        inputs.add(wideSave);
        Checkbox exactTerrain = toggle(font, d, inputs, FarConfig.EXACT_TERRAIN,
                "精确地形噪声", "Exact terrain noise");
        exactTerrain.setTooltip(Tooltip.create(FarLandsI18n.t(
                "适用于 pre118、cwg 和现代噪声。缩放后坐标绝对值超过 2^36 时启用高精度采样。",
                "For pre118, cwg and modern noise. Use exact sampling when the magnitude of a scaled coordinate exceeds 2^36.")));
        h.addChild(exactTerrain, 2);
        h.addChild(wideSave, 4);

        Properties defaults = FarConfig.worldDefaults();
        fluid(h, font, d, defaults, inputs, FarConfig.REPLACE_DEFAULT_FLUID,
                FarConfig.DEFAULT_FLUID_BLOCK, "替换海平面水", "Replace sea-level water");
        fluid(h, font, d, defaults, inputs, FarConfig.REPLACE_UNDERGROUND_LAVA,
                FarConfig.UNDERGROUND_LAVA_BLOCK, "替换地底熔岩", "Replace underground lava");
        h.addChild(toggle(font, d, inputs, FarConfig.DISABLED_STRUCTURE_SPAWN,
                "禁用结构生成", "Disable structure generation"), 2);
        h.addChild(toggle(font, d, inputs, FarConfig.DISABLED_ENTITY_SPAWN,
                "禁用自然生物生成", "Disable natural mob spawning"), 2);

        for (AbstractWidget w : inputs) {
            w.active = false;
            if (w instanceof EditBox e) {
                e.setEditable(false);
            }
        }
    }

    private static void fluid(GridLayout.RowHelper h, Font font, Properties draft, Properties defaults,
            List<AbstractWidget> inputs, String toggleKey, String blockKey, String cn, String en) {
        h.addChild(toggle(font, draft, inputs, toggleKey, cn, en), 2);
        EditBox box = new EditBox(font, 125, 20, FarLandsI18n.t(cn + "的方块 ID", en + " block ID"));
        box.setMaxLength(256);
        box.setValue(draft.getProperty(blockKey, defaults.getProperty(blockKey)));
        box.setResponder(value -> {
            WorldDraft.put(blockKey, value.trim());
            validateBlockInput(box, value);
        });
        validateBlockInput(box, box.getValue());
        inputs.add(box);
        h.addChild(box, 2);
    }

    private static void validateBlockInput(EditBox box, String value) {
        boolean valid = FarConfig.validBlockId(value);
        box.setTextColor(valid ? 0xFFFFFFFF : 0xFFFF5555);
        box.setTooltip(Tooltip.create(valid
                ? FarLandsI18n.t("替换方块 ID", "Replacement block ID")
                : FarLandsI18n.t("请输入已注册的方块 ID", "Enter a registered block ID")));
    }

    private static Checkbox toggle(Font font, Properties draft, List<AbstractWidget> inputs,
            String key, String cn, String en) {
        Checkbox checkbox = Checkbox.builder(FarLandsI18n.t(cn, en), font)
                .selected(Boolean.parseBoolean(draft.getProperty(key, "false")))
                .onValueChange((button, selected) -> WorldDraft.put(key, Boolean.toString(selected)))
                .build();
        inputs.add(checkbox);
        return checkbox;
    }

    private static void pair(GridLayout.RowHelper h, Font font, String lcn, String len,
            String tcn, String ten, AbstractWidget field) {
        h.addChild(new StringWidget(FarLandsI18n.t(lcn, len), font), 1);
        field.setTooltip(Tooltip.create(FarLandsI18n.t(tcn, ten)));
        h.addChild(field, 1);
    }

    private static StringWidget warn(Font font, String cn, String en) {
        return new StringWidget(FarLandsI18n.t(cn, en).withStyle(ChatFormatting.RED), font);
    }

    private static EditBox text(Font font, Properties d, String key, String hint,
            List<AbstractWidget> inputs) {
        EditBox box = new EditBox(font, 110, 20, Component.literal(key));
        box.setValue(d.getProperty(key, ""));
        box.setHint(Component.literal(hint));
        box.setResponder(v -> WorldDraft.put(key, v.trim()));
        inputs.add(box);
        return box;
    }
}
