package com.cyndyy.graphcalculator.client;

import com.cyndyy.graphcalculator.calc.Calc;
import com.cyndyy.graphcalculator.calc.Graph;
import com.cyndyy.graphcalculator.calc.GraphView;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.Map;
import java.util.function.Consumer;

public class GraphScreen extends Screen {

    private final Calc calc;
    private final GraphView view;
    private final Consumer<GraphView> onSave;

    private EditBox exprInput;
    private String errorMessage = null;

    private double dispYMin = -10.0;
    private double dispYMax = 10.0;

    private int plotLeft;
    private int plotTop;
    private int plotRight;
    private int plotBottom;

    private boolean dragging = false;
    private double dragStartX;
    private double dragStartY;
    private double dragStartXMin;
    private double dragStartXMax;
    private double dragStartYMin;
    private double dragStartYMax;

    public GraphScreen(Calc calc, GraphView initialView, Consumer<GraphView> onSave) {
        super(Component.literal("Graph Calculator"));
        this.calc = calc;
        this.view = initialView.hasGraph() ? initialView.copy() : defaultView();
        this.onSave = onSave;
    }

    private static GraphView defaultView() {
        GraphView v = new GraphView();
        v.set("sin(x)", -10, 10, Double.NaN, Double.NaN);
        return v;
    }

    @Override
    protected void init() {
        int margin = 14;
        int topY = 12;

        plotLeft = margin;
        plotTop = 42;
        plotRight = this.width - margin;
        plotBottom = this.height - 24;

        int rightControlsWidth = 178;
        int inputWidth = Math.max(80, this.width - margin * 2 - rightControlsWidth - 24);

        exprInput = new EditBox(this.font, margin + 22, topY, inputWidth, 20, Component.literal("f(x)"));
        exprInput.setMaxLength(256);
        exprInput.setValue(view.expr());
        exprInput.setResponder(text -> applyExpression(text, false));
        addRenderableWidget(exprInput);

        int bx = margin + 22 + inputWidth + 6;
        addRenderableWidget(Button.builder(Component.literal("+"), b -> zoomCenter(0.75))
                .bounds(bx, topY, 20, 20).build());
        bx += 22;
        addRenderableWidget(Button.builder(Component.literal("-"), b -> zoomCenter(1.3333))
                .bounds(bx, topY, 20, 20).build());
        bx += 24;
        addRenderableWidget(Button.builder(Component.literal("Auto Y"), b -> {
            view.autoY();
            recomputeBounds();
        }).bounds(bx, topY, 46, 20).build());
        bx += 48;
        addRenderableWidget(Button.builder(Component.literal("Reset"), b -> {
            view.reset();
            recomputeBounds();
        }).bounds(bx, topY, 42, 20).build());
        bx += 44;
        addRenderableWidget(Button.builder(Component.literal("X"), b -> onClose())
                .bounds(bx, topY, 20, 20).build());

        setInitialFocus(exprInput);
        recomputeBounds();
    }

    private void applyExpression(String raw, boolean explicit) {
        String cleaned = raw.replaceFirst("(?i)^\\s*y\\s*=", "").trim();
        if (cleaned.isEmpty()) {
            errorMessage = "Enter a function of x";
            return;
        }
        try {
            Graph.Plot p = Graph.plot(calc, cleaned, view.xmin(), view.xmax(), view.ymin(), view.ymax(), 40, 10);
            view.set(cleaned, view.xmin(), view.xmax(), view.ymin(), view.ymax());
            view.remember(p);
            dispYMin = p.ymin();
            dispYMax = p.ymax();
            errorMessage = null;
            onSave.accept(view.copy());
        } catch (Calc.CalcException ex) {
            if (explicit) {
                errorMessage = ex.getMessage();
            }
        }
    }

    private void recomputeBounds() {
        try {
            Graph.Plot p = Graph.plot(calc, view.expr(), view.xmin(), view.xmax(), view.ymin(), view.ymax(), 40, 10);
            view.remember(p);
            dispYMin = p.ymin();
            dispYMax = p.ymax();
            errorMessage = null;
            onSave.accept(view.copy());
        } catch (Calc.CalcException ex) {
            errorMessage = ex.getMessage();
        }
    }

