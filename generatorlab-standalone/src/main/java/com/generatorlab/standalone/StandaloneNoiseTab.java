package com.generatorlab.standalone;

import com.generatorlab.core.bundle.GeneratorPackageSelection;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.network.chat.Component;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** Vanilla Fabric create-world page: pick which installed GeneratorLab generator makes the overworld. */
public class StandaloneNoiseTab extends GridLayoutTab {
    private static final String CONFIG = "generatorlab.properties";

    public StandaloneNoiseTab() {
        super(Component.literal("噪声"));
        Font font = Minecraft.getInstance().font;
        GridLayout.RowHelper h = this.layout.columnSpacing(8).rowSpacing(4).createRowHelper(4);
        Path packages = StandaloneGeneratorRuntime.libraryRoot().resolve("packages");
        List<String> values = new ArrayList<>();
        Map<String, String> labels = new HashMap<>();
        values.add("");
        labels.put("", "自动（唯一包）");
        try {
            for (Path directory : GeneratorPackageSelection.discover(packages)) {
                String id = directory.getParent().getFileName().toString();
                String hash = directory.getFileName().toString();
                String value = id + "@" + hash;
                values.add(value);
                labels.put(value, id + " @ " + hash.substring(0, Math.min(8, hash.length())));
            }
        } catch (IOException ignored) {
            // The world loader reports an unreadable library; keep the page usable.
        }
        String initial = readSelection();
        if (initial.isEmpty() && values.size() == 2) initial = values.get(1);
        if (!labels.containsKey(initial)) {
            labels.put(initial, initial + " (missing)");
            values.add(initial);
        }
        CycleButton<String> noise = CycleButton.builder(
                        value -> Component.literal(labels.getOrDefault(value, value)), initial)
                .withValues(values.toArray(String[]::new))
                .create(0, 0, 260, 20, Component.empty(),
                        (btn, value) -> writeSelection(value));
        h.addChild(noise, 4);
        h.addChild(new StringWidget(Component.literal("只影响新世界 · config/generatorlab.properties"), font), 4);
        if (values.size() <= 2 && labels.keySet().stream().allMatch(key -> key.isEmpty() || key.endsWith("(missing)"))) {
            h.addChild(new StringWidget(Component.literal("未发现 generatorlab/packages 生成器包。"), font), 4);
        }
    }

    private static String readSelection() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(CONFIG);
        if (!Files.isRegularFile(file)) return "";
        Properties properties = new Properties();
        try (var in = Files.newInputStream(file)) {
            properties.load(in);
            return properties.getProperty("generator", "").trim();
        } catch (IOException ignored) {
            return "";
        }
    }

    private static void writeSelection(String value) {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(CONFIG);
        Properties properties = new Properties();
        try {
            if (Files.isRegularFile(file)) {
                try (var in = Files.newInputStream(file)) { properties.load(in); }
            }
            if (value.isEmpty()) properties.remove("generator"); else properties.setProperty("generator", value);
            properties.remove("terrain");
            Files.createDirectories(file.getParent());
            try (var out = Files.newBufferedWriter(file)) {
                properties.store(out, "GeneratorLab Runtime create-world selection");
            }
        } catch (IOException error) {
            System.err.println("[GeneratorLab] cannot save " + file + ": " + error);
        }
    }
}
