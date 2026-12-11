package com.oplus.gallery.mod;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ContentResolver;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.MediaStore;
import android.text.InputFilter;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.fragment.app.Fragment;
import com.oplus.gallery.photo_page.ui.PhotoFragment;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Entries owned by PhotoTopMenuDecoration's COUIToolbar, displayed by its native overflow. */
public final class PhotoTools {
    public static final int CONVERT_ID = 0x6f164021;
    public static final int EXIF_ID = 0x6f164022;
    private static final int WRITE_REQUEST = 0x6422;
    private static final Executor WORKER = Executors.newSingleThreadExecutor();
    private static final Map<Fragment, Runnable> WRITE_REQUESTS = new WeakHashMap<>();

    private PhotoTools() {}

    public static void register(Menu menu) {
        addItem(menu, CONVERT_ID, "格式转换");
        addItem(menu, EXIF_ID, "元数据编辑");
    }

    private static void addItem(Menu menu, int id, String title) {
        if (menu.findItem(id) != null) return;
        MenuItem item = menu.add(0, id, Menu.CATEGORY_SECONDARY, title);
        // ColorOS renders these entries from MenuItem into emx.z's COUI popup.
        item.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        item.setVisible(false);
    }

    public static boolean isPhoto(Fragment fragment, Uri uri, String mime) {
        return fragment != null && uri != null && mime != null && mime.startsWith("image/") && fragment.getContext() != null;
    }

    public static boolean select(Fragment fragment, Menu menu, Uri uri, int action) {
        if (action != CONVERT_ID && action != EXIF_ID) return false;
        register(menu);
        MenuItem item = menu.findItem(action);
        item.setOnMenuItemClickListener(clicked -> {
            Activity activity = activity(fragment);
            if (activity == null) return true;
            if (uri == null) {
                toast(activity, "当前图片尚未加载");
            } else if (action == CONVERT_ID) {
                chooseFormat(fragment, activity, uri);
            } else {
                loadEditor(fragment, activity, uri);
            }
            return true;
        });
        try {
            menu.performIdentifierAction(action, 0);
        } finally {
            item.setOnMenuItemClickListener(null);
        }
        return true;
    }

