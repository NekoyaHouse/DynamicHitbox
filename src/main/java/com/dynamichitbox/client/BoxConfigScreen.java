package com.dynamichitbox.client;

import com.dynamichitbox.config.BoxConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.List;

/** 配置屏：布尔开关 + 整数步进，改动即存即生效 */
public class BoxConfigScreen extends Screen {
    private static final int ROW_W = 320, CTRL_W = 60;   // 行宽 / 控件宽

    private final Screen last;
    private final List<Row> rows = new ArrayList<>();

    private record Row(String label, int x, int y) {
    }

    public BoxConfigScreen(Screen last) {
        super(Component.literal("DynamicHitbox 配置"));
        this.last = last;
    }

    /** 修改并立即保存（set → clearCache → save，避免读到缓存旧值） */
    static <T> void apply(ForgeConfigSpec.ConfigValue<T> v, T x) {
        v.set(x);
        v.clearCache();
        v.save();
    }

    @Override
    protected void init() {
        int x0 = this.width / 2 - ROW_W / 2, y = 42;
        rows.clear();
        rows.add(new Row("总开关 enable", x0, y));
        rows.add(new Row("头部碰撞箱 enableHead", x0, y += 34));
        rows.add(new Row("同步频率 syncIntervalTicks", x0, y += 34));
        rows.add(new Row("调试渲染双盒 debugRenderHitbox", x0, y += 34));
        rows.add(new Row("CheatAPI 开关 cheatApi", x0, y += 34));

        booleanRow(0, BoxConfig.ENABLE);
        booleanRow(1, BoxConfig.ENABLE_HEAD);
        numRow(2, BoxConfig.SYNC_INTERVAL, 1, 100);
        booleanRow(3, BoxConfig.DEBUG_RENDER);
        booleanRow(4, BoxConfig.CHEAT);

        addRenderableWidget(Button.builder(Component.literal("返回"), b -> Minecraft.getInstance().setScreen(last))
                .bounds(this.width / 2 - 50, this.height - 30, 100, 20).build());
    }

    private void booleanRow(int i, ForgeConfigSpec.BooleanValue v) {
        Row r = rows.get(i);
        Button bt = Button.builder(Component.literal(""), b -> {
            apply(v, !v.get());
            rebuildWidgets();
        }).bounds(r.x + ROW_W - CTRL_W, r.y, CTRL_W, 20).build();
        bt.setMessage(Component.literal(v.get() ? "开" : "关"));
        addRenderableWidget(bt);
    }

    private void numRow(int i, ForgeConfigSpec.IntValue v, int min, int max) {
        Row r = rows.get(i);
        int x = r.x + ROW_W - CTRL_W;
        addRenderableWidget(Button.builder(Component.literal(String.valueOf(v.get())), b -> {
        }).bounds(x, r.y, CTRL_W, 20).build());
        addRenderableWidget(Button.builder(Component.literal("-"), b -> {
            apply(v, Math.max(min, v.get() - 1));
            rebuildWidgets();
        }).bounds(x - 40, r.y, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> {
            apply(v, Math.min(max, v.get() + 1));
            rebuildWidgets();
        }).bounds(x - 18, r.y, 20, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.drawCenteredString(this.font, this.title, this.width / 2, 16, 0xFFFFFF);
        for (Row r : rows) g.drawString(this.font, r.label(), r.x(), r.y() + 6, 0xE0E0E0);
        super.render(g, mx, my, pt);
    }
}
