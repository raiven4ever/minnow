import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Compare decoded PNG pixels without depending on encoding, timestamps or PNG metadata. */
public class CompareScreens {
    private static int distance(int a, int b) {
        int max = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            max = Math.max(max, Math.abs(((a >>> shift) & 255) - ((b >>> shift) & 255)));
        }
        return max;
    }

    public static void main(String[] args) throws Exception {
        boolean success = true;
        for (int i = 2; i < args.length; i++) {
            String name = args[i];
            BufferedImage reference = ImageIO.read(new File(args[0], name));
            File candidate = new File(args[1], name);
            BufferedImage actual = candidate.isFile() ? ImageIO.read(candidate) : null;
            int width = reference.getWidth();
            int height = reference.getHeight();
            if (actual == null || width != actual.getWidth() || height != actual.getHeight()) {
                System.out.println("[FAIL] " + name + " missing or wrong size");
                success = false;
                continue;
            }
            boolean phone = name.startsWith("android/");
            int first = phone ? height * 4 / 100 : 0;
            long changed = 0;
            for (int y = first; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    if (distance(reference.getRGB(x, y), actual.getRGB(x, y)) > 8) changed++;
                }
            }
            double fraction = (double) changed / (width * (height - first));
            boolean passed = fraction <= 0.0005;
            System.out.printf("[%s] %s  %.4f%% pixels changed%n", passed ? "PASS" : "FAIL", name, 100 * fraction);
            success &= passed;
        }
        if (!success) System.exit(1);
    }
}