    private static Activity activity(Fragment fragment) {
        Context context = fragment.getContext();
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity activity) {
                return activity.isFinishing() || activity.isDestroyed() ? null : activity;
            }
            Context base = ((ContextWrapper) context).getBaseContext();
            if (base == context) break;
            context = base;
        }
        return null;
    }

    private static void chooseFormat(Fragment fragment, Activity activity, Uri uri) {
        AlertDialog progress = progress(activity, "正在检查可用格式…");
        run(activity, () -> PhotoConversion.supportedFormats(activity), formats -> {
            progress.dismiss();
            if (formats.isEmpty()) {
                toast(activity, "设备没有可用的图片编解码器");
                return;
            }
            String[] labels = formats.stream().map(Enum::name).toArray(String[]::new);
            new AlertDialog.Builder(activity).setTitle("格式转换")
                    .setItems(labels, (dialog, index) -> chooseDestination(fragment, activity, uri, formats.get(index)))
                    .setNegativeButton("取消", null).show();
        }, error -> {
            progress.dismiss();
            failure(activity, "无法检查格式", error);
        });
    }

    private static void chooseDestination(Fragment fragment, Activity activity, Uri uri, PhotoConversion.Format format) {
        new AlertDialog.Builder(activity).setTitle("保存为 " + format.name())
                .setItems(new String[]{"替换当前图片", "另存为新图片"}, (dialog, choice) ->
                        convert(fragment, activity, uri, format, choice == 0, choice == 0))
                .setNegativeButton("取消", null).show();
    }

    private static void convert(Fragment fragment, Activity activity, Uri uri, PhotoConversion.Format format,
                                boolean replace, boolean mayRequest) {
        AlertDialog progress = progress(activity, "正在转换图片…");
        run(activity, () -> PhotoConversion.convert(activity, uri, format, replace), path -> {
            progress.dismiss();
            toast(activity, "已保存到 " + path);
        }, error -> {
            progress.dismiss();
            if (mayRequest && error instanceof SecurityException && requestWrite(fragment, activity, uri,
                    () -> convert(fragment, activity, uri, format, true, false))) return;
            failure(activity, "转换失败", error);
        });
    }

    private static void loadEditor(Fragment fragment, Activity activity, Uri uri) {
        ContentResolver resolver = activity.getContentResolver();
        run(activity, () -> {
            String mime = PhotoFiles.entry(resolver, uri).mime();
            String reason = PhotoExif.writableMime(mime) ? null :
                    "此格式的 EXIF 为只读。可写格式为 JPG/JPEG、PNG、WEBP。";
            if (reason == null) {
                try { PhotoFiles.checkWritable(resolver, uri); }
                catch (SecurityException error) {
                    if (!PhotoFiles.inMediaStore(uri)) reason = "图片来源未授予写入权限。";
                } catch (Exception error) {
                    reason = "原 URI 无法写入（" + message(error) + "）。";
                }
            }
            return new EditorData(PhotoExif.read(resolver, uri), reason);
        }, data -> new Editor(fragment, activity, uri, data).show(), error -> failure(activity, "读取 EXIF 失败", error));
    }

    private record EditorData(String[] values, String readOnlyReason) {}

    private static final class Editor {
        private final Fragment fragment;
        private final Activity activity;
        private final Uri uri;
        private final String[] original;
        private final String[] edited;
        private final String readOnlyReason;
        private final TextView[] values = new TextView[PhotoExif.Tag.values().length];
        private final Button[] reset = new Button[values.length];
        private AlertDialog dialog;

        Editor(Fragment fragment, Activity activity, Uri uri, EditorData data) {
            this.fragment = fragment;
            this.activity = activity;
            this.uri = uri;
            original = data.values;
            edited = original.clone();
            readOnlyReason = data.readOnlyReason;
        }

        void show() {
            LinearLayout rows = new LinearLayout(activity);
            rows.setOrientation(LinearLayout.VERTICAL);
            rows.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 8), dp(activity, 8));
            if (readOnlyReason != null) {
                TextView reason = new TextView(activity);
                reason.setText(readOnlyReason);
                reason.setPadding(0, 0, 0, dp(activity, 8));
                rows.addView(reason);
            }
            for (PhotoExif.Tag tag : PhotoExif.Tag.values()) addRow(rows, tag);
            ScrollView scroll = new ScrollView(activity);
            scroll.addView(rows);
            dialog = new AlertDialog.Builder(activity).setTitle("元数据编辑").setView(scroll)
                    .setNegativeButton("关闭", null).setPositiveButton("保存", null).create();
            dialog.show();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> save(true));
            updateSaveButton();
        }

        private void addRow(LinearLayout rows, PhotoExif.Tag tag) {
            int index = tag.ordinal();
            LinearLayout line = new LinearLayout(activity);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setMinimumHeight(dp(activity, 54));
            TextView label = new TextView(activity);
            label.setText(tag.label);
            label.setTypeface(null, Typeface.BOLD);
            label.setTextSize(14);
            line.addView(label, new LinearLayout.LayoutParams(dp(activity, 62), -2));
            TextView value = new TextView(activity);
            value.setTextSize(14);
            value.setTextIsSelectable(true);
            value.setPadding(dp(activity, 4), dp(activity, 4), dp(activity, 4), dp(activity, 4));
            values[index] = value;
            line.addView(value, new LinearLayout.LayoutParams(0, -2, 1));
            Button edit = rowButton("编辑", tag.label);
            edit.setOnClickListener(view -> edit(tag));
            edit.setEnabled(readOnlyReason == null);
            line.addView(edit);
            Button restore = rowButton("恢复", tag.label);
            restore.setOnClickListener(view -> {
                edited[index] = original[index];
                bind(index);
                updateSaveButton();
            });
            reset[index] = restore;
            line.addView(restore);
            if (readOnlyReason != null) {
                label.setAlpha(0.55f);
                value.setAlpha(0.55f);
            }
            bind(index);
            rows.addView(line);
        }

        private Button rowButton(String text, String field) {
            Button button = new Button(activity, null, android.R.attr.borderlessButtonStyle);
            button.setText(text);
            button.setTextSize(13);
            button.setPadding(0, 0, 0, 0);
            button.setMinimumWidth(0);
            button.setMinWidth(0);
            button.setContentDescription(text + field);
            button.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48)));
            return button;
        }

        private void bind(int index) {
            values[index].setText(edited[index] == null ? "未设置" : edited[index]);
            reset[index].setEnabled(readOnlyReason == null && !Objects.equals(original[index], edited[index]));
        }

        private void updateSaveButton() {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(readOnlyReason == null && !Arrays.equals(original, edited));
        }

        private void edit(PhotoExif.Tag tag) {
            int index = tag.ordinal();
            EditText field = new EditText(activity);
            field.setSingleLine(true);
            field.setInputType(switch (tag) {
                case LAT, LON -> InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED;
                case ISO -> InputType.TYPE_CLASS_NUMBER;
                default -> InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
            });
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(tag == PhotoExif.Tag.PLACE ? 512 : 255)});
            field.setHint(tag == PhotoExif.Tag.TIME ? "YYYY-MM-DD HH:mm:ss" : "留空可删除字段");
            field.setText(edited[index]);
            field.setSelection(field.length());
            FrameLayout wrapper = new FrameLayout(activity);
            wrapper.setPadding(dp(activity, 20), 0, dp(activity, 20), 0);
            wrapper.addView(field, new FrameLayout.LayoutParams(-1, -2));
            AlertDialog input = new AlertDialog.Builder(activity).setTitle("编辑" + tag.label).setView(wrapper)
                    .setPositiveButton("确定", null).setNegativeButton("取消", null).create();
            field.requestFocus();
            input.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            input.show();
            input.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                try {
                    edited[index] = tag.normalize(field.getText().toString());
                    bind(index);
                    updateSaveButton();
                    input.dismiss();
                } catch (IllegalArgumentException error) {
                    field.setError(error.getMessage());
                }
            });
        }

        private void save(boolean mayRequest) {
            if (!dialog.isShowing()) return;
            try { PhotoExif.validateCoordinates(original, edited); }
            catch (IllegalArgumentException error) { toast(activity, message(error)); return; }
            String[] changes = edited.clone();
            AlertDialog progress = progress(activity, "正在保存并核对 EXIF…");
            run(activity, () -> PhotoExif.save(activity, uri, original, changes), verified -> {
                progress.dismiss();
                dialog.dismiss();
                if (fragment instanceof PhotoFragment photo && fragment.getContext() != null) photo.modRefreshExif(uri);
                toast(activity, "元数据已保存并通过回读校验");
            }, error -> {
                progress.dismiss();
                if (mayRequest && error instanceof SecurityException && requestWrite(fragment, activity, uri, () -> save(false))) return;
                failure(activity, "保存 EXIF 失败", error);
            });
        }
    }

    private static boolean requestWrite(Fragment fragment, Activity activity, Uri uri, Runnable retry) {
        if (!PhotoFiles.inMediaStore(uri) || WRITE_REQUESTS.containsKey(fragment)) return false;
        try {
            PendingIntent request = MediaStore.createWriteRequest(activity.getContentResolver(), Collections.singletonList(uri));
            WRITE_REQUESTS.put(fragment, retry);
            fragment.startIntentSenderForResult(request.getIntentSender(), WRITE_REQUEST, null, 0, 0, 0, null);
            return true;
        } catch (Exception error) {
            WRITE_REQUESTS.remove(fragment);
            failure(activity, "无法请求图片写入权限", error);
            return true;
        }
    }

    public static boolean onActivityResult(Fragment fragment, int requestCode, int resultCode) {
        if (requestCode != WRITE_REQUEST) return false;
        Runnable retry = WRITE_REQUESTS.remove(fragment);
        if (retry != null && resultCode == Activity.RESULT_OK) retry.run();
        else if (activity(fragment) != null) toast(activity(fragment), "未获得当前图片的写入权限");
        return true;
    }

    private static <T> void run(Activity activity, Callable<T> job, Consumer<T> done, Consumer<Throwable> failed) {
        WORKER.execute(() -> {
            try {
                T result = job.call();
                activity.runOnUiThread(() -> { if (!activity.isDestroyed() && !activity.isFinishing()) done.accept(result); });
            } catch (Exception | LinkageError | OutOfMemoryError error) {
                activity.runOnUiThread(() -> { if (!activity.isDestroyed() && !activity.isFinishing()) failed.accept(error); });
            }
        });
    }

    private static AlertDialog progress(Activity activity, String text) {
        return new AlertDialog.Builder(activity).setMessage(text).setCancelable(false).show();
    }

    private static int dp(Context context, int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    static String message(Throwable error) {
        if (error instanceof OutOfMemoryError) return "图片过大，设备可用内存不足";
        String message = error.getLocalizedMessage();
        if (message == null || message.isBlank()) return error.getClass().getSimpleName();
        return message;
    }

    private static void failure(Activity activity, String prefix, Throwable error) {
        Log.w("GalleryPhotoTools", prefix, error);
        String description = prefix + "。" + message(error);
        toast(activity, description);
        if (description.length() > 70) {
            new AlertDialog.Builder(activity).setTitle(prefix).setMessage(message(error)).setPositiveButton("确定", null).show();
        }
    }

    private static void toast(Context context, String message) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show();
    }
}
