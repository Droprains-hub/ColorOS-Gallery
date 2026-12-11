package com.oplus.gallery.mod;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.util.Log;

import androidx.exifinterface.media.ExifInterface;
import androidx.heifwriter.AvifWriter;
import androidx.heifwriter.HeifWriter;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class PhotoConversion {
    enum Format {
        PNG("image/png", "png", Bitmap.CompressFormat.PNG),
        JPG("image/jpeg", "jpg", Bitmap.CompressFormat.JPEG),
        JPEG("image/jpeg", "jpeg", Bitmap.CompressFormat.JPEG),
        WEBP("image/webp", "webp", Bitmap.CompressFormat.WEBP_LOSSLESS),
        HEIC("image/heic", "heic", null),
        AVIF("image/avif", "avif", null);

        final String mime;
        final String extension;
        final Bitmap.CompressFormat bitmapFormat;

        Format(String mime, String extension, Bitmap.CompressFormat bitmapFormat) {
            this.mime = mime;
            this.extension = extension;
            this.bitmapFormat = bitmapFormat;
        }

        boolean matches(String mimeType) {
            return mime.equals(mimeType) || (this == HEIC && "image/heif".equals(mimeType));
        }
    }

    private static List<Format> supported;

    static List<Format> supportedFormats(Context context) throws Exception {
        if (supported != null) return supported;
        List<Format> result = new ArrayList<>();
        Bitmap probe = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        File file = File.createTempFile("codec-", ".tmp", context.getCacheDir());
        try {
            for (Format format : Format.values()) {
                try {
                    encode(format, probe, file, null);
                    Bitmap decoded = decode(file, format, false);
                    decoded.recycle();
                    result.add(format);
                } catch (Exception | LinkageError error) {
                    Log.i("GalleryPhotoTools", "Codec probe unavailable for " + format, error);
                }
            }
        } finally {
            file.delete();
            probe.recycle();
        }
        supported = List.copyOf(result);
        return supported;
    }

    static String convert(Context context, Uri uri, Format format, boolean replace) throws Exception {
        ContentResolver resolver = context.getContentResolver();
        PhotoFiles.Entry before = PhotoFiles.entry(resolver, uri);
        if (replace) {
            if (!PhotoFiles.inMediaStore(uri) || before.name() == null || before.mime() == null) {
                throw new IOException("图片来源不支持在原 URI 上更新 MIME 和扩展名");
            }
            PhotoFiles.checkWritable(resolver, uri);
        }
        File encoded = File.createTempFile("converted-", "." + format.extension, context.getCacheDir());
        File backup = null;
        boolean keepBackup = false;
        try {
            backup = PhotoFiles.checkpoint(context, uri);
            createOutput(context, backup, encoded, format);
            if (!replace) return PhotoFiles.saveAs(context, encoded, format.extension, format.mime);
            PhotoFiles.Entry after = PhotoFiles.replace(resolver, uri, before, backup, encoded, format.extension, format.mime);
            PhotoFiles.refresh(context, uri, after);
            return after.location(uri);
        } catch (PhotoFiles.RecoveryException error) {
            keepBackup = true;
            throw error;
        } finally {
            encoded.delete();
            if (backup != null && !keepBackup) backup.delete();
        }
    }

    private static void createOutput(Context context, File source, File output, Format format) throws Exception {
        Bitmap bitmap = decode(source, null, true);
        try {
            ExifInterface original = new ExifInterface(source.getAbsolutePath());
            if (format.bitmapFormat == null) {
                byte[] exif = exifBlock(context, original, bitmap.getWidth(), bitmap.getHeight());
                encode(format, bitmap, output, exif);
            } else {
                encode(format, bitmap, output, null);
                PhotoExif.copy(original, new ExifInterface(output.getAbsolutePath()), bitmap.getWidth(), bitmap.getHeight());
            }
            Bitmap verified = decode(output, format, false);
            try {
                if (verified.getWidth() != bitmap.getWidth() || verified.getHeight() != bitmap.getHeight()) {
                    throw new IOException("转换后图片尺寸回读不一致");
                }
            } finally {
                verified.recycle();
            }
        } finally {
            bitmap.recycle();
        }
    }

    private static Bitmap decode(File file, Format expected, boolean rejectAnimation) throws IOException {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file), (decoder, info, source) -> {
            if (expected != null && !expected.matches(info.getMimeType())) {
                throw new IllegalArgumentException("设备回读格式为 " + info.getMimeType() + "，目标为 " + expected);
            }
            if (rejectAnimation && info.isAnimated()) throw new IllegalArgumentException("此转换仅支持静态图片");
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
    }

    private static void encode(Format format, Bitmap bitmap, File file, byte[] exif) throws Exception {
        if (format.bitmapFormat != null) {
            try (FileOutputStream output = new FileOutputStream(file)) {
                if (!bitmap.compress(format.bitmapFormat, 95, output)) throw new IOException(format + " 编码失败");
            }
        } else if (format == Format.HEIC) {
            try (HeifWriter writer = new HeifWriter.Builder(file.getAbsolutePath(), bitmap.getWidth(), bitmap.getHeight(),
                    HeifWriter.INPUT_MODE_BITMAP).setQuality(95).build()) {
                writer.start();
                if (exif != null) writer.addExifData(0, exif, 0, exif.length);
                writer.addBitmap(bitmap);
                writer.stop(15000);
            }
        } else {
            try (AvifWriter writer = new AvifWriter.Builder(file.getAbsolutePath(), bitmap.getWidth(), bitmap.getHeight(),
                    AvifWriter.INPUT_MODE_BITMAP).setQuality(95).build()) {
                writer.start();
                if (exif != null) writer.addExifData(0, exif, 0, exif.length);
                writer.addBitmap(bitmap);
                writer.stop(15000);
            }
        }
    }

    private static byte[] exifBlock(Context context, ExifInterface source, int width, int height) throws Exception {
        File jpeg = File.createTempFile("exif-", ".jpg", context.getCacheDir());
        Bitmap carrier = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        try {
            encode(Format.JPG, carrier, jpeg, null);
            PhotoExif.copy(source, new ExifInterface(jpeg.getAbsolutePath()), width, height);
            try (DataInputStream jpegData = new DataInputStream(new FileInputStream(jpeg))) {
                if (jpegData.readUnsignedShort() != 0xffd8) throw new IOException("无法创建 EXIF 数据块");
                for (;;) {
                    int marker = jpegData.readUnsignedShort();
                    if (marker == 0xffda || marker == 0xffd9) break;
                    byte[] payload = new byte[jpegData.readUnsignedShort() - 2];
                    jpegData.readFully(payload);
                    if (marker == 0xffe1 && payload.length >= 6 && payload[0] == 'E' && payload[1] == 'x'
                            && payload[2] == 'i' && payload[3] == 'f' && payload[4] == 0 && payload[5] == 0) {
                        return payload;
                    }
                }
                throw new IOException("无法提取转换后的 EXIF 数据块");
            }
        } finally {
            carrier.recycle();
            jpeg.delete();
        }
    }
}
