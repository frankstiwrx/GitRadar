import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Gera o ícone do GitRadar (mesmo desenho do logotipo da interface): packaging/gitradar.ico com várias
 * resoluções e PNGs usados pela janela. Uso: java packaging/IconGenerator.java
 */
public class IconGenerator {

    static BufferedImage draw(int s) {
        BufferedImage img = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setColor(new Color(0x0D1117));
        g.fill(new RoundRectangle2D.Double(0, 0, s, s, s * 0.22, s * 0.22));
        double c = s / 2.0;
        float stroke = Math.max(1f, s * 0.045f);
        g.setStroke(new BasicStroke(stroke));
        g.setColor(new Color(0x4A5361));
        double ro = s * 0.40, rm = s * 0.26;
        g.draw(new Ellipse2D.Double(c - ro, c - ro, ro * 2, ro * 2));
        g.draw(new Ellipse2D.Double(c - rm, c - rm, rm * 2, rm * 2));
        g.setColor(new Color(0x3F, 0xB9, 0x50, 90));
        g.fill(new Arc2D.Double(c - ro, c - ro, ro * 2, ro * 2, 20, 70, Arc2D.PIE));
        g.setColor(new Color(0x3FB950));
        double d = s * 0.065;
        g.fill(new Ellipse2D.Double(c + s * 0.17 - d, c - s * 0.15 - d, d * 2, d * 2));
        g.setColor(new Color(0x58A6FF));
        double k = s * 0.05;
        g.fill(new Ellipse2D.Double(c - k, c - k, k * 2, k * 2));
        g.dispose();
        return img;
    }

    static byte[] png(BufferedImage img) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bos);
        return bos.toByteArray();
    }

    public static void main(String[] args) throws Exception {
        int[] sizes = {16, 24, 32, 48, 64, 128, 256};
        byte[][] pngs = new byte[sizes.length][];
        for (int i = 0; i < sizes.length; i++) pngs[i] = png(draw(sizes[i]));
        ByteBuffer b = ByteBuffer.allocate(6 + 16 * sizes.length + java.util.Arrays.stream(pngs).mapToInt(p -> p.length).sum()).order(ByteOrder.LITTLE_ENDIAN);
        b.putShort((short) 0).putShort((short) 1).putShort((short) sizes.length);
        int offset = 6 + 16 * sizes.length;
        for (int i = 0; i < sizes.length; i++) {
            b.put((byte) (sizes[i] == 256 ? 0 : sizes[i])).put((byte) (sizes[i] == 256 ? 0 : sizes[i])).put((byte) 0).put((byte) 0)
                    .putShort((short) 1).putShort((short) 32).putInt(pngs[i].length).putInt(offset);
            offset += pngs[i].length;
        }
        for (byte[] p : pngs) b.put(p);
        Files.write(Path.of("packaging/gitradar.ico"), b.array());
        Files.createDirectories(Path.of("src/main/resources/icons"));
        Files.write(Path.of("src/main/resources/icons/gitradar-256.png"), pngs[6]);
        Files.write(Path.of("src/main/resources/icons/gitradar-64.png"), pngs[4]);
        Files.write(Path.of("src/main/resources/icons/gitradar-32.png"), pngs[2]);
        System.out.println("Ícones gerados.");
    }
}
