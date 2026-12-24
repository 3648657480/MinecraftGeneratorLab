package com.farlands.g1.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.network.chat.Component;

/** Dedicated create-world page for optional Terrain runtime switch overrides. */
public class FarLandsTerrainTab extends GridLayoutTab {
    private static final String[] KEYS = {"features", "structures", "mobs"};

    public FarLandsTerrainTab() {
        super(FarLandsI18n.t("Terrain 地形", "Terrain"));
        Font font = Minecraft.getInstance().font;
        GridLayout.RowHelper h = this.layout.columnSpacing(8).rowSpacing(6).createRowHelper(4);
        h.addChild(new StringWidget(FarLandsI18n.t(
                "仅对启用了自定义地形的世界生效。默认跟随地形包 manifest；开/关只覆盖这个新世界。",
                "Only for worlds using a custom Terrain pack. Default follows the pack manifest; on/off overrides this new world."), font), 4);
        for (String key : KEYS) {
            String titleCn = switch (key) {
                case "features" -> "原版地物 (features)";
                case "structures" -> "原版结构 (structures)";
                default -> "初始生物 (mobs)";
            };
            String titleEn = switch (key) {
                case "features" -> "Biome features";
                case "structures" -> "Structures";
                default -> "Initial mobs";
            };
            Boolean current = WorldDraft.terrainSwitch(key);
            String initial = current == null ? "default" : current ? "on" : "off";
            CycleButton<String> button = CycleButton.builder(FarLandsTerrainTab::label, initial)
                    .withValues("default", "on", "off")
                    .create(0, 0, 116, 20, FarLandsI18n.t(titleCn, titleEn),
                            (btn, value) -> WorldDraft.setTerrainSwitch(key,
                                    value.equals("default") ? null : value.equals("on")));
            h.addChild(new StringWidget(FarLandsI18n.t(titleCn, titleEn), font), 1);
            h.addChild(button, 1);
        }
        h.addChild(new StringWidget(FarLandsI18n.t(
                "运行时覆盖保存在世界目录的 generatorlab-export/terrain/runtime-switches.properties，不改变地形包 hash。",
                "Overrides are saved in the world's generatorlab-export/terrain/runtime-switches.properties without changing the terrain hash."), font), 4);
    }

    private static Component label(String value) {
        return switch (value) {
            case "on" -> FarLandsI18n.t("开", "On");
            case "off" -> FarLandsI18n.t("关", "Off");
            default -> FarLandsI18n.t("默认（跟随包）", "Default (pack)");
        };
    }
}
