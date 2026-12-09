package com.whtngml.subscription_cancel_guide.mask;

import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * 원본 캡처에 회색 네모를 칠한 새 JPEG를 만든다. 그림 안에 글씨는 쓰지 않는다
 * (운영 서버 Java에는 한국어 글꼴이 없을 수 있다). 원본 바이트는 바꾸지 않는다.
 */
@Component
public class MaskRenderer {
    public static final Color GRAY = new Color(0x9A, 0xA0, 0xA6);
    static final int CROP_PAD = 12;

    public byte[] render(byte[] jpeg, List<MaskBox> boxes) {
        BufferedImage image = copy(decode(jpeg));
        var graphics = image.createGraphics();
        try {
            graphics.setColor(GRAY);
            for (MaskBox box : boxes) {
                graphics.fillRect(box.x(), box.y(), box.width(), box.height());
            }
        } finally {
            graphics.dispose();
        }
        return encode(image);
    }

    public byte[] fullGray(byte[] jpeg) {
        BufferedImage source = decode(jpeg);
        BufferedImage image = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
            graphics.setColor(GRAY);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        } finally {
            graphics.dispose();
        }
        return encode(image);
    }

    /** 네모를 사방 12px 넓혀(그림 안으로 자름) 잘라낸다. "개인정보 아님 확인"에서 그 부분만 다시 볼 때 쓴다 */
    public byte[] crop(byte[] jpeg, MaskBox box) {
        BufferedImage source = decode(jpeg);
        MaskBox area = MaskBoxes.pad(box, CROP_PAD, source.getWidth(), source.getHeight());
        if (area.width() < 1 || area.height() < 1) {
            throw new IllegalStateException("잘라낼 곳이 그림 밖이에요.");
        }
        return encode(copy(source.getSubimage(area.x(), area.y(), area.width(), area.height())));
    }

    public Dimension size(byte[] jpeg) {
        BufferedImage image = decode(jpeg);
        return new Dimension(image.getWidth(), image.getHeight());
    }

    private BufferedImage decode(byte[] jpeg) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(jpeg));
            if (image == null) throw new IllegalStateException("캡처를 읽을 수 없어요.");
            return image;
        } catch (IOException e) {
            throw new IllegalStateException("캡처를 읽을 수 없어요.", e);
        }
    }

    private BufferedImage copy(BufferedImage source) {
        BufferedImage image = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
            graphics.drawImage(source, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private byte[] encode(BufferedImage image) {
        try {
            var output = new ByteArrayOutputStream();
            if (!ImageIO.write(image, "jpeg", output)) throw new IllegalStateException("JPEG를 만들 수 없어요.");
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("JPEG를 만들 수 없어요.", e);
        }
    }
}
