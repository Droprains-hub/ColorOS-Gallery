package com.oplus.gallery.mod;

import static androidx.exifinterface.media.ExifInterface.*;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import androidx.exifinterface.media.ExifInterface;

import java.io.IOException;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

final class PhotoExif {
    private static final DateTimeFormatter EXIF_TIME = dateFormat("uuuu:MM:dd HH:mm:ss");
    private static final DateTimeFormatter DISPLAY_TIME = dateFormat("uuuu-MM-dd HH:mm:ss");
    private static final byte[] UNICODE = {'U', 'N', 'I', 'C', 'O', 'D', 'E', 0};
    private static final String[] GPS_TAGS = {
            TAG_GPS_LATITUDE, TAG_GPS_LATITUDE_REF, TAG_GPS_LONGITUDE, TAG_GPS_LONGITUDE_REF
    };
    private static final String[] COPY_TAGS = {
            TAG_MAKE, TAG_MODEL, TAG_LENS_MAKE, TAG_LENS_MODEL, TAG_LENS_SPECIFICATION,
            TAG_ARTIST, TAG_COPYRIGHT, TAG_IMAGE_DESCRIPTION, TAG_SOFTWARE, TAG_USER_COMMENT,
            TAG_DATETIME, TAG_DATETIME_ORIGINAL, TAG_DATETIME_DIGITIZED,
            TAG_OFFSET_TIME, TAG_OFFSET_TIME_ORIGINAL, TAG_OFFSET_TIME_DIGITIZED,
            TAG_SUBSEC_TIME, TAG_SUBSEC_TIME_ORIGINAL, TAG_SUBSEC_TIME_DIGITIZED,
            TAG_EXPOSURE_TIME, TAG_F_NUMBER, TAG_APERTURE_VALUE, TAG_SHUTTER_SPEED_VALUE,
            TAG_EXPOSURE_BIAS_VALUE, TAG_EXPOSURE_PROGRAM, TAG_EXPOSURE_MODE,
            TAG_PHOTOGRAPHIC_SENSITIVITY, TAG_SENSITIVITY_TYPE, TAG_ISO_SPEED, TAG_STANDARD_OUTPUT_SENSITIVITY,
            TAG_FOCAL_LENGTH, TAG_FOCAL_LENGTH_IN_35MM_FILM, TAG_FLASH, TAG_WHITE_BALANCE, TAG_METERING_MODE,
            TAG_GPS_LATITUDE, TAG_GPS_LATITUDE_REF, TAG_GPS_LONGITUDE, TAG_GPS_LONGITUDE_REF,
            TAG_GPS_VERSION_ID, TAG_GPS_ALTITUDE, TAG_GPS_ALTITUDE_REF, TAG_GPS_TIMESTAMP, TAG_GPS_DATESTAMP,
            TAG_GPS_IMG_DIRECTION, TAG_GPS_IMG_DIRECTION_REF, TAG_GPS_MAP_DATUM
    };

    enum Tag {
        LAT("纬度", TAG_GPS_LATITUDE), LON("经度", TAG_GPS_LONGITUDE),
        PLACE("地点", TAG_GPS_AREA_INFORMATION), TIME("拍摄时间", TAG_DATETIME_ORIGINAL),
        ISO("ISO", TAG_PHOTOGRAPHIC_SENSITIVITY), MAKE("厂商", TAG_MAKE),
        MODEL("型号", TAG_MODEL), LENS("镜头", TAG_LENS_MODEL);

        final String label;
        final String key;

        Tag(String label, String key) { this.label = label; this.key = key; }

        String normalize(String input) {
            String value = input.trim();
            if (value.isEmpty()) return null;
            return switch (this) {
                case LAT, LON -> {
                    double bound = this == LAT ? 90 : 180;
                    double angle;
                    try { angle = Double.parseDouble(value); }
                    catch (NumberFormatException error) { angle = Double.NaN; }
                    if (!Double.isFinite(angle) || Math.abs(angle) > bound) {
                        throw new IllegalArgumentException(label + "须在 -" + (int) bound + " 至 " + (int) bound + " 之间");
                    }
                    yield formatAngle(angle);
                }
                case TIME -> {
                    try { yield DISPLAY_TIME.format(LocalDateTime.parse(value, DISPLAY_TIME)); }
                    catch (DateTimeParseException error) {
                        throw new IllegalArgumentException("请输入有效时间，格式为 YYYY-MM-DD HH:mm:ss");
                    }
                }
                case ISO -> {
                    int iso;
                    try { iso = Integer.parseInt(value); }
                    catch (NumberFormatException error) { iso = 0; }
                    if (iso < 1 || iso > 65535) throw new IllegalArgumentException("ISO 须为 1 至 65535 的整数");
                    yield Integer.toString(iso);
                }
                case PLACE -> value;
                default -> {
                    if (!StandardCharsets.US_ASCII.newEncoder().canEncode(value)) {
                        throw new IllegalArgumentException(label + "的 EXIF 字段只支持 ASCII 字符");
                    }
                    yield value;
                }
            };
        }
    }

