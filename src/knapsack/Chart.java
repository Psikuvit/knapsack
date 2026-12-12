package knapsack;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;

/** Minimal line / scatter chart rendered with Java2D (no external library). */
final class Chart {
    private static final Color[] COLORS = {
        new Color(0x1F77B4), new Color(0xD62728), new Color(0x2CA02C), new Color(0xFF7F0E), new Color(0x9467BD)
    };
    private static final int W = 1400, H = 860, LEFT = 150, RIGHT = 40, TOP = 80, BOTTOM = 110;

    private static final class Series {
        final String name;
        final double[] x, y;
        final boolean line;
        Series(String name, double[] x, double[] y, boolean line) {
            this.name = name; this.x = x; this.y = y; this.line = line;
        }
    }

    private final String title, xLabel, yLabel;
    private final boolean logX, logY;
    private final List<Series> series = new ArrayList<>();
    private double legendX = -1, legendY = -1;

    Chart(String title, String xLabel, String yLabel, boolean logX, boolean logY) {
        this.title = title; this.xLabel = xLabel; this.yLabel = yLabel; this.logX = logX; this.logY = logY;
    }

    Chart line(String name, List<double[]> points) { return add(name, points, true); }

    Chart scatter(String name, List<double[]> points) { return add(name, points, false); }

    /** Places the legend's top-left corner at a fraction of the plot area (default: top-left). */
    Chart legendAt(double fx, double fy) { legendX = fx; legendY = fy; return this; }

    private Chart add(String name, List<double[]> pts, boolean line) {
        List<double[]> ok = new ArrayList<>();
        for (double[] p : pts) if ((!logX || p[0] > 0) && (!logY || p[1] > 0)) ok.add(p);
        double[] x = new double[ok.size()], y = new double[ok.size()];
        for (int i = 0; i < ok.size(); i++) { x[i] = ok.get(i)[0]; y[i] = ok.get(i)[1]; }
        series.add(new Series(name, x, y, line));
        return this;
    }

    void save(Path file) throws IOException {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, W, H);

        double[] xr = range(true), yr = range(false);
        int pw = W - LEFT - RIGHT, ph = H - TOP - BOTTOM;

        // grid + ticks
        g.setFont(new Font("SansSerif", Font.PLAIN, 22));
        FontMetrics fm = g.getFontMetrics();
        for (double t : ticks(xr, logX)) {
            int px = LEFT + (int) Math.round(pos(t, xr, logX) * pw);
            g.setColor(new Color(0xE6E6E6));
            g.drawLine(px, TOP, px, TOP + ph);
            g.setColor(Color.DARK_GRAY);
            String s = label(t);
            g.drawString(s, px - fm.stringWidth(s) / 2, TOP + ph + 32);
        }
        for (double t : ticks(yr, logY)) {
            int py = TOP + ph - (int) Math.round(pos(t, yr, logY) * ph);
            g.setColor(new Color(0xE6E6E6));
            g.drawLine(LEFT, py, LEFT + pw, py);
            g.setColor(Color.DARK_GRAY);
            String s = label(t);
            g.drawString(s, LEFT - 12 - fm.stringWidth(s), py + 8);
        }
        g.setColor(Color.BLACK);
        g.setStroke(new BasicStroke(2f));
        g.drawRect(LEFT, TOP, pw, ph);

        // axis labels and title
        g.setFont(new Font("SansSerif", Font.PLAIN, 26));
        fm = g.getFontMetrics();
        g.drawString(xLabel, LEFT + pw / 2 - fm.stringWidth(xLabel) / 2, H - 30);
        AffineTransform old = g.getTransform();
        g.rotate(-Math.PI / 2);
        g.drawString(yLabel, -(TOP + ph / 2) - fm.stringWidth(yLabel) / 2, 40);
        g.setTransform(old);
        g.setFont(new Font("SansSerif", Font.BOLD, 28));
        fm = g.getFontMetrics();
        g.drawString(title, W / 2 - fm.stringWidth(title) / 2, 48);

        // data
        for (int s = 0; s < series.size(); s++) {
            Series se = series.get(s);
            g.setColor(COLORS[s % COLORS.length]);
            g.setStroke(new BasicStroke(3f));
            int prevX = 0, prevY = 0;
            for (int i = 0; i < se.x.length; i++) {
                int px = LEFT + (int) Math.round(pos(se.x[i], xr, logX) * pw);
                int py = TOP + ph - (int) Math.round(pos(se.y[i], yr, logY) * ph);
                if (se.line && i > 0) g.drawLine(prevX, prevY, px, py);
                marker(g, s, px, py, se.line ? 9 : 5);
                prevX = px; prevY = py;
            }
        }