    private void zoomCenter(double factor) {
        if (view.zoom(factor)) {
            recomputeBounds();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, this.width, this.height, 0xD8101218);

        g.text(this.font, "y =", 14, 18, 0xFFFFAA00, true);

        g.fill(plotLeft, plotTop, plotRight, plotBottom, 0xFF161922);
        g.outline(plotLeft, plotTop, plotRight - plotLeft, plotBottom - plotTop, 0xFF3A4154);

        g.enableScissor(plotLeft + 1, plotTop + 1, plotRight - 1, plotBottom - 1);
        drawGridAndAxes(g);
        drawCurve(g);
        drawHoverCrosshair(g, mouseX, mouseY);
        g.disableScissor();

        if (errorMessage != null) {
            g.text(this.font, errorMessage, plotLeft, plotBottom + 7, 0xFFFF5555, true);
        } else {
            String status = "x: [" + Calc.format(view.xmin()) + ", " + Calc.format(view.xmax()) + "]   "
                    + "y: [" + Calc.format(dispYMin) + ", " + Calc.format(dispYMax) + "]   "
                    + "(Middle-drag to pan, Scroll to zoom)";
            g.text(this.font, status, plotLeft, plotBottom + 7, 0xFFA0A8B8, false);
        }

        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    private void drawGridAndAxes(GuiGraphicsExtractor g) {
        int w = plotRight - plotLeft;
        int h = plotBottom - plotTop;
        double xMin = view.xmin();
        double xMax = view.xmax();
        double yMin = dispYMin;
        double yMax = dispYMax;

        double xStep = niceStep((xMax - xMin) / Math.max(4, w / 65.0));
        double firstX = Math.ceil(xMin / xStep) * xStep;
        for (double gx = firstX; gx <= xMax; gx += xStep) {
            int sx = toScreenX(gx, xMin, xMax);
            boolean isAxis = Math.abs(gx) < xStep * 1e-6;
            g.fill(sx, plotTop, sx + 1, plotBottom, isAxis ? 0xFF8A94A8 : 0xFF232836);
            if (!isAxis) {
                int labelY = (yMin <= 0 && yMax >= 0)
                        ? clamp(toScreenY(0, yMin, yMax) + 3, plotTop + 3, plotBottom - 11)
                        : plotBottom - 11;
                g.text(this.font, Calc.format(roundTick(gx, xStep)), sx + 3, labelY, 0xFF6E778C, false);
            }
        }

        double yStep = niceStep((yMax - yMin) / Math.max(4, h / 45.0));
        double firstY = Math.ceil(yMin / yStep) * yStep;
        for (double gy = firstY; gy <= yMax; gy += yStep) {
            int sy = toScreenY(gy, yMin, yMax);
            boolean isAxis = Math.abs(gy) < yStep * 1e-6;
            g.fill(plotLeft, sy, plotRight, sy + 1, isAxis ? 0xFF8A94A8 : 0xFF232836);
            if (!isAxis) {
                int labelX = (xMin <= 0 && xMax >= 0)
                        ? clamp(toScreenX(0, xMin, xMax) + 4, plotLeft + 4, plotRight - 42)
                        : plotLeft + 4;
                g.text(this.font, Calc.format(roundTick(gy, yStep)), labelX, sy - 9, 0xFF6E778C, false);
            }
        }
    }

    private void drawCurve(GuiGraphicsExtractor g) {
        int w = plotRight - plotLeft;
        int h = plotBottom - plotTop;
        if (w <= 2 || h <= 2) return;

        double xMin = view.xmin();
        double xMax = view.xmax();
        double yMin = dispYMin;
        double yMax = dispYMax;

        int prevX = Integer.MIN_VALUE;
        int prevY = Integer.MIN_VALUE;
        int curveColor = 0xFF38E8FF;

        for (int px = 0; px < w; px++) {
            int sx = plotLeft + px;
            double x = xMin + (xMax - xMin) * px / (w - 1.0);
            double y;
            try {
                y = calc.evaluate(view.expr(), Map.of("x", x));
            } catch (Calc.CalcException ex) {
                prevX = Integer.MIN_VALUE;
                continue;
            }
            if (Double.isNaN(y) || Double.isInfinite(y)) {
                prevX = Integer.MIN_VALUE;
                continue;
            }
            int sy = toScreenY(y, yMin, yMax);

            if (prevX != Integer.MIN_VALUE && Math.abs(sy - prevY) < h * 0.75) {
                drawThickSegment(g, prevX, prevY, sx, sy, curveColor);
            } else if (sy >= plotTop - 2 && sy <= plotBottom + 2) {
                g.fill(sx, sy - 1, sx + 2, sy + 1, curveColor);
            }
            prevX = sx;
            prevY = sy;
        }
    }

    private void drawHoverCrosshair(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (mouseX <= plotLeft || mouseX >= plotRight || mouseY <= plotTop || mouseY >= plotBottom) {
            return;
        }
        int w = plotRight - plotLeft;
        double x = view.xmin() + (view.xmax() - view.xmin()) * (mouseX - plotLeft) / (w - 1.0);
        double y;
        try {
            y = calc.evaluate(view.expr(), Map.of("x", x));
        } catch (Calc.CalcException ex) {
            return;
        }
        if (Double.isNaN(y) || Double.isInfinite(y)) {
            return;
        }

        int sy = toScreenY(y, dispYMin, dispYMax);
        g.fill(mouseX, plotTop, mouseX + 1, plotBottom, 0x44FFFFFF);

        if (sy >= plotTop && sy <= plotBottom) {
            g.fill(mouseX - 3, sy - 3, mouseX + 4, sy + 4, 0xFFFFD166);
            g.fill(mouseX - 1, sy - 1, mouseX + 2, sy + 2, 0xFF101218);
        }

        String coord = "(" + Calc.format(x) + ", " + Calc.format(y) + ")";
        int textW = this.font.width(coord);
        int boxX = clamp(mouseX + 8, plotLeft + 4, plotRight - textW - 10);
        int boxY = clamp((sy >= plotTop && sy <= plotBottom ? sy : mouseY) - 16, plotTop + 4, plotBottom - 16);
        g.fill(boxX - 3, boxY - 2, boxX + textW + 4, boxY + 11, 0xE60D1017);
        g.outline(boxX - 3, boxY - 2, textW + 7, 13, 0xFFFFD166);
        g.text(this.font, coord, boxX + 1, boxY + 1, 0xFFFFF3C4, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 2
                && event.x() >= plotLeft && event.x() <= plotRight
                && event.y() >= plotTop && event.y() <= plotBottom) {
            this.setDragging(true);
            dragging = true;
            dragStartX = event.x();
            dragStartY = event.y();
            dragStartXMin = view.xmin();
            dragStartXMax = view.xmax();
            dragStartYMin = dispYMin;
            dragStartYMax = dispYMax;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging && event.button() == 2) {
            int w = Math.max(1, plotRight - plotLeft);
            int h = Math.max(1, plotBottom - plotTop);
            double offsetX = (event.x() - dragStartX) / w * (dragStartXMax - dragStartXMin);
            double offsetY = (event.y() - dragStartY) / h * (dragStartYMax - dragStartYMin);

            view.set(view.expr(),
                    dragStartXMin - offsetX,
                    dragStartXMax - offsetX,
                    dragStartYMin + offsetY,
                    dragStartYMax + offsetY);
            dispYMin = dragStartYMin + offsetY;
            dispYMax = dragStartYMax + offsetY;
            onSave.accept(view.copy());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == 2 && dragging) {
            dragging = false;
            this.setDragging(false);
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= plotLeft && mouseX <= plotRight && mouseY >= plotTop && mouseY <= plotBottom && scrollY != 0) {
            double factor = scrollY > 0 ? 0.8 : 1.25;
            double tx = (mouseX - plotLeft) / Math.max(1.0, plotRight - plotLeft);
            double ty = 1.0 - (mouseY - plotTop) / Math.max(1.0, plotBottom - plotTop);

            double xFocus = view.xmin() + tx * (view.xmax() - view.xmin());
            double yFocus = dispYMin + ty * (dispYMax - dispYMin);

            double newXSpan = (view.xmax() - view.xmin()) * factor;
            double newYSpan = (dispYMax - dispYMin) * factor;
            if (newXSpan < 1e-6 || newXSpan > 1e9) {
                return true;
            }

            double newXMin = xFocus - tx * newXSpan;
            double newXMax = newXMin + newXSpan;
            double newYMin = view.manualY() ? yFocus - ty * newYSpan : Double.NaN;
            double newYMax = view.manualY() ? newYMin + newYSpan : Double.NaN;

            view.set(view.expr(), newXMin, newXMax, newYMin, newYMax);
            recomputeBounds();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.input() == InputConstants.KEY_RETURN || event.input() == InputConstants.KEY_NUMPADENTER) {
            applyExpression(exprInput.getValue(), true);
            return true;
        }
        return super.keyPressed(event);
    }

    private int toScreenX(double x, double xMin, double xMax) {
        return plotLeft + (int) Math.round((x - xMin) / (xMax - xMin) * (plotRight - plotLeft));
    }

    private int toScreenY(double y, double yMin, double yMax) {
        return plotBottom - (int) Math.round((y - yMin) / (yMax - yMin) * (plotBottom - plotTop));
    }

    private static void drawThickSegment(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        if (steps == 0) {
            g.fill(x0, y0, x0 + 2, y0 + 2, color);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int x = x0 + (x1 - x0) * i / steps;
            int y = y0 + (y1 - y0) * i / steps;
            g.fill(x, y, x + 2, y + 2, color);
        }
    }

    private static double niceStep(double rawStep) {
        double pow10 = Math.pow(10, Math.floor(Math.log10(Math.max(1e-12, rawStep))));
        double norm = rawStep / pow10;
        if (norm < 1.5) return 1 * pow10;
        if (norm < 3.5) return 2 * pow10;
        if (norm < 7.5) return 5 * pow10;
        return 10 * pow10;
    }

    private static double roundTick(double v, double step) {
        double scale = Math.pow(10, Math.max(0, -Math.floor(Math.log10(step)) + 2));
        return Math.round(v * scale) / scale;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}