    static boolean writableMime(String mime) {
        return "image/jpeg".equals(mime) || "image/png".equals(mime) || "image/webp".equals(mime);
    }

    static String[] read(ContentResolver resolver, Uri uri) throws IOException {
        try (ParcelFileDescriptor fd = PhotoFiles.descriptor(resolver, PhotoFiles.original(uri), "r")) {
            return values(new ExifInterface(fd.getFileDescriptor()));
        }
    }

    static String[] values(ExifInterface exif) {
        String[] values = new String[Tag.values().length];
        double[] coords = exif.getLatLong();
        if (coords != null) {
            values[Tag.LAT.ordinal()] = formatAngle(coords[0]);
            values[Tag.LON.ordinal()] = formatAngle(coords[1]);
        }
        for (Tag tag : Tag.values()) {
            if (tag == Tag.LAT || tag == Tag.LON) continue;
            String value = tag == Tag.PLACE ? readPlace(exif) : exif.getAttribute(tag.key);
            if (tag == Tag.TIME && value != null) {
                try { value = DISPLAY_TIME.format(LocalDateTime.parse(value, EXIF_TIME)); }
                catch (DateTimeParseException ignored) { /* Show the stored value. */ }
            }
            values[tag.ordinal()] = value == null || value.isEmpty() ? null : value;
        }
        return values;
    }

    static String[] save(Context context, Uri uri, String[] original, String[] edited) throws Exception {
        ContentResolver resolver = context.getContentResolver();
        PhotoFiles.checkWritable(resolver, uri);
        File backup = PhotoFiles.checkpoint(context, uri);
        boolean keepBackup = false;
        try {
            if (!Arrays.equals(original, values(new ExifInterface(backup.getAbsolutePath())))) {
                throw new IOException("元数据已在其他位置更改，请重新打开编辑器");
            }
            PhotoFiles.verifyBytes(resolver, uri, backup, "原图片在编辑期间发生了变化，请重试");
            boolean saving = false;
            try {
                try (ParcelFileDescriptor fd = PhotoFiles.descriptor(resolver, uri, "rw")) {
                    ExifInterface exif = new ExifInterface(fd.getFileDescriptor());
                    apply(exif, original, edited);
                    saving = true;
                    exif.saveAttributes();
                    fd.getFileDescriptor().sync();
                }
                String[] verified = read(resolver, uri);
                for (Tag tag : Tag.values()) {
                    int index = tag.ordinal();
                    if (!matches(tag, edited[index], verified[index])) throw new IOException(tag.label + "写入后回读不一致");
                }
                PhotoFiles.refresh(context, uri, PhotoFiles.entry(resolver, uri));
                return verified;
            } catch (Exception error) {
                if (!saving) throw error;
                Exception failure = PhotoFiles.rollback(resolver, uri, null, backup, error);
                keepBackup = failure instanceof PhotoFiles.RecoveryException;
                throw failure;
            }
        } finally {
            if (!keepBackup) backup.delete();
        }
    }

    static void validateCoordinates(String[] original, String[] edited) {
        int latitude = Tag.LAT.ordinal();
        int longitude = Tag.LON.ordinal();
        if ((edited[latitude] == null) != (edited[longitude] == null)
                && (!Objects.equals(original[latitude], edited[latitude])
                    || !Objects.equals(original[longitude], edited[longitude]))) {
            throw new IllegalArgumentException("纬度和经度需要同时填写或同时清空");
        }
    }

    private static void apply(ExifInterface exif, String[] original, String[] edited) throws Exception {
        if (!Objects.equals(original[0], edited[0]) || !Objects.equals(original[1], edited[1])) {
            if (edited[0] == null) {
                for (String tag : GPS_TAGS) exif.setAttribute(tag, null);
            } else {
                exif.setLatLong(Double.parseDouble(edited[0]), Double.parseDouble(edited[1]));
            }
        }
        for (Tag tag : Tag.values()) {
            int i = tag.ordinal();
            if (tag == Tag.LAT || tag == Tag.LON || Objects.equals(original[i], edited[i])) continue;
            String value = edited[i];
            if (tag == Tag.PLACE && value != null) {
                byte[] encoded = value.getBytes(exifOrder(exif) == ByteOrder.BIG_ENDIAN
                        ? StandardCharsets.UTF_16BE : StandardCharsets.UTF_16LE);
                byte[] data = Arrays.copyOf(UNICODE, UNICODE.length + encoded.length);
                System.arraycopy(encoded, 0, data, UNICODE.length, encoded.length);
                setGpsBytes(exif, tag.key, data);
            } else {
                if (tag == Tag.TIME) {
                    if (value != null) value = EXIF_TIME.format(LocalDateTime.parse(value, DISPLAY_TIME));
                    exif.setAttribute(TAG_SUBSEC_TIME_ORIGINAL, null);
                }
                exif.setAttribute(tag.key, value);
            }
        }
    }

