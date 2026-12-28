import java.io.File;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.imageio.ImageIO;

/** Hash the exact decoded board rectangle, excluding the engine evaluation outside it. */
class BoardPixels {
    public static void main(String[] args) throws Exception {
        for (int i = 0; i < args.length; i += 5) {
            var image = ImageIO.read(new File(args[i]));
            int left = Integer.parseInt(args[i + 1]), top = Integer.parseInt(args[i + 2]);
            int right = Integer.parseInt(args[i + 3]), bottom = Integer.parseInt(args[i + 4]);
            var digest = MessageDigest.getInstance("SHA-256");
            var row = ByteBuffer.allocate((right - left) * 4);
            for (int y = top; y < bottom; y++) {
                row.clear();
                for (int x = left; x < right; x++) row.putInt(image.getRGB(x, y));
                digest.update(row.array());
            }
            System.out.println(HexFormat.of().formatHex(digest.digest()));
        }
    }
}
