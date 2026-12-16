import dev.backpackarena.client.InventoryLayout;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/** Рисует обрамление один раз при разработке. Картинки в ресурсах мода уже готовы к использованию. */
public final class InventoryArt {
    private static final Random random = new Random(28411);
    private static final int DARK = 0x170F15, GOLD = 0xE2A752, LIGHT = 0xFFE0A0, BRONZE = 0x94562D;
    private static BufferedImage canvas;
    private static Graphics2D g;

    private static void start(int w, int h) {
        canvas = new BufferedImage(w * 2, h * 2, BufferedImage.TYPE_INT_ARGB);
        g = canvas.createGraphics();
    }

    private static void save(Path path) throws Exception {
        Files.createDirectories(path.getParent());
        ImageIO.write(canvas, "png", path.toFile());
    }

    private static int mix(int a, int b, double t) {
        double f = Math.clamp(t, 0, 1);
        int color = 0;
        for (int shift = 0; shift <= 16; shift += 8)
            color |= (int) (((a >> shift) & 255) * (1 - f) + ((b >> shift) & 255) * f) << shift;
        return color;
    }

    private static void box(int x, int y, int w, int h, int color) {
        g.setColor(new Color(color));
        g.fillRect(x, y, w, h);
    }

    private static void cut(int x, int y, int w, int h, int r, int color) {
        for (int i = 0; i < h; i++) {
            int k = Math.max(0, r - Math.min(i, h - 1 - i));
            box(x + k, y + i, w - k * 2, 1, color);
        }
    }

    private static void wood(int x, int y, int w, int h, int a, int b) {
        for (int i = 0; i < h; i++) {
            int c = mix(a, b, (double) i / h);
            box(x, y + i, w, 1, c);
            for (int k = 0; k < w / 6; k++) {
                int l = random.nextInt(w);
                box(x + l, y + i, Math.min(w - l, 1 + random.nextInt(19)), 1,
                        mix(c, random.nextBoolean() ? 0xFFBD74 : DARK, random.nextDouble() * .075));
            }
        }
    }

    private static void gem(int x, int y, int n) {
        for (int j = -n; j <= n; j++) {
            int d = n - Math.abs(j);
            box(x - d, y + j, 1 + d * 2, 1, DARK);
            if (d > 0) box(x - d + 1, y + j, d * 2 - 1, 1, j > 0 ? BRONZE : LIGHT);
            if (d > 2) box(x - d + 3, y + j, d * 2 - 5, 1, j > 0 ? 0x138683 : 0x6CE4C1);
        }
    }

    private static void recess(int x, int y, int w, int h) {
        cut(x, y + 1, w, h, 5, 0xB77741);
        cut(x, y - 1, w, h, 5, DARK);
        cut(x + 2, y + 1, w - 4, h - 4, 4, 0x78472C);
        cut(x + 3, y + 2, w - 6, h - 6, 4, 0x271A1A);
        wood(x + 5, y + 4, w - 10, h - 10, 0x432A20, 0x382117);
    }

    private static void socket(int cx, int cy, int r, int rim, int inside) {
        int x = cx - r, y = cy - r, d = r * 2;
        cut(x, y + 1, d, d, 4, 0x986039);
        cut(x, y - 1, d, d + 1, 4, DARK);
        cut(x + 1, y, d - 2, d - 2, 3, rim);
        cut(x + 2, y + 1, d - 4, d - 4, 3, DARK);
        cut(x + 3, y + 4, d - 6, d - 7, 2, inside);
        for (int a : new int[]{x+4, x+d-6}) box(a, y+1, 2, 1, mix(rim, LIGHT, .24));
    }

