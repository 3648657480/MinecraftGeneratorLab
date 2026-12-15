package com.farlands.g1.client;

import com.farlands.g1.client.config.FarLandsGlobalConfig;
import com.farlands.g1.client.config.FarLandsOption;
import com.farlands.g1.client.config.FarLandsPresets;
import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.FarConfig.PerformanceOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Global settings screen (ported from G2's UI, adapted to G1.1's keys).
 *
 * <p>Only options G1.1 actually implements are listed. Every row is 34 px tall:
 * single-line widgets for BOOL/ENUM, label-above-box for TEXT so no text is ever
 * clipped. Tooltips carry the raw config key plus a one-line description.</p>
 *
 * <p>The screen edits the global template ({@code config/farlands-g1.properties})
 * that seeds new worlds; per-world overrides stay in {@code farlands.properties}.</p>
 */
public class FarLandsSettingsScreen extends Screen {

    private static final String[][] CATEGORIES = {
        {"\u5e38\u89c4", "General"},
        {"\u8c03\u8bd5\u5c4f\u5e55", "Debug screen"},
        {"性能", "Performance"},
    };

    private static final java.util.List<FarLandsOption> OPTIONS = java.util.List.of(
        new FarLandsOption("f3_lang", "F3 \u8bed\u8a00", "F3 language",
            "auto \u8ddf\u968f\u6e38\u620f / zh \u4e2d\u6587 / en English",
            "auto follows the game / zh Chinese / en English",
            FarLandsOption.Type.ENUM, FarLandsOption.Scope.GLOBAL, "auto", "auto", "zh", "en"),
        new FarLandsOption("f3_group_environment", "\u663e\u793a\u73af\u5883\u7ec4", "Show environment group",
            "\u5728 F3 \u663e\u793a\u96e8/\u96f7\u884c\uff08\u9ed8\u8ba4\u5173\uff09",
            "Show rain/thunder in F3 (default off)",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "false"),
        new FarLandsOption("f3_group_options", "\u663e\u793a\u8fdc\u57df\u9009\u9879\u7ec4", "Show options group",
            "\u5728 F3 \u663e\u793a\u8fdc\u57df\u5f00\u5173\u72b6\u6001\uff08\u9ed8\u8ba4\u5173\uff09",
            "Show the FarLands option states in F3 (default off)",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "false"),
        new FarLandsOption("f3_generator", "\u751f\u6210\u5668\u680f", "Generator group",
            "\u5728 F3 \u663e\u793a\u751f\u6210\u5668\u7c7b\u578b\u3001\u79cd\u5b50\u3001\u9ad8\u5ea6\u8303\u56f4",
            "Show generator type, seed and Y range in F3",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("f3_sidecar", "\u4fa7\u8f66\u72b6\u6001", "Sidecar status",
            "\u5728 F3 \u663e\u793a\u5f53\u524d\u533a\u5757\u662f\u5426\u5df2\u6709\u4fa7\u8f66\u6570\u636e",
            "Show whether the current chunk has sidecar data",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("f3_bookmarks", "\u8fdc\u57df\u4e66\u7b7e", "Far bookmarks",
            "\u8bb0\u5f55\u6700\u8fd1 5 \u4e2a\u8fdc\u57df\u5750\u6807\u5e76\u5728 F3 \u663e\u793a",
            "Record the last 5 far coordinates and show them in F3",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("f3_copy", "F3+C \u590d\u5236", "F3+C copy",
            "F3+C \u590d\u5236 /\u200btp \u547d\u4ee4\u4e0e\u8eab\u4efd\u952e",
            "F3+C copies a /tp command plus identity keys",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("f3_hw_info", "CPU/GPU/\u5206\u8fa8\u7387", "CPU/GPU/Resolution",
            "System \u680f\u663e\u793a CPU / GPU / \u5206\u8fa8\u7387\uff08\u5426\u5219\u663e\u793a Java / OS\uff09",
            "Show CPU / GPU / resolution in System (otherwise Java / OS)",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("f3_split_xyz", "XYZ \u5206\u884c", "Split XYZ",
            "\u5c06 X / Y / Z \u548c Exact \u5404\u81ea\u5360\u4e00\u884c\uff0c\u907f\u514d\u88ab\u622a\u65ad",
            "Put X/Y/Z and exact values on their own lines",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("f3_scale", "F3 \u7f29\u653e", "F3 scale",
            "26.4 \u98ce\u683c\u8c03\u8bd5\u5c4f\u7684\u5168\u5c40\u7f29\u653e\uff080.5-1.0\uff09",
            "Global scale of the 26.4-style screen (0.5-1.0)",
            FarLandsOption.Type.TEXT, FarLandsOption.Scope.GLOBAL, "0.8"),
        new FarLandsOption("f3_farlands", "F3 FarLands \u5206\u7ec4", "F3 FarLands group",
                        "\u5728 F3 \u5de6\u680f\u663e\u793a FarLands \u5206\u7ec4",
                        "Show the FarLands group in F3",
                        FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
                    new FarLandsOption("f3_exact_coords", "\u7cbe\u786e\u5750\u6807", "Exact coordinates",
            "\u5728 F3 \u663e\u793a BigDecimal \u7cbe\u786e\u5750\u6807\u4e0e double \u7cbe\u5ea6",
            "Show exact decimal coordinates and double precision in F3",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("far_block_forward", "\u8fdc\u57df\u65b9\u5757\u66f4\u65b0\u76f4\u53d1", "Far block forwarding",
            "\u8fdc\u5750\u6807\u65b9\u5757\u66f4\u65b0\u76f4\u63a5\u53d1\u7ed9\u9644\u8fd1\u73a9\u5bb6",
            "Send far block updates directly to nearby players",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("far_attack_fallback", "\u8fdc\u57df\u653b\u51fb\u56de\u9000", "Far attack fallback",
            "\u8fdc\u5750\u6807\u5b9e\u4f53\u62fe\u53d6\u5931\u6548\u65f6\u81ea\u5efa\u5c04\u7ebf\u653b\u51fb",
            "Client-side entity attack fallback at far coordinates",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("far_item_pickup", "\u8fdc\u57df\u62fe\u53d6\u56de\u9000", "Far pickup fallback",
            "\u8fdc\u5750\u6807 AABB \u5b9e\u4f53\u67e5\u8be2\u5931\u6548\u65f6\u76f4\u63a5\u626b\u63cf\u73a9\u5bb6",
            "Direct player scan fallback for far item pickup",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("far_border_fix", "\u8fdc\u57df\u8fb9\u754c\u4fee\u6b63", "Far border fix",
            "\u8fdc\u5750\u6807\u89c6\u4e3a\u4e16\u754c\u8fb9\u754c\u5185\uff08\u5173\u6389\u53ef\u590d\u73b0\u7269\u54c1\u6296\u52a8\uff09",
            "Treat far positions as inside the world border",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("debug", "\u8c03\u8bd5\u7ea7\u522b", "Debug level",
            "\u65e5\u5fd7\u7ea7\u522b 0-3\uff1b3 = \u9010 sample \u65e5\u5fd7\uff08\u786c\u9876 2000 \u884c\uff09",
            "Log level 0-3; 3 = per-sample log (2000-line cap)",
            FarLandsOption.Type.ENUM, FarLandsOption.Scope.GLOBAL, "0", "0", "1", "2", "3")
    );

    private static final int PERFORMANCE_CATEGORY = 2;
    private static final List<FarLandsOption> PERFORMANCE_OPTIONS = List.of(
        performance(PerformanceOption.WORLDGEN_PARALLEL, "世界生成并行", "Parallel world generation",
            "允许多个生成批次并行运行。", "Allow multiple generation batches to run in parallel."),
        performance(PerformanceOption.WORLDGEN_THREADS, "世界生成线程数", "World generation threads",
            "并行生成使用的线程数，0 为自动（逻辑核数的一半，至少 2），也可填 1–64。",
            "Parallel generation worker count. Use 0 for auto (half the logical cores, minimum 2) or 1–64."),
        performance(PerformanceOption.WORLDGEN_MAX_TASKS, "每 tick 区块生成任务上限", "Chunk generation tasks per tick",
            "限制每次队列处理的生成任务数，至少 1。", "Limit generation tasks per queue drain, minimum 1."),
        performance(PerformanceOption.LOAD_COLUMNS, "预取预算（列）", "Prefetch budget (columns)",
            "限制单人区块预取每 tick 的列数，0 关闭预取。",
            "Cap singleplayer prefetch columns per tick. Use 0 to disable prefetch."),
        performance(PerformanceOption.LOAD_BUDGET_MS, "预取预算（毫秒）", "Prefetch budget (ms)",
            "限制单人区块预取每 tick 的毫秒数，0 关闭预取。",
            "Cap singleplayer prefetch time per tick in milliseconds. Use 0 to disable prefetch."),
        performance(PerformanceOption.SECTION_PRECOMPILE, "客户端网格预编译", "Client mesh precompile",
            "提前编译视野附近区段的网格。", "Compile section meshes near the view ahead of time."),
        performance(PerformanceOption.TEN_STACK, "ten-stack · 实验性，未验收",
            "ten-stack · Experimental, unverified",
            "启用六项组合优化，兼容旧标记文件。",
            "Enable six trial optimizations. The legacy marker can also enable them.")
    );

    private static FarLandsOption performance(PerformanceOption option, String cn, String en,
            String descCn, String descEn) {
        return new FarLandsOption(option.key(), cn, en, descCn, descEn,
            option.isBoolean() ? FarLandsOption.Type.BOOL : FarLandsOption.Type.TEXT,
            FarLandsOption.Scope.GLOBAL, option.defaultValue());
    }

    private static final String[] PRESETS = {"P1", "P2", "P3", "P4", "P5", "P6", "P7"};
    private static final int ROW_HEIGHT = 46;

    private final Screen parent;
    private final FarLandsGlobalConfig draft = FarLandsGlobalConfig.get();
    private Component saveError = Component.empty();
    private int category;
    private int page;
    private CycleButton<String> presetCycle;
    private final Map<String, Checkbox> checks = new HashMap<>();
    private final Map<String, CycleButton<String>> cycles = new HashMap<>();
    private final Map<String, EditBox> edits = new HashMap<>();

    public FarLandsSettingsScreen(Screen parent) {
        super(FarLandsI18n.t("\u5168\u5c40\u8bbe\u7f6e", "Global Settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        checks.clear();
        cycles.clear();
        edits.clear();

        for (int i = 0; i < CATEGORIES.length; i++) {
            final int index = i;
            Button button = Button.builder(FarLandsI18n.t(CATEGORIES[i][0], CATEGORIES[i][1]), b -> {
                collectEdits();
                this.category = index;
                this.page = 0;
                this.rebuildWidgets();
            }).bounds(10, 50 + i * 24, 92, 20).build();
            addRenderableWidget(button);
        }

        boolean performance = category == PERFORMANCE_CATEGORY;
        presetCycle = null;
        if (performance) {
            addPerformancePreset(118, "保守", "Conservative", false, 2, 1000, 48, 6, false);
            addPerformancePreset(204, "默认", "Default", false, 0, 2000, 96, 12, true);
            addPerformancePreset(290, "激进", "Aggressive", true, 0, 4000, 128, 16, true);
        } else {
            presetCycle = CycleButton.builder(s -> Component.literal(s), draft.preset)
                .withValues(java.util.List.of(PRESETS))
                .create(118, 22, 96, 20, FarLandsI18n.t("\u9884\u8bbe", "Preset"));
            presetCycle.setTooltip(Tooltip.create(Component.literal(FarLandsPresets.describe(draft.preset))));
            addRenderableWidget(presetCycle);
            addRenderableWidget(Button.builder(FarLandsI18n.t("\u5e94\u7528", "Apply"), b -> {
                collectEdits();
                int applied = FarLandsPresets.apply(draft.preset, draft);
                this.rebuildWidgets();
                System.out.println("[FarLands-G1] preset " + presetCycle.getValue()
                    + " applied (" + applied + " value(s); press Save to persist)");
            }).bounds(218, 22, 56, 20).build());

            StringWidget source = new StringWidget(FarLandsI18n.t(
                "\u6765\u6e90\uff1a\u5168\u5c40\u6a21\u677f config/farlands-g1.properties\uff08\u65b0\u4e16\u754c\u7ee7\u627f\uff09",
                "Source: global template config/farlands-g1.properties (new worlds)"), font);
            source.setX(284);
            source.setY(26);
            addRenderableWidget(source);

        }

        java.util.List<FarLandsOption> rows = optionsFor(category);
        System.out.println("[FarLands-G1] settings init: category=" + category
            + " rows=" + rows.size() + " height=" + height
            + " options=" + OPTIONS.size()
            + " keys=" + OPTIONS.stream().map(o -> o.key() + ":" + family(o.key())).toList());
        System.out.flush();
        int rowHeight = performance ? 34 : ROW_HEIGHT;
        int rowsPerPage = Math.max(1, (height - 64 - 52) / rowHeight);
        int pages = Math.max(1, (rows.size() + rowsPerPage - 1) / rowsPerPage);
        if (page >= pages) {
            page = pages - 1;
        }
        int from = page * rowsPerPage;
        int to = Math.min(rows.size(), from + rowsPerPage);

        int x = 118;
        int y = 52;
        int width = Math.min(260, this.width - x - 16);
        for (int i = from; i < to; i++) {
            FarLandsOption option = rows.get(i);
            Component label = labelFor(option);
            boolean experimental = option.key().equals(PerformanceOption.TEN_STACK.key());
            String description = FarLandsI18n.t(option.descCn(), option.descEn()).getString();
            var tooltipText = Component.literal(option.key() + "\n" + description);
            if (performance) {
                tooltipText.append(FarLandsI18n.t("\n保存后需重启游戏。", "\nRestart the game after saving."));
            }
            if (experimental) {
                label = label.copy().withStyle(ChatFormatting.RED);
                tooltipText.append(FarLandsI18n.t("\n实验性，未验收", "\nExperimental, unverified")
                    .copy().withStyle(ChatFormatting.RED));
            }
            Tooltip tooltip = Tooltip.create(tooltipText);
            switch (option.type()) {
                case BOOL -> {
                    Checkbox box = Checkbox.builder(label, font)
                        .pos(x, y + 7)
                        .selected(draft.getBool(option.key(), Boolean.parseBoolean(option.def())))
                        .tooltip(tooltip)
                        .build();
                    checks.put(option.key(), box);
                    addRenderableWidget(box);
                }
                case ENUM -> {
                    CycleButton<String> cycle = CycleButton.builder(s -> Component.literal(s),
                            draft.get(option.key(), option.def()))
                        .withValues(java.util.List.of(option.choices()))
                        .create(x, y + 7, width, 20, label);
                    cycle.setTooltip(tooltip);
                    cycles.put(option.key(), cycle);
                    addRenderableWidget(cycle);
                }
                case TEXT -> {
                    StringWidget rowLabel = new StringWidget(label, font);
                    rowLabel.setX(x);
                    rowLabel.setY(y);
                    addRenderableWidget(rowLabel);
                    EditBox box = new EditBox(font, performance ? Math.min(width, 104) : width, 18, label);
                    box.setValue(draft.get(option.key(), option.def()));
                    box.setTooltip(tooltip);
                    box.setX(x);
                    box.setY(y + 14);
                    edits.put(option.key(), box);
                    addRenderableWidget(box);
                }
            }
            if (!performance) {
                StringWidget descWidget = new StringWidget(
                    Component.literal(description).withStyle(ChatFormatting.GRAY), font);
                descWidget.setX(x + 6);
                descWidget.setY(option.type() == FarLandsOption.Type.TEXT ? y + 34 : y + 26);
                addRenderableWidget(descWidget);
            }
            y += rowHeight;
        }

        if (pages > 1) {
            final int current = page;
            Button prev = Button.builder(Component.literal("<"), b -> {
                collectEdits();
                this.page = Math.max(0, current - 1);
                this.rebuildWidgets();
            }).bounds(118, height - 56, 24, 20).build();
            Button next = Button.builder(Component.literal(">"), b -> {
                collectEdits();
                this.page = Math.min(pages - 1, current + 1);
                this.rebuildWidgets();
            }).bounds(146, height - 56, 24, 20).build();
            addRenderableWidget(prev);
            addRenderableWidget(next);
            StringWidget pageInfo = new StringWidget(Component.literal((page + 1) + "/" + pages), font);
            pageInfo.setX(176);
            pageInfo.setY(height - 50);
            addRenderableWidget(pageInfo);
        }

        addRenderableWidget(Button.builder(FarLandsI18n.t("\u4fdd\u5b58", "Save"), b -> saveAll())
            .bounds(this.width / 2 - 105, height - 30, 100, 20).build());
        addRenderableWidget(Button.builder(FarLandsI18n.t("\u5b8c\u6210", "Done"), b -> onClose())
            .bounds(this.width / 2 + 5, height - 30, 100, 20).build());
    }

    @Override
    public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor graphics, int mouseX, int mouseY,
            float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.text(font, saveError, Math.max(4, (width - font.width(saveError)) / 2), height - 9,
            0xFFFF5555, false);
    }

    private void addPerformancePreset(int x, String cn, String en, boolean parallel,
            int threads, int tasks, int columns, int ms, boolean precompile) {
        addRenderableWidget(Button.builder(FarLandsI18n.t(cn, en), button -> {
            collectEdits();
            draft.set(PerformanceOption.WORLDGEN_PARALLEL.key(), Boolean.toString(parallel));
            draft.set(PerformanceOption.WORLDGEN_THREADS.key(), Integer.toString(threads));
            draft.set(PerformanceOption.WORLDGEN_MAX_TASKS.key(), Integer.toString(tasks));
            draft.set(PerformanceOption.LOAD_COLUMNS.key(), Integer.toString(columns));
            draft.set(PerformanceOption.LOAD_BUDGET_MS.key(), Integer.toString(ms));
            draft.set(PerformanceOption.SECTION_PRECOMPILE.key(), Boolean.toString(precompile));
            draft.set(PerformanceOption.TEN_STACK.key(), "false");
            saveError = Component.empty();
            rebuildWidgets();
        }).bounds(x, 22, 80, 20).build());
    }

    private static Component labelFor(FarLandsOption option) {
        StringBuilder suffix = new StringBuilder();
        if (option.scope() == FarLandsOption.Scope.WORLD) {
            suffix.append(FarLandsI18n.zh() ? " [\u4e16\u754c\u7ea7]" : " [world]");
        }
        boolean performanceOverride = java.util.Arrays.stream(PerformanceOption.values())
            .anyMatch(setting -> setting.key().equals(option.key()) && setting.jvmOverride() != null);
        if (performanceOverride || System.getProperty("farlands." + option.key()) != null
            || System.getProperty("farlands." + option.key().replace('.', '_')) != null) {
            suffix.append(" [-D]");
        }
        return FarLandsI18n.t(option.cn() + suffix, option.en() + suffix);
    }

    private static java.util.List<FarLandsOption> optionsFor(int category) {
        if (category == PERFORMANCE_CATEGORY) return PERFORMANCE_OPTIONS;
        java.util.List<FarLandsOption> out = new java.util.ArrayList<>();
        for (FarLandsOption option : OPTIONS) {
            if (family(option.key()) == category) {
                out.add(option);
            }
        }
        return out;
    }

    private static int family(String key) {
        return key.startsWith("f3_") ? 1 : 0;
    }

    private void collectEdits() {
        checks.forEach((key, box) -> draft.set(key, Boolean.toString(box.selected())));
        cycles.forEach((key, cycle) -> draft.set(key, cycle.getValue()));
        edits.forEach((key, box) -> draft.set(key, box.getValue()));
        if (presetCycle != null) draft.preset = presetCycle.getValue();
    }

    private void saveAll() {
        collectEdits();
        try {
            for (PerformanceOption option : PerformanceOption.values()) {
                option.validate(draft.get(option.key(), option.defaultValue()));
            }
            draft.save();
            saveError = Component.empty();
        } catch (FarConfig.ConfigException e) {
            saveError = Component.literal(e.getMessage());
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreenAndShow(parent);
        }
    }
}
