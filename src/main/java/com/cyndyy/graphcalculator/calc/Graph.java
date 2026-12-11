package com.cyndyy.graphcalculator.calc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public final class Graph {

    public record Cell(char ch, boolean hasCurve, boolean hasAxis, double x, double y) {}

    public record Plot(List<List<Cell>> grid, double xmin, double xmax, double ymin, double ymax) {
        public List<String> lines() {
            List<String> out = new ArrayList<>(grid.size());
            for (List<Cell> row : grid) {
                StringBuilder sb = new StringBuilder(row.size());
                for (Cell cell : row) {
                    sb.append(cell.ch());
                }
                out.add(sb.toString());
            }
            return out;
        }
    }

    private static final int[][] BIT = {
            {0x01, 0x02, 0x04, 0x40},
            {0x08, 0x10, 0x20, 0x80}
    };

    private Graph() {}

    /**
     * @param ymin NaN means "pick automatically" (together with ymax)
     */
    public static Plot plot(Calc calc, String expr, double xmin, double xmax,
                            double ymin, double ymax, int cols, int rows) {
        if (!(xmax > xmin)) {
            throw new Calc.CalcException("x max must be bigger than x min");
        }
        int px = cols * 2;
        int py = rows * 4;

        double[] ys = new double[px];
        String firstError = null;
        int good = 0;
        for (int i = 0; i < px; i++) {
            double x = xmin + (xmax - xmin) * i / (px - 1);
            try {
                double y = calc.evaluate(expr, Map.of("x", x));
                ys[i] = y;
                if (!Double.isNaN(y) && !Double.isInfinite(y)) {
                    good++;
                }
            } catch (Calc.CalcException ex) {
                ys[i] = Double.NaN;
                if (firstError == null) {
                    firstError = ex.getMessage();
                }
            }
        }
        if (good == 0) {
            throw new Calc.CalcException(firstError != null
                    ? firstError
                    : "There is nothing to draw in that range");
        }

        if (Double.isNaN(ymin) || Double.isNaN(ymax)) {
            double[] range = autoRange(ys);
            ymin = range[0];
            ymax = range[1];
        }
        if (!(ymax > ymin)) {
            throw new Calc.CalcException("y max must be bigger than y min");
        }

        int[][] axisBits = new int[rows][cols];
        int[][] curveBits = new int[rows][cols];

        if (ymin <= 0 && ymax >= 0) {
            int row = toRow(0, ymin, ymax, py);
            for (int i = 0; i < px; i += 2) {
                set(axisBits, i, row);
            }
        }
        if (xmin <= 0 && xmax >= 0) {
            int col = (int) Math.round((0 - xmin) / (xmax - xmin) * (px - 1));
            for (int j = 0; j < py; j += 2) {
                set(axisBits, col, j);
            }
        }

        int prevRow = -1;
        for (int i = 0; i < px; i++) {
            double y = ys[i];
            boolean inside = !Double.isNaN(y) && !Double.isInfinite(y) && y >= ymin && y <= ymax;
            if (!inside) {
                prevRow = -1;
                continue;
            }
            int row = toRow(y, ymin, ymax, py);
            set(curveBits, i, row);
            if (prevRow >= 0 && Math.abs(row - prevRow) > 1 && Math.abs(row - prevRow) < py / 2) {
                int from = Math.min(row, prevRow);
                int to = Math.max(row, prevRow);
                for (int j = from + 1; j < to; j++) {
                    set(curveBits, i, j);
                }
            }
            prevRow = row;
        }

        List<List<Cell>> grid = new ArrayList<>(rows);
        for (int r = 0; r < rows; r++) {
            List<Cell> rowCells = new ArrayList<>(cols);
            for (int c = 0; c < cols; c++) {
                int a = axisBits[r][c];
                int k = curveBits[r][c];
                char ch = (char) (0x2800 + (a | k));
                int sampleIdx = Math.min(px - 1, c * 2);
                double xSample = xmin + (xmax - xmin) * sampleIdx / (px - 1);
                double ySample = ys[sampleIdx];
                rowCells.add(new Cell(ch, k != 0, a != 0, xSample, ySample));
            }
            grid.add(rowCells);
        }
        return new Plot(grid, xmin, xmax, ymin, ymax);
    }

    private static int toRow(double y, double ymin, double ymax, int py) {
        int row = (int) Math.round((ymax - y) / (ymax - ymin) * (py - 1));
        return Math.max(0, Math.min(py - 1, row));
    }

    private static void set(int[][] bits, int x, int y) {
        int rows = bits.length;
        int cols = bits[0].length;
        if (x < 0 || y < 0 || x >= cols * 2 || y >= rows * 4) {
            return;
        }
        bits[y / 4][x / 2] |= BIT[x % 2][y % 4];
    }

    /** Picks a y range that ignores huge spikes (like tan(x) near its jumps). */
    private static double[] autoRange(double[] ys) {
        double[] finite = Arrays.stream(ys)
                .filter(v -> !Double.isNaN(v) && !Double.isInfinite(v))
                .sorted()
                .toArray();
        double min = finite[0];
        double max = finite[finite.length - 1];
        double p05 = finite[(int) Math.floor((finite.length - 1) * 0.05)];
        double p95 = finite[(int) Math.ceil((finite.length - 1) * 0.95)];
        double span = p95 - p05;
        double lo = Math.max(min, p05 - 0.5 * span);
        double hi = Math.min(max, p95 + 0.5 * span);
        if (!(hi > lo)) {
            lo = min - 1;
            hi = max + 1;
        }
        double pad = (hi - lo) * 0.05;
        return new double[] {lo - pad, hi + pad};
    }
}