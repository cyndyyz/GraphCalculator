package com.cyndyy.graphcalculator.calc;

public final class GraphView {

    public static final double DEFAULT_X = 10.0;
    private static final double MIN_WIDTH = 1e-6;
    private static final double MAX_WIDTH = 1e9;

    private String expr = "";
    private double xmin = -DEFAULT_X;
    private double xmax = DEFAULT_X;
    private double ymin = Double.NaN; // NaN = automatic
    private double ymax = Double.NaN;

    private double lastYMin = Double.NaN;
    private double lastYMax = Double.NaN;

    public GraphView copy() {
        GraphView c = new GraphView();
        c.expr = expr;
        c.xmin = xmin;
        c.xmax = xmax;
        c.ymin = ymin;
        c.ymax = ymax;
        c.lastYMin = lastYMin;
        c.lastYMax = lastYMax;
        return c;
    }

    public boolean hasGraph() {
        return !expr.isEmpty();
    }

    public String expr() {
        return expr;
    }

    public double xmin() {
        return xmin;
    }

    public double xmax() {
        return xmax;
    }

    public double ymin() {
        return ymin;
    }

    public double ymax() {
        return ymax;
    }

    public boolean manualY() {
        return !Double.isNaN(ymin) && !Double.isNaN(ymax);
    }

    /** Starts a new graph. Pass NaN for ymin / ymax to let the y range pick itself. */
    public void set(String expr, double xmin, double xmax, double ymin, double ymax) {
        this.expr = expr;
        this.xmin = xmin;
        this.xmax = xmax;
        this.ymin = ymin;
        this.ymax = ymax;
        this.lastYMin = Double.NaN;
        this.lastYMax = Double.NaN;
    }

    public void remember(Graph.Plot plot) {
        lastYMin = plot.ymin();
        lastYMax = plot.ymax();
    }

    /** factor below 1 zooms in, above 1 zooms out. Returns false if the limit was reached. */
    public boolean zoom(double factor) {
        double centerX = (xmin + xmax) / 2;
        double halfX = (xmax - xmin) / 2 * factor;
        if (halfX * 2 < MIN_WIDTH || halfX * 2 > MAX_WIDTH) {
            return false;
        }
        xmin = centerX - halfX;
        xmax = centerX + halfX;
        if (manualY()) {
            double centerY = (ymin + ymax) / 2;
            double halfY = (ymax - ymin) / 2 * factor;
            ymin = centerY - halfY;
            ymax = centerY + halfY;
        }
        return true;
    }

    /** fraction is a share of the window width, for example 0.25 or -0.25. */
    public void panX(double fraction) {
        double d = (xmax - xmin) * fraction;
        xmin += d;
        xmax += d;
    }

    /** fraction is a share of the window height. Switches y to manual if it was automatic. */
    public boolean panY(double fraction) {
        if (!manualY()) {
            if (Double.isNaN(lastYMin) || Double.isNaN(lastYMax)) {
                return false;
            }
            ymin = lastYMin;
            ymax = lastYMax;
        }
        double d = (ymax - ymin) * fraction;
        ymin += d;
        ymax += d;
        return true;
    }

    public void autoY() {
        ymin = Double.NaN;
        ymax = Double.NaN;
    }

    public void reset() {
        xmin = -DEFAULT_X;
        xmax = DEFAULT_X;
        autoY();
    }
}