        // legend
        g.setFont(new Font("SansSerif", Font.PLAIN, 22));
        fm = g.getFontMetrics();
        int lw = 0;
        for (Series se : series) lw = Math.max(lw, fm.stringWidth(se.name));
        int boxW = lw + 80, boxH = 16 + 34 * series.size();
        int bx = legendX < 0 ? LEFT + 16 : LEFT + (int) (legendX * pw), by = legendY < 0 ? TOP + 16 : TOP + (int) (legendY * ph);
        g.setColor(new Color(255, 255, 255, 235));
        g.fillRect(bx, by, boxW, boxH);
        g.setColor(Color.GRAY);
        g.setStroke(new BasicStroke(1.5f));
        g.drawRect(bx, by, boxW, boxH);
        for (int s = 0; s < series.size(); s++) {
            int cy = by + 25 + 34 * s;
            g.setColor(COLORS[s % COLORS.length]);
            g.setStroke(new BasicStroke(3f));
            if (series.get(s).line) g.drawLine(bx + 12, cy, bx + 52, cy);
            marker(g, s, bx + 32, cy, 9);
            g.setColor(Color.BLACK);
            g.drawString(series.get(s).name, bx + 64, cy + 8);
        }
        g.dispose();
        ImageIO.write(img, "png", file.toFile());
    }

    private static void marker(Graphics2D g, int kind, int x, int y, int r) {
        switch (kind % 5) {
            case 0: g.fillOval(x - r, y - r, 2 * r, 2 * r); break;
            case 1: g.fillRect(x - r, y - r, 2 * r, 2 * r); break;
            case 2: g.fillPolygon(new int[]{x, x - r, x + r}, new int[]{y - r, y + r, y + r}, 3); break;
            case 3: g.fillPolygon(new int[]{x, x - r, x, x + r}, new int[]{y - r, y, y + r, y}, 4); break;
            default:
                g.drawLine(x - r, y - r, x + r, y + r);
                g.drawLine(x - r, y + r, x + r, y - r);
        }
    }

    private double[] range(boolean isX) {
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (Series s : series)
            for (double v : isX ? s.x : s.y) { lo = Math.min(lo, v); hi = Math.max(hi, v); }
        if (lo > hi) { lo = 1; hi = 10; }
        boolean log = isX ? logX : logY;
        if (log) {
            lo = Math.pow(10, Math.floor(Math.log10(lo)));
            hi = Math.pow(10, Math.ceil(Math.log10(hi)));
            if (lo == hi) hi = lo * 10;
        } else {
            if (!isX) lo = Math.min(0, lo);
            if (lo == hi) hi = lo + 1;
            double step = niceStep((hi - lo) / 5);
            lo = Math.floor(lo / step) * step;
            hi = Math.ceil(hi / step) * step;
        }
        return new double[]{lo, hi};
    }

    private static double pos(double v, double[] r, boolean log) {
        return log ? (Math.log10(v) - Math.log10(r[0])) / (Math.log10(r[1]) - Math.log10(r[0]))
                   : (v - r[0]) / (r[1] - r[0]);
    }

    private static List<Double> ticks(double[] r, boolean log) {
        List<Double> t = new ArrayList<>();
        if (log) {
            int a = (int) Math.round(Math.log10(r[0])), b = (int) Math.round(Math.log10(r[1]));
            int stride = Math.max(1, (b - a + 9) / 10);
            for (int k = a; k <= b; k += stride) t.add(Math.pow(10, k));
        } else {
            double step = niceStep((r[1] - r[0]) / 5);
            for (double v = r[0]; v <= r[1] + step / 2; v += step) t.add(v);
        }
        return t;
    }

    private static double niceStep(double raw) {
        double mag = Math.pow(10, Math.floor(Math.log10(raw)));
        double f = raw / mag;
        return (f <= 1 ? 1 : f <= 2 ? 2 : f <= 5 ? 5 : 10) * mag;
    }

    private static String label(double v) {
        if (v == 0) return "0";
        double a = Math.abs(v);
        if (a >= 1e5 || a < 1e-3) {
            int e = (int) Math.floor(Math.log10(a) + 1e-9);
            double m = v / Math.pow(10, e);
            return (Math.abs(m - 1) < 1e-9 ? "" : String.format(Locale.ROOT, "%.1f×", m)) + "10^" + e;
        }
        if (Math.abs(v - Math.rint(v)) < 1e-9) return String.format(Locale.ROOT, "%d", (long) Math.rint(v));
        return String.format(Locale.ROOT, "%s", new java.math.BigDecimal(v).round(new java.math.MathContext(3))
                .stripTrailingZeros().toPlainString());
    }
}