    private static void frame() {
        start(InventoryLayout.WIDTH, InventoryLayout.HEIGHT);
        int w = canvas.getWidth(), h = canvas.getHeight();
        cut(0, 0, w, h, 12, DARK);
        cut(2, 2, w - 4, h - 6, 11, BRONZE);
        cut(3, 3, w - 6, h - 9, 10, GOLD);
        cut(5, 5, w - 10, h - 13, 9, DARK);
        wood(8, 8, w - 16, h - 19, 0x95532B, 0x66371F);
        for (int y = 81; y < h - 12; y += 46) {
            box(9, y, w - 18, 2, 0x47261C);
            box(9, y + 2, w - 18, 1, 0xC0814B);
        }
        cut(11, 10, 722, 55, 6, DARK);
        cut(13, 12, 718, 51, 5, 0xBD7940);
        wood(15, 14, 714, 47, 0x61361F, 0x382018);
        for (int i = 0; i < 2; i++) {
            int y = i == 0 ? 17 : 57;
            for (int j = 22; j < 516; j += 8) box(j,y,4,1,0x95603A);
        }
        box(248, 36, 270, 2, BRONZE);
        for (int x : new int[]{273, 494}) gem(x, 36, 4);
        gem(384,36,9);
        recess(20, 72, 232, 356);
        recess(264, 72, 460, 250);
        recess(264, 330, 460, 98);
        box(280, 246, 428, 2, 0x241413);
        box(280, 248, 428, 1, 0x805034);
        box(483, 341, 2, 75, 0x1E1315);
        box(485, 341, 1, 75, BRONZE);
        for (int i = 0; i < 4; i++) {
            int sx = (i&1)==0 ? 1 : -1, sy = i < 2 ? 1 : -1;
            var old = g.getTransform();
            g.translate(sx == 1 ? 0 : w - 1, sy == 1 ? 0 : h - 2);
            g.scale(sx, sy);
            for (int j = 0; j < 26; j++) {
                int x = Math.max(1,12 - j);
                box(x,j+1,Math.max(0,29-j-x),1,DARK);
                box(x+1,j+1,Math.max(0,26-j-x),1,j<4?LIGHT:j<8?GOLD:BRONZE);
            }
            gem(12,12,6);
            g.setTransform(old);
        }
        for (int i = 0; i < 8; i++) {
            box(380 + i * 2, 376, 2, 5, GOLD);
            box(385 + i, 370 + i, 5, 2, LIGHT);
            box(385 + i, 385 - i, 5, 2, GOLD);
        }
    }

    private static void landscape() {
        var clip = g.getClip();
        g.setClip(28,108,216,218);
        for (int y = 0; y < 218; y++) {
            int col = mix(0x102338,0x408C8E, y/140.);
            box(28,108+y,216,1,col);
        }
        for (int i=0; i<105; i++)
            box(28+random.nextInt(216),109+random.nextInt(114),1+random.nextInt(2),1,0x8DDDCB);
        for (int layer=0; layer<3; layer++) {
            for (int x = 28; x < 244; x++) {
                double d = Math.abs(x-136)/108.;
                int y = (int)(249 + layer*23 - d*51 - 10*Math.sin(x*.087 + layer)
                        - 12*Math.sin(x*.033) + random.nextInt(3));
                box(x,y,1,327-y,new int[]{0x25566A,0x193E50,0x142E3B}[layer]);
                if (layer==2 && (x%13==0 || x%17==0)) {
                    int h = 12 + random.nextInt(35);
                    for (int j=0;j<h;j++) {
                        int n = (j/4)-(j%11==0?2:0);
                        box(x-n,y-h+j,n*2+1,1,0x102934);
                    }
                }
            }
        }
        for (int i=0; i<26; i++) {
            int d=(int)(71*Math.sqrt(1-Math.pow((i-13)/13.,2)));
            box(136-d,290+i,2*d,1,i<19 ? 0x0F1922:0x301E1B);
            if (d>5) box(136-d+4,290+i,2*d-8,1,i<17?0x51585A:i<20?0xC88C49:0x583828);
            if (d>9 && i<18) box(136-d+8,290+i,2*d-16,1,0x343338);
        }
        g.setClip(clip);
        box(28,326,216,2,BRONZE);
        box(28,328,216,2,DARK);
        for (int x : new int[]{36,235}) gem(x,90,4);
    }

    private static void slots() {
        for (int i = 0; i < InventoryLayout.SLOT_COUNT; i++) {
            var p = InventoryLayout.slot(i);
            boolean quick = i >= 36 && i < 45;
            boolean gear = (i >= 5 && i < 9) || i == 45;
            int edge = i==0 ? GOLD : gear ? 0xAC8958 : quick ? 0xC58846 : 0x835533;
            socket(2*p.x()+16, 2*p.y()+16, i==0 ? 26 : 21, edge,
                    gear ? 0x172935 : quick ? 0x352421 : 0x281C1C);
        }
    }

    public static void main(String[] args) throws Exception {
        Path path = Path.of(args[0]);
        frame();
        landscape();
        slots();
        save(path.resolve("inventory/panel.png"));
        if (args.length > 1) save(Path.of(args[1],"panel.png"));
        g.dispose();
        start(182,22);
        box(0,0,364,44,DARK);
        box(1,1,362,42,GOLD);
        wood(2,2,360,40,0x905834,0x502C20);
        for (int j = 0; j < 9; j++) socket(22 + j*40,22,19,0xA97746,0x352624);
        save(path.resolve("sprites/inventory/hotbar.png"));
        g.dispose();
        start(24,23);
        cut(0,0,48,46,6,DARK);
        cut(1,1,46,44,5,GOLD);
        cut(3,3,42,40,4,LIGHT);
        cut(5,5,38,36,3,BRONZE);
        g.setComposite(java.awt.AlphaComposite.Clear);
        cut(6,6,36,34,2,0);
        save(path.resolve("sprites/inventory/selected.png"));
        g.dispose();
    }
}
