import java.awt.AlphaComposite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Листы глифов для растровых шрифтов Minecraft из TTF (шрифт Play, SIL OFL).
 *
 * Вход — файл задания, строка на лист: имя|файл шрифта|высота заглавной в текселях|ширина клетки|
 * высота клетки|верх заглавной в клетке|символы (UTF-8). Выход — PNG листа (16 клеток в ряд, буква
 * прижата к левому краю клетки, белая с мягкой тенью) и строки «имя TAB код TAB ширина» — ширина в
 * текселях до последнего непрозрачного столбца, как её считает клиент.
 *
 * Запуск: java FontSheets.java задание.txt папка-вывода
 */
public final class FontSheets {

    private static final int COLUMNS = 16;
    private static final int SHADOW = 2;

    private FontSheets() {
    }

    public static void main(String[] args) throws Exception {
        Path spec = Path.of(args[0]);
        Path out = Path.of(args[1]);
        Files.createDirectories(out);
        List<String> metrics = new ArrayList<>();
        for (String line : Files.readAllLines(spec, StandardCharsets.UTF_8)) {
            if (line.isBlank()) continue;
            String[] f = line.split("\\|", 7);
            sheet(f[0], new File(f[1]), Double.parseDouble(f[2]), Integer.parseInt(f[3]), Integer.parseInt(f[4]),
                    Double.parseDouble(f[5]), f[6], out, metrics);
        }
        Files.write(out.resolve("metrics.tsv"), metrics, StandardCharsets.UTF_8);
    }

    private static void sheet(String name, File fontFile, double cap, int cellW, int cellH, double capTop,
                              String chars, Path out, List<String> metrics) throws Exception {
        Font base = Font.createFont(Font.TRUETYPE_FONT, fontFile);
        FontRenderContext frc = new FontRenderContext(null, true, true);
        Rectangle2D h = base.deriveFont(100f).createGlyphVector(frc, "Н").getVisualBounds();
        Font font = base.deriveFont((float) (100 * cap / h.getHeight()));
        int[] cps = chars.codePoints().toArray();
        int rows = (cps.length + COLUMNS - 1) / COLUMNS;
        BufferedImage img = new BufferedImage(COLUMNS * cellW, rows * cellH, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < cps.length; i++) {
            String s = new String(Character.toChars(cps[i]));
            int cx = (i % COLUMNS) * cellW;
            int cy = (i / COLUMNS) * cellH;
            BufferedImage glyph = glyph(font, frc, s, cellW, cellH, capTop, cap);
            img.getRaster().setRect(cx, cy, glyph.getRaster());
            metrics.add(name + "\t" + cps[i] + "\t" + width(glyph));
        }
        ImageIO.write(img, "png", out.resolve(name + ".png").toFile());
    }

    /** Буква в клетке: левый край видимой части на 1 текселе, верх заглавной на capTop; белая поверх тени. */
    private static BufferedImage glyph(Font font, FontRenderContext frc, String s, int cellW, int cellH,
                                       double capTop, double cap) {
        GlyphVector gv = font.createGlyphVector(frc, s);
        Rectangle2D vb = gv.getVisualBounds();
        float x = (float) (1 - vb.getMinX());
        float y = (float) (capTop + cap);
        BufferedImage fill = new BufferedImage(cellW, cellH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = fill.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setColor(java.awt.Color.WHITE);
        g.drawGlyphVector(gv, x, y);
        g.dispose();
        BufferedImage out = new BufferedImage(cellW, cellH, BufferedImage.TYPE_INT_ARGB);
        for (int py = 0; py < cellH; py++) {
            for (int px = 0; px < cellW; px++) {
                double af = (fill.getRGB(px, py) >>> 24) / 255.0;
                int sx = px - SHADOW;
                int sy = py - SHADOW;
                double as = sx >= 0 && sy >= 0 ? (fill.getRGB(sx, sy) >>> 24) / 255.0 * 0.55 : 0;
                double a = af + as * (1 - af);
                if (a <= 0) continue;
                int v = (int) Math.round(255 * af / a);
                int ai = (int) Math.round(255 * a);
                if (ai == 0) continue;
                out.setRGB(px, py, (ai << 24) | (v << 16) | (v << 8) | v);
            }
        }
        return out;
    }

    /** Ширина до последнего столбца с ненулевой альфой — так её меряет клиент (BitmapProvider). */
    private static int width(BufferedImage img) {
        for (int x = img.getWidth() - 1; x >= 0; x--) {
            for (int y = 0; y < img.getHeight(); y++) {
                if ((img.getRGB(x, y) >>> 24) != 0) return x + 1;
            }
        }
        return 0;
    }

    static {
        // без окна: только растр
        System.setProperty("java.awt.headless", "true");
        AlphaComposite.getInstance(AlphaComposite.SRC_OVER);
    }
}
