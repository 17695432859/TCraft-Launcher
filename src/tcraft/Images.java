package tcraft;

import javafx.scene.image.Image;

import java.io.ByteArrayInputStream;

// Shared bounded decoding for small icons found inside jar/zip files.
final class Images {

    private Images() {
    }

    static Image thumbnail(byte[] data, long maxBytes, int maxSide) {
        if (data == null || data.length == 0 || data.length > maxBytes) return null;
        if (ImageSafety.tooLarge(data)) return null;
        int width = maxSide;
        int height = maxSide;
        long[] size = ImageSafety.sizeOf(data);
        if (size != null && size[0] > 0 && size[1] > 0) {
            double scale = Math.min(1.0, (double) maxSide / Math.max(size[0], size[1]));
            width = Math.max(1, (int) Math.round(size[0] * scale));
            height = Math.max(1, (int) Math.round(size[1] * scale));
        }
        try (ByteArrayInputStream in = new ByteArrayInputStream(data)) {
            Image image = new Image(in, width, height, true, true);
            return image.isError() || image.getWidth() <= 0 || image.getHeight() <= 0 ? null : image;
        } catch (Exception e) {
            return null;
        }
    }
}