    private static boolean matches(Tag tag, String expected, String actual) {
        if (Objects.equals(expected, actual)) return true;
        if (expected == null || actual == null || (tag != Tag.LAT && tag != Tag.LON)) return false;
        return Math.abs(Double.parseDouble(expected) - Double.parseDouble(actual)) < 0.000001;
    }

    static void copy(ExifInterface source, ExifInterface dest, int width, int height) throws Exception {
        for (String tag : COPY_TAGS) {
            String value = source.getAttribute(tag);
            if (value != null) dest.setAttribute(tag, value);
        }
        for (String tag : new String[]{TAG_GPS_AREA_INFORMATION, TAG_GPS_PROCESSING_METHOD}) {
            byte[] raw = source.getAttributeBytes(tag);
            if (raw != null && raw.length > 0) {
                if (hasUnicodePrefix(raw) && exifOrder(source) != exifOrder(dest)) {
                    raw = raw.clone();
                    for (int i = UNICODE.length; i + 1 < raw.length; i += 2) {
                        byte original = raw[i];
                        raw[i] = raw[i + 1];
                        raw[i + 1] = original;
                    }
                }
                setGpsBytes(dest, tag, raw);
            }
        }
        // ImageDecoder has already applied the original orientation to the pixels.
        dest.setAttribute(TAG_ORIENTATION, "1");
        dest.setAttribute(TAG_IMAGE_WIDTH, Integer.toString(width));
        dest.setAttribute(TAG_IMAGE_LENGTH, Integer.toString(height));
        dest.setAttribute(TAG_PIXEL_X_DIMENSION, Integer.toString(width));
        dest.setAttribute(TAG_PIXEL_Y_DIMENSION, Integer.toString(height));
        dest.saveAttributes();
    }

    private static String readPlace(ExifInterface exif) {
        byte[] data = exif.getAttributeBytes(TAG_GPS_AREA_INFORMATION);
        if (hasUnicodePrefix(data)) {
            try {
                return new String(data, UNICODE.length, data.length - UNICODE.length,
                        exifOrder(exif) == ByteOrder.BIG_ENDIAN ? StandardCharsets.UTF_16BE : StandardCharsets.UTF_16LE)
                        .replace("\u0000", "");
            } catch (ReflectiveOperationException ignored) { /* Fall through to ExifInterface's decoder. */ }
        }
        return exif.getAttribute(TAG_GPS_AREA_INFORMATION);
    }

    private static boolean hasUnicodePrefix(byte[] data) {
        return data != null && data.length >= UNICODE.length && Arrays.equals(data, 0, UNICODE.length,
                UNICODE, 0, UNICODE.length);
    }

    private static ByteOrder exifOrder(ExifInterface exif) throws ReflectiveOperationException {
        Field order = ExifInterface.class.getDeclaredField("mExifByteOrder");
        order.setAccessible(true);
        return (ByteOrder) order.get(exif);
    }

    @SuppressWarnings("unchecked")
    private static void setGpsBytes(ExifInterface exif, String tag, byte[] bytes) throws ReflectiveOperationException {
        // This bundled ExifInterface exposes a string setter but no setter for EXIF UNDEFINED bytes.
        Field attributes = ExifInterface.class.getDeclaredField("mAttributes");
        attributes.setAccessible(true);
        Map<String, Object>[] maps = (Map<String, Object>[]) attributes.get(exif);
        Class<?> type = Class.forName("androidx.exifinterface.media.ExifInterface$ExifAttribute");
        Constructor<?> constructor = type.getDeclaredConstructor(int.class, int.class, byte[].class);
        constructor.setAccessible(true);
        maps[2].put(tag, constructor.newInstance(7, bytes.length, bytes));
    }

    private static String formatAngle(double angle) {
        return String.format(Locale.ROOT, "%.6f", angle == 0 ? 0 : angle);
    }

    private static DateTimeFormatter dateFormat(String pattern) {
        return DateTimeFormatter.ofPattern(pattern, Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    }
}
