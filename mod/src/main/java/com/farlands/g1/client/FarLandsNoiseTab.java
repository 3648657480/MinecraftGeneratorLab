package com.farlands.g1.client;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.worldgen.generatorlab.GeneratorLibrary;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** Dedicated create-world page for choosing the overworld noise/generator provider. */
public class FarLandsNoiseTab extends GridLayoutTab {
    private static final List<String> BUILTIN = List.of("pre118", "post118", "mc263", "mc263_debug", "cwg");

    public FarLandsNoiseTab() {
        super(FarLandsI18n.t("噪声 Noise", "Noise"));
        Font font = Minecraft.getInstance().font;
        Properties draft = WorldDraft.get();
        GridLayout.RowHelper h = this.layout.columnSpacing(8).rowSpacing(6).createRowHelper(4);
        h.addChild(new StringWidget(FarLandsI18n.t(
                "选择主世界噪声；已安装的生成器会出现在下拉里。",
                "Choose the overworld noise; installed generators appear in the dropdown."), font), 4);
        Map<String, String> labels = new HashMap<>();
        List<String> values = new ArrayList<>(BUILTIN);
        for (GeneratorLibrary.ProviderOption option : GeneratorLibrary.providerOptions()) {
            values.add(option.value());
            labels.put(option.value(), option.label());
        }
        String initial = draft.getProperty(FarConfig.NOISE, FarConfig.DEFAULT_NOISE);
        if (!values.contains(initial)) {
            labels.put(initial, initial + " (missing)");
            values.add(initial);
        }
        CycleButton<String> noise = CycleButton.builder(
                        value -> Component.literal(labels.getOrDefault(value, value)), initial)
                .withValues(values.toArray(String[]::new))
                .create(0, 0, 300, 20, FarLandsI18n.t("主世界噪声", "Overworld noise"),
                        (btn, value) -> WorldDraft.selectNoise(value));
        h.addChild(new StringWidget(FarLandsI18n.t("主世界噪声", "Overworld noise"), font), 1);
        h.addChild(noise, 3);
        h.addChild(new StringWidget(FarLandsI18n.t(
                "内置：pre118 / post118 / mc263 / mc263_debug / cwg",
                "Built-in: pre118 / post118 / mc263 / mc263_debug / cwg"), font), 4);
        h.addChild(new StringWidget(FarLandsI18n.t(
                "lab: 写 noise 并清空 terrain；选 Terrain 包固定 mc263。",
                "lab: writes noise and clears terrain; a Terrain pack fixes mc263."), font), 4);
    }
}
