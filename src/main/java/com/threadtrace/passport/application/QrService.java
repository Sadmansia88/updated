package com.threadtrace.passport.application;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.threadtrace.config.TtProperties;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** FR7: the QR code printed on the garment points at the public passport page. */
@Component
public class QrService {
    private final TtProperties props;

    public QrService(TtProperties props) {
        this.props = props;
    }

    public String publicUrl(String key) {
        return props.publicBaseUrl() + "/p/" + key;
    }

    public byte[] png(String key, int size) {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(publicUrl(key), BarcodeFormat.QR_CODE, size, size);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return out.toByteArray();
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("Cannot render QR code", e);
        }
    }
}
