package dev.campfire.director;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * Flat, dark widgets for the panel (in the spirit of Sodium's options screen).
 * The only version-specific parts are the draw calls in render().
 */
public final class Flat {
    public static final int BG = 0x66000000, BG_HOVER = 0x99303036, ACCENT = 0xFFFF9A3C, ACCENT_DIM = 0xCCB5651D,
            TEXT = 0xFFFFFFFF, TEXT_DIM = 0xFFA8A8B0, ON = 0xFF6CD46C, OFF = 0xFF8A8A92, TRACK = 0x80FFFFFF;

    static void fill(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int c) { g.fill(x1, y1, x2, y2, c); }

    static void text(GuiGraphicsExtractor g, String s, int x, int y, int c) { g.text(Minecraft.getInstance().font, s, x, y, c, false); }

    static int width(String s) { return Minecraft.getInstance().font.width(s); }

    /** Shortens text with an ellipsis so it fits in max pixels. */
    static String fit(String s, int max) {
        if (width(s) <= max) return s;
        while (s.length() > 1 && width(s + "…") > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    /** Base: hover background and an optional accent bar on the left. */
    abstract static class Base extends AbstractWidget {
        Base(int x, int y, int w, int h) { super(x, y, w, h, Component.empty()); }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
            fill(g, getX(), getY(), getX() + width, getY() + height, (isHovered() || isFocused()) && active ? BG_HOVER : BG);
            draw(g);
        }

        abstract void draw(GuiGraphicsExtractor g);

        /** 26.2–26.3 signature (see LegacyUi). */
        protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) { extractWidgetRenderState(g); }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) { }
    }

    /** A clickable button. accent = highlighted primary action. */
    public static class Button extends Base {
        final Supplier<String> label;
        final Consumer<Button> onPress;
        final boolean accent;
        BooleanSupplier selected = () -> false;

        public Button(int x, int y, int w, int h, Supplier<String> label, Consumer<Button> onPress, boolean accent) {
            super(x, y, w, h);
            this.label = label; this.onPress = onPress; this.accent = accent;
        }

        Button selectedWhen(BooleanSupplier s) { selected = s; return this; }

        @Override
        void draw(GuiGraphicsExtractor g) {
            boolean sel = selected.getAsBoolean();
            if (accent) fill(g, getX(), getY(), getX() + width, getY() + height, (isHovered() || isFocused()) ? ACCENT : ACCENT_DIM);
            if (sel) {
                fill(g, getX(), getY(), getX() + width, getY() + height, 0x40FFFFFF);
                fill(g, getX(), getY(), getX() + 2, getY() + height, ACCENT);
            }
            String s = label.get();
            int c = accent ? 0xFF1A1006 : sel ? TEXT : TEXT_DIM;
            if (!accent && (isHovered() || isFocused())) c = TEXT;
            text(g, s, getX() + (width - width(s)) / 2, getY() + (height - 8) / 2, c);
        }

        @Override
        public void onClick(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) { onPress.accept(this); }
    }

    /** An on/off switch drawn as a pill on the right and the state as text. */
    public static class Toggle extends Base {
        final BooleanSupplier get;
        final Runnable flip;
        final String on, off;

        public Toggle(int x, int y, int w, int h, BooleanSupplier get, Runnable flip, String on, String off) {
            super(x, y, w, h);
            this.get = get; this.flip = flip; this.on = on; this.off = off;
        }

        @Override
        void draw(GuiGraphicsExtractor g) {
            boolean v = get.getAsBoolean();
            String s = v ? on : off;
            text(g, s, getX() + 6, getY() + (height - 8) / 2, v ? TEXT : TEXT_DIM);
            int pw = 18, ph = 8, px = getX() + width - pw - 6, py = getY() + (height - ph) / 2;
            fill(g, px, py, px + pw, py + ph, v ? 0xFF2E6B2E : 0xFF3A3A40);
            int kx = v ? px + pw - ph : px;
            fill(g, kx, py, kx + ph, py + ph, v ? ON : OFF);
        }

        @Override
        public void onClick(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) { flip.run(); }
    }

    /** A flat slider: track, filled part in the accent colour, value text on top. */
    public static class Slider extends Base {
        final double min, max, step;
        final DoubleSupplier get;
        final DoubleConsumer set;
        final DoubleFunction<String> format;

        public Slider(int x, int y, int w, int h, double min, double max, double step, DoubleSupplier get, DoubleConsumer set, DoubleFunction<String> format) {
            super(x, y, w, h);
            this.min = min; this.max = max; this.step = step; this.get = get; this.set = set; this.format = format;
        }

        @Override
        void draw(GuiGraphicsExtractor g) {
            double f = (Math.max(min, Math.min(max, get.getAsDouble())) - min) / (max - min);
            int x0 = getX() + 4, x1 = getX() + width - 4, ty = getY() + height - 5;
            fill(g, x0, ty, x1, ty + 2, TRACK);
            int kx = x0 + (int) Math.round((x1 - x0) * f);
            fill(g, x0, ty, kx, ty + 2, ACCENT);
            fill(g, kx - 2, ty - 3, kx + 2, ty + 5, TEXT);
            String s = format.apply(get.getAsDouble());
            text(g, s, getX() + (width - width(s)) / 2, getY() + 3, (isHovered() || isFocused()) ? TEXT : TEXT_DIM);
        }

        void setFromMouse(double mx) {
            double f = Math.max(0, Math.min(1, (mx - getX() - 4) / (width - 8.0)));
            double v = min + f * (max - min);
            if (step > 0) v = Math.round(v / step) * step;
            set.accept(v);
        }

        @Override
        public void onClick(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) { setFromMouse(e.x()); }

        @Override
        protected void onDrag(net.minecraft.client.input.MouseButtonEvent e, double dx, double dy) { setFromMouse(e.x()); }
    }

    private Flat() { }
}
