package com.whtngml.subscription_cancel_guide.mask;

import com.whtngml.subscription_cancel_guide.domain.MaskKind;
import com.whtngml.subscription_cancel_guide.domain.MaskSource;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MaskRendererTest {

    private static final Color GRAY = new Color(0x9A, 0xA0, 0xA6);
    private final MaskRenderer renderer = new MaskRenderer();

    static byte[] solidJpeg(int width, int height, Color color) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(color);
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        var output = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", output);
        return output.toByteArray();
    }

    static BufferedImage decode(byte[] jpeg) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(jpeg));
    }

    static boolean near(int rgb, Color expected) {
        Color actual = new Color(rgb);
        return Math.abs(actual.getRed() - expected.getRed()) <= 12
                && Math.abs(actual.getGreen() - expected.getGreen()) <= 12
                && Math.abs(actual.getBlue() - expected.getBlue()) <= 12;
    }

    @Test
    void rendersGrayInsideOnly() throws IOException {
        byte[] source = solidJpeg(100, 80, Color.RED);
        BufferedImage result = decode(renderer.render(source,
                List.of(new MaskBox(16, 16, 32, 32, MaskKind.EMAIL, MaskSource.OCR, false))));
        assertThat(near(result.getRGB(32, 32), GRAY)).isTrue();
        assertThat(near(result.getRGB(80, 70), Color.RED)).isTrue();
    }

    static boolean near(int rgb, Color expected, int tolerance) {
        Color actual = new Color(rgb);
        return Math.abs(actual.getRed() - expected.getRed()) <= tolerance
                && Math.abs(actual.getGreen() - expected.getGreen()) <= tolerance
                && Math.abs(actual.getBlue() - expected.getBlue()) <= tolerance;
    }

    @Test
    void renderWithTargetDrawsBorderOutside() throws IOException {
        byte[] source = solidJpeg(200, 200, Color.WHITE);
        BufferedImage result = decode(renderer.renderWithTarget(source,
                List.of(new MaskBox(16, 16, 32, 32, MaskKind.EMAIL, MaskSource.OCR, false)),
                new MaskBox(96, 96, 48, 48, MaskKind.OTHER, MaskSource.ADMIN, false)));
        assertThat(near(result.getRGB(32, 32), GRAY)).isTrue();
        assertThat(near(result.getRGB(93, 120), MaskRenderer.TARGET, 24)).isTrue();
        assertThat(near(result.getRGB(120, 120), Color.WHITE, 24)).isTrue();
    }

    @Test
    void fullGrayKeepsSize() throws IOException {
        BufferedImage result = decode(renderer.fullGray(solidJpeg(100, 80, Color.RED)));
        assertThat(result.getWidth()).isEqualTo(100);
        assertThat(result.getHeight()).isEqualTo(80);
        assertThat(near(result.getRGB(5, 5), GRAY)).isTrue();
        assertThat(near(result.getRGB(95, 75), GRAY)).isTrue();
    }

    @Test
    void cropAddsTwelvePixels() throws IOException {
        byte[] source = solidJpeg(100, 80, Color.RED);
        BufferedImage middle = decode(renderer.crop(source, new MaskBox(40, 30, 10, 10, MaskKind.NAME, MaskSource.AI, false)));
        assertThat(middle.getWidth()).isEqualTo(34);
        assertThat(middle.getHeight()).isEqualTo(34);
        BufferedImage corner = decode(renderer.crop(source, new MaskBox(0, 0, 10, 10, MaskKind.NAME, MaskSource.AI, false)));
        assertThat(corner.getWidth()).isEqualTo(22);
        assertThat(corner.getHeight()).isEqualTo(22);
        assertThat(renderer.size(source)).isEqualTo(new java.awt.Dimension(100, 80));
    }
}
