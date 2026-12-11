package com.oplus.gallery.mod;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;

final class PhotoFiles {
    static final String OUTPUT_DIR = "Pictures/FormatConvert/";
    private static final Uri OUTPUT = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
    private static final DateTimeFormatter FILENAME = DateTimeFormatter.ofPattern("'IMG_'uuuuMMdd_HHmmss", Locale.ROOT);

    record Entry(String name, String mime, String relativePath, String path) {
        String location(Uri uri) {
            if (path != null && !path.isEmpty()) return path;
            if (relativePath != null && name != null) return relativePath + name;
            return uri.toString();
        }
    }

    static boolean inMediaStore(Uri uri) {
        return "content".equals(uri.getScheme()) && "media".equals(uri.getAuthority());
    }

    static Entry entry(ContentResolver resolver, Uri uri) throws IOException {
        if (!inMediaStore(uri)) {
            return new Entry(uri.getLastPathSegment(), resolver.getType(uri), null, null);
        }
        try (Cursor cursor = resolver.query(uri, new String[]{"_display_name", "mime_type", "relative_path", "_data"},
                null, null, null)) {
            if (cursor == null || !cursor.moveToFirst()) throw new IOException("媒体库中找不到原图片");
            return new Entry(cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3));
        }
    }

    static Uri original(Uri uri) {
        return inMediaStore(uri) ? MediaStore.setRequireOriginal(uri) : uri;
    }

    static ParcelFileDescriptor descriptor(ContentResolver resolver, Uri uri, String mode) throws IOException {
        ParcelFileDescriptor fd = resolver.openFileDescriptor(uri, mode);
        if (fd == null) throw new IOException("无法打开图片文件（" + mode + "）");
        return fd;
    }

    static void checkWritable(ContentResolver resolver, Uri uri) throws Exception {
        try (ParcelFileDescriptor fd = descriptor(resolver, uri, "rw")) {
            Os.lseek(fd.getFileDescriptor(), 0, OsConstants.SEEK_SET);
        }
    }

    static File checkpoint(Context context, Uri uri) throws Exception {
        File file = File.createTempFile("原图-", ".bak", context.getFilesDir());
        try (ParcelFileDescriptor fd = descriptor(context.getContentResolver(), original(uri), "r");
             InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(fd);
             FileOutputStream out = new FileOutputStream(file)) {
            in.transferTo(out);
            out.getFD().sync();
            if (file.length() == 0) throw new IOException("原图片为空");
            return file;
        } catch (Exception error) {
            file.delete();
            throw error;
        }
    }

    static void write(ContentResolver resolver, Uri uri, File file) throws Exception {
        try (InputStream in = new FileInputStream(file);
             ParcelFileDescriptor fd = descriptor(resolver, uri, "rw");
             FileOutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(fd)) {
            Os.lseek(fd.getFileDescriptor(), 0, OsConstants.SEEK_SET);
            long size = in.transferTo(out);
            Os.ftruncate(fd.getFileDescriptor(), size);
            out.getFD().sync();
        }
    }

    private static byte[] digest(InputStream data) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (DigestInputStream stream = new DigestInputStream(data, digest)) {
            byte[] buffer = new byte[65536];
            while (stream.read(buffer) != -1) { /* Update digest. */ }
        }
        return digest.digest();
    }

    static void verifyBytes(ContentResolver resolver, Uri uri, File file, String failure) throws Exception {
        byte[] expected = digest(new FileInputStream(file));
        try (ParcelFileDescriptor fd = descriptor(resolver, original(uri), "r")) {
            if (!Arrays.equals(expected, digest(new ParcelFileDescriptor.AutoCloseInputStream(fd)))) {
                throw new IOException(failure);
            }
        }
    }

    private static void setNameAndType(ContentResolver resolver, Uri uri, String name, String mime) throws IOException {
        ContentValues values = new ContentValues();
        values.put("_display_name", name);
        values.put("mime_type", mime);
        if (resolver.update(uri, values, null, null) != 1) throw new IOException("无法更新文件名和 MIME");
        Entry current = entry(resolver, uri);
        if (!name.equals(current.name) || !mime.equals(current.mime)) {
            throw new IOException("媒体库未保留请求的文件名或 MIME（" + current.name + "，" + current.mime + "）");
        }
    }

    static Entry replace(ContentResolver resolver, Uri uri, Entry before, File backup, File encoded,
                         String extension, String mime) throws Exception {
        String oldName = before.name;
        int dot = oldName.lastIndexOf('.');
        String newName = (dot > 0 ? oldName.substring(0, dot) : oldName) + "." + extension;
        if (!before.equals(entry(resolver, uri))) throw new IOException("原图片位置已发生变化，请重试");
        verifyBytes(resolver, uri, backup, "原图片在转换期间发生了变化，请重试");
        if (!newName.equalsIgnoreCase(oldName)) ensureDestinationFree(resolver, uri, before, newName);
        boolean writing = false;
        try {
            if (!newName.equals(oldName) || !mime.equals(before.mime)) setNameAndType(resolver, uri, newName, mime);
            writing = true;
            write(resolver, uri, encoded);
            verifyBytes(resolver, uri, encoded, "原 URI 的内容回读不一致");
            return entry(resolver, uri);
        } catch (Exception error) {
            if (!writing && isUnchanged(resolver, uri, before, backup)) throw error;
            throw rollback(resolver, uri, before, backup, error);
        }
    }

    private static void ensureDestinationFree(ContentResolver resolver, Uri uri, Entry before, String name) throws IOException {
        if (before.path != null && new File(new File(before.path).getParentFile(), name).exists()) {
            throw new IOException("目标目录已有同名图片，已保留原图");
        }
        if (before.relativePath == null) return;
        Uri files = MediaStore.Files.getContentUri(MediaStore.getVolumeName(uri));
        try (Cursor cursor = resolver.query(files, new String[]{"_id"}, "relative_path=? AND _display_name=?",
                new String[]{before.relativePath, name}, null)) {
            if (cursor != null && cursor.moveToFirst()) throw new IOException("目标目录已有同名文件，已保留原图");
        }
    }

    private static boolean isUnchanged(ContentResolver resolver, Uri uri, Entry before, File backup) {
        try {
            if (!before.equals(entry(resolver, uri))) return false;
            verifyBytes(resolver, uri, backup, "原图内容发生了变化");
            return true;
        } catch (Exception error) {
            return false;
        }
    }

    static Exception rollback(ContentResolver resolver, Uri uri, Entry before, File backup, Exception error) {
        try {
            if (before != null) {
                Entry current = entry(resolver, uri);
                if (!Objects.equals(before.name, current.name) || !Objects.equals(before.mime, current.mime)) {
                    setNameAndType(resolver, uri, before.name, before.mime);
                }
            }
            write(resolver, uri, backup);
            verifyBytes(resolver, uri, backup, "恢复后的文件与备份不一致");
            return new IOException(PhotoTools.message(error) + "。原图已恢复。", error);
        } catch (Exception recovery) {
            error.addSuppressed(recovery);
            return new RecoveryException(PhotoTools.message(error) + "。回滚失败（" + PhotoTools.message(recovery)
                    + "），原始备份保存在 " + backup.getAbsolutePath(), error);
        }
    }

    static final class RecoveryException extends IOException {
        RecoveryException(String message, Exception cause) { super(message, cause); }
    }

    static String saveAs(Context context, File encoded, String extension, String mime) throws Exception {
        ContentResolver resolver = context.getContentResolver();
        LocalDateTime timestamp = LocalDateTime.now();
        String name;
        for (;;) {
            name = FILENAME.format(timestamp) + "." + extension;
            try (Cursor cursor = resolver.query(OUTPUT, new String[]{"_id"}, "relative_path=? AND _display_name=?",
                    new String[]{OUTPUT_DIR, name}, null)) {
                if (cursor == null) throw new IOException("无法查询目标相册");
                if (!cursor.moveToFirst()) break;
            }
            timestamp = timestamp.plusSeconds(1);
        }

        ContentValues pending = new ContentValues();
        pending.put("_display_name", name);
        pending.put("mime_type", mime);
        pending.put("relative_path", OUTPUT_DIR);
        pending.put("is_pending", 1);
        Uri output = resolver.insert(OUTPUT, pending);
        if (output == null) throw new IOException("无法在 " + OUTPUT_DIR + " 创建文件");
        try {
            write(resolver, output, encoded);
            verifyBytes(resolver, output, encoded, "另存文件回读不一致");
            Entry indexed = entry(resolver, output);
            if (!name.equals(indexed.name) || !OUTPUT_DIR.equals(indexed.relativePath)) {
                throw new IOException("目标文件名已被占用，请重试");
            }
            ContentValues publish = new ContentValues();
            publish.put("is_pending", 0);
            if (resolver.update(output, publish, null, null) != 1) throw new IOException("无法发布媒体库条目");
            refresh(context, output, indexed);
            return OUTPUT_DIR + name;
        } catch (Exception error) {
            try {
                resolver.delete(output, null, null);
            } catch (Exception cleanup) {
                error.addSuppressed(cleanup);
            }
            throw error;
        }
    }

    static void refresh(Context context, Uri uri, Entry entry) {
        try {
            context.getContentResolver().notifyChange(uri, null);
            if (entry.path != null) {
                MediaScannerConnection.scanFile(context.getApplicationContext(), new String[]{entry.path},
                        new String[]{entry.mime}, null);
            }
        } catch (RuntimeException error) {
            Log.w("GalleryPhotoTools", "Unable to notify media observers", error);
        }
    }
}
