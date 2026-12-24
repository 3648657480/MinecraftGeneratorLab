package com.farlands.g1.client;

import com.farlands.g1.worldgen.generatorlab.GeneratorLibrary;
import com.generatorlab.core.terrain.TerrainPack;
import com.generatorlab.core.terrain.TerrainLibrary;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;

/** Real scrollable list picker: built-in noises, GeneratorLab lab providers and Terrain packs. */
public class NoiseSelectScreen extends Screen {
    private static final List<String[]> BUILTIN = List.of(
            new String[]{"pre118", "pre118 · 1.12.2 主世界"},
            new String[]{"post118", "post118 · 26.2 噪声"},
            new String[]{"mc263", "mc263 · 26.3 默认"},
            new String[]{"mc263_debug", "mc263_debug · 26.3 调试"},
            new String[]{"cwg", "cwg · CubicWorldGen"});
    private final Screen parent;
    private final List<Option> options;
    private NoiseList list;

    private record Option(String value, String label) {
    }

    public NoiseSelectScreen(Screen parent) {
        super(Component.literal("选择主世界噪声"));
        this.parent = parent;
        this.options = new ArrayList<>();
        for (String[] builtin : BUILTIN) options.add(new Option(builtin[0], builtin[1]));
        for (GeneratorLibrary.ProviderOption provider : GeneratorLibrary.providerOptions()) {
            options.add(new Option(provider.value(), "[生成器] " + provider.label()));
        }
        try {
            for (TerrainPack pack : TerrainLibrary.list(GeneratorLibrary.root())) {
                options.add(new Option("terrain:" + pack.id() + "@" + pack.hash(),
                        "[地形] " + pack.name() + " @ " + pack.hash().substring(0, 8)));
            }
        } catch (RuntimeException error) {
            System.err.println("[GeneratorLab] cannot list terrain packs for selector: " + error);
        }
    }

    @Override
    protected void init() {
        int buttonWidth = Math.min(390, width - 40);
        addRenderableWidget(new StringWidget((width - buttonWidth) / 2, 8, buttonWidth, 20,
                Component.literal("选择生成主世界的噪声"), font));
        list = new NoiseList(Minecraft.getInstance(), width, Math.max(22, height - 30 - 36), 30, 22);
        for (Option option : options) list.addOption(option);
        addRenderableWidget(list);
        addRenderableWidget(Button.builder(Component.literal("返回"), button -> onClose())
                .bounds(width / 2 - 50, height - 26, 100, 20).build());
    }

    private void choose(String value) {
        WorldDraft.selectNoise(value);
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    private final class NoiseList extends ObjectSelectionList<NoiseEntry> {
        private NoiseList(Minecraft minecraft, int width, int height, int y, int itemHeight) {
            super(minecraft, width, height, y, itemHeight);
        }

        private void addOption(Option option) {
            addEntry(new NoiseEntry(option));
        }

        @Override
        public int getRowWidth() {
            return Math.min(390, width - 40);
        }

    }

    private final class NoiseEntry extends ObjectSelectionList.Entry<NoiseEntry> {
        private final Option option;

        private NoiseEntry(Option option) {
            this.option = option;
        }

        @Override
        public Component getNarration() {
            return Component.literal(option.label());
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                boolean isHovered, float partialTick) {
            // The two ints are mouse coordinates; list entries draw at their own row position.
            graphics.text(NoiseSelectScreen.this.font, option.label(), getX() + 8,
                    getY() + (getHeight() - 8) / 2, isHovered ? 0xFFFFFFA0 : 0xFFFFFFFF);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            choose(option.value());
            return true;
        }
    }
}
