/*
 * Copyright (C) 2007 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.example.android.notepad;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 原生笔记编辑页。正文保留纯文本用于搜索，格式另存为受限的 Span 元数据。 */
public class NoteEditor extends Activity {
    private static final int PICK_IMAGE = 42;
    // 在解码前限制输入体积，再按最长边采样，降低大图造成内存不足的风险。
    private static final int MAX_IMAGE_BYTES = 20 * 1024 * 1024;
    private static final int MAX_IMAGE_EDGE = 1200;
    private static final String[] PROJECTION = {NotePad.Notes.COLUMN_NAME_TITLE,
            NotePad.Notes.COLUMN_NAME_NOTE, NotePad.Notes.COLUMN_NAME_RICH_TEXT,
            NotePad.Notes.COLUMN_NAME_CATEGORY};
    private Uri mUri;
    private RichNoteEditText mText;
    private EditText mTitle;
    private Spinner mCategory;
    private TextView mStatistics;
    private long mModifiedTime;
    // 合并同一次 Markdown 替换产生的多次回调，避免重复统计正文。
    private final Runnable mRefreshStatistics = this::refreshStatistics;
    // 快照顺序与 PROJECTION 一致：标题、纯文本正文、格式 JSON、分类编号。
    private String[] mOriginal; // 首次打开时的数据，供“放弃修改”恢复。
    private String[] mSaved; // 最近成功保存的数据，供下一次保存判断是否真的发生变化。
    private boolean mNewNote;
    private boolean mClosed; // 删除或放弃后禁止 onPause 再次写回，避免覆盖恢复结果。
    private boolean mDestroyed;
    private int mImagePosition;
    private final ExecutorService mImages = Executors.newSingleThreadExecutor();
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String action = getIntent().getAction();
        if (state != null && state.containsKey("uri")) {
            mUri = Uri.parse(state.getString("uri"));
            mNewNote = state.getBoolean("new");
            mImagePosition = state.getInt("imagePosition");
        } else if (Intent.ACTION_INSERT.equals(action) || Intent.ACTION_PASTE.equals(action)) {
            mNewNote = true;
            ContentValues initial = new ContentValues();
            initial.put(NotePad.Notes.COLUMN_NAME_CATEGORY, NoteCategories
                    .normalize(getIntent().getIntExtra(NoteCategories.EXTRA_CATEGORY, 0)));
            mUri = getContentResolver().insert(NotePad.Notes.CONTENT_URI, initial);
        } else {
            mUri = getIntent().getData();
        }
        if (mUri == null) {
            finish();
            return;
        }
        mSaved = readNote(mUri);
        if (mSaved == null) {
            finish();
            return;
        }
        mOriginal = state == null ? mSaved.clone() : state.getStringArray("original");
        if (mOriginal == null) {
            mOriginal = mSaved.clone();
        }
        setContentView(R.layout.note_editor);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
        }
        setTitle(mNewNote
                ? getString(R.string.title_create)
                : getString(R.string.title_edit, mSaved[0]));
        mText = (RichNoteEditText) findViewById(R.id.note);
        mTitle = (EditText) findViewById(R.id.note_title);
        mCategory = (Spinner) findViewById(R.id.note_category);
        mStatistics = (TextView) findViewById(R.id.note_statistics);
        mCategory.setAdapter(NoteCategories.spinnerAdapter(this));
        String[] document = state == null ? mSaved.clone() : state.getStringArray("document");
        if (document == null) {
            document = mSaved.clone();
        }
        if (state == null && mNewNote) {
            document[0] = "";
        }
        showDocument(document);
        if (state != null) {
            mText.setSelection(Math.min(mText.length(), Math.max(0, state.getInt("caret"))));
        } else if (Intent.ACTION_PASTE.equals(action)) {
            paste();
        }
        ((EditorToolbar) findViewById(R.id.editor_toolbar)).setOnAction(this::onEditorAction);
        mText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                mText.removeCallbacks(mRefreshStatistics);
                mText.post(mRefreshStatistics);
            }
        });
        refreshStatistics();
        setResult(RESULT_OK, new Intent().setData(mUri).setAction(mUri.toString()));
    }

    /** 将游标复制为普通数据并及时关闭；页面不持有数据库游标。 */
    private String[] readNote(Uri uri) {
        String[] projection = Arrays.copyOf(PROJECTION, PROJECTION.length + 1);
        projection[PROJECTION.length] = NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE;
        Cursor cursor = getContentResolver().query(uri, projection, null, null, null);
        if (cursor == null) {
            return null;
        }
        try {
            if (!cursor.moveToFirst()) {
                return null;
            }
            // 粘贴来源笔记时不覆盖当前笔记自身的最后保存时间。
            if (uri.equals(mUri)) {
                mModifiedTime = cursor.getLong(PROJECTION.length);
            }
            return new String[]{cursor.getString(0), cursor.getString(1), cursor.getString(2),
                    Integer.toString(NoteCategories.normalize(cursor.getInt(3)))};
        } finally {
            cursor.close();
        }
    }

    /** 纯文本与格式一起恢复，不能只调用 setText，否则自定义格式会丢失。 */
    private void showDocument(String[] document) {
        mTitle.setText(document[0]);
        mText.loadDocument(document[1], document[2]);
        mCategory.setSelection(NoteCategories.normalize(Integer.parseInt(document[3])));
    }

    private String[] currentDocument() {
        return new String[]{mTitle.getText().toString(), mText.getText().toString(),
                mText.richText(), Integer.toString(mCategory.getSelectedItemPosition())};
    }

    /** 字数采用非空白 Unicode 字符数，排除图片和分割线占位符，只统计正文。 */
    private void refreshStatistics() {
        if (mStatistics == null) {
            return;
        }
        CharSequence text = mText.getText();
        int count = 0;
        for (int i = 0; i < text.length();) {
            int codePoint = Character.codePointAt(text, i);
            if (!Character.isWhitespace(codePoint) && !Character.isSpaceChar(codePoint)
                    && codePoint != 0xfffc) {
                count++;
            }
            i += Character.charCount(codePoint);
        }
        SimpleDateFormat format = new SimpleDateFormat("M月d日 ah:mm", Locale.CHINA);
        format.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
        mStatistics.setText(
                getString(R.string.note_statistics, format.format(new Date(mModifiedTime)), count));
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppearanceSettings.apply(this);
        // 从图片选择器返回时保留当前编辑内容，不重新查询覆盖正文和选区。
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mText != null && !mClosed) {
            save();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        if (mText != null && mUri != null) {
            state.putString("uri", mUri.toString());
            state.putBoolean("new", mNewNote);
            state.putStringArray("original", mOriginal);
            state.putStringArray("document", currentDocument());
            state.putInt("caret", mText.getSelectionStart());
            state.putInt("imagePosition", mImagePosition);
        }
        super.onSaveInstanceState(state);
    }

    /** 仅实际改动才更新时间；纯查看不改变笔记排序。 */
    private void save() {
        String[] document = currentDocument();
        if (mNewNote && isFinishing() && document[0].trim().isEmpty() && document[1].isEmpty()) {
            deleteNote();
            setResult(RESULT_CANCELED);
            return;
        }
        document[0] = document[0].trim();
        if (document[0].isEmpty()) {
            document[0] = getString(R.string.note_untitled);
        }
        // 旧纯文本笔记第一次打开时，空格式与无 Span 的 JSON 等价，无需改写数据库。
        boolean plainUnchanged = document[1].equals(mSaved[1]) && mSaved[2].isEmpty()
                && mText.getText().getSpans(0, mText.length(),
                        android.text.style.CharacterStyle.class).length == 0
                && mText.getText().getSpans(0, mText.length(),
                        android.text.style.ParagraphStyle.class).length == 0;
        if (plainUnchanged) {
            document[2] = "";
        }
        if (Arrays.equals(document, mSaved)) {
            return;
        }
        writeDocument(document);
        mSaved = document;
    }

    /** 一次更新同时写入正文和格式，保证格式区间始终对应同一份文字。 */
    private void writeDocument(String[] document) {
        ContentValues values = new ContentValues();
        for (int i = 0; i < PROJECTION.length; i++) {
            values.put(PROJECTION[i], document[i]);
        }
        long modifiedTime = System.currentTimeMillis();
        values.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, modifiedTime);
        if (getContentResolver().update(mUri, values, null, null) > 0) {
            mModifiedTime = modifiedTime;
            refreshStatistics();
        }
    }

    private void deleteNote() {
        mClosed = true;
        getContentResolver().delete(mUri, null, null);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.editor_options_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home || id == R.id.menu_save) {
            finish();
            return true;
        }
        if (id == R.id.menu_palette) {
            AppearanceSettings.showPicker(this);
            return true;
        }
        if (id == R.id.menu_delete) {
            AppearanceSettings.confirmDelete(this, () -> {
                try {
                    // 先保存当前草稿，再软删除；恢复后仍是用户刚编辑的完整内容。
                    save();
                    long noteId = android.content.ContentUris.parseId(mUri);
                    if (TrashOperations.setTrashed(getContentResolver(), new long[]{noteId},
                            true) > 0) {
                        mClosed = true;
                        finish();
                    } else {
                        Toast.makeText(this, R.string.trash_operation_failed, Toast.LENGTH_LONG)
                                .show();
                    }
                } catch (RuntimeException error) {
                    Toast.makeText(this, R.string.trash_operation_failed, Toast.LENGTH_LONG).show();
                }
            });
            return true;
        }
        if (id == R.id.menu_revert) {
            if (mNewNote) {
                deleteNote();
            } else {
                writeDocument(mOriginal);
                mClosed = true;
            }
            setResult(RESULT_CANCELED);
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        return mText != null && mText.hasFocus() && mText.handleShortcut(event)
                || super.dispatchKeyEvent(event);
    }

    /** 工具栏只发送动作标识；文件选择、对话框与文本格式各自处理。 */
    private void onEditorAction(String action) {
        switch (action) {
            case "image" :
                mImagePosition = Math.max(0, mText.getSelectionStart());
                Intent image = new Intent(Build.VERSION.SDK_INT >= 19
                        ? Intent.ACTION_OPEN_DOCUMENT
                        : Intent.ACTION_GET_CONTENT);
                image.setType("image/*");
                image.addCategory(Intent.CATEGORY_OPENABLE);
                try {
                    startActivityForResult(image, PICK_IMAGE);
                } catch (android.content.ActivityNotFoundException e) {
                    toast("没有可用的图片选择器");
                }
                break;
            case "link" :
                showLinkDialog();
                break;
            case "copyCode" :
                copyCode();
                break;
            default :
                mText.requestFocus();
                mText.performFormat(action);
                break;
        }
    }

    /** 打开对话框前保留选区；失去输入焦点后仍可替换原来选择的文字。 */
    private void showLinkDialog() {
        int a = Math.max(0, Math.min(mText.getSelectionStart(), mText.getSelectionEnd()));
        int b = Math.max(a, Math.max(mText.getSelectionStart(), mText.getSelectionEnd()));
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = NoteCategories.dp(this, 20);
        form.setPadding(padding, 0, padding, 0);
        EditText label = new EditText(this);
        label.setHint("链接文字（可选）");
        label.setText(mText.getText().subSequence(a, b));
        EditText url = new EditText(this);
        url.setHint("https://example.com");
        url.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        form.addView(label);
        form.addView(url);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("插入链接").setView(form)
                .setNegativeButton(R.string.button_cancel, null).setPositiveButton("插入", null)
                .create();
        dialog.setOnShowListener(
                ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    String address = url.getText().toString().trim();
                    Uri parsed = Uri.parse(address);
                    if (!("https".equalsIgnoreCase(parsed.getScheme())
                            || "http".equalsIgnoreCase(parsed.getScheme()))
                            || parsed.getHost() == null) {
                        url.setError("请输入完整的 http 或 https 地址");
                        return;
                    }
                    String caption = label.getText().toString().trim();
                    mText.insertLink(caption.isEmpty() ? address : caption, address, a, b);
                    dialog.dismiss();
                }));
        dialog.show();
    }

    /** 优先复制选区；没有选区时，将光标所在的连续代码行合并复制。 */
    private void copyCode() {
        int a = Math.max(0, Math.min(mText.getSelectionStart(), mText.getSelectionEnd()));
        int b = Math.max(a, Math.max(mText.getSelectionStart(), mText.getSelectionEnd()));
        if (a == b) {
            RichTextSpans.CodeBlock[] blocks = mText.getText().getSpans(a, b,
                    RichTextSpans.CodeBlock.class);
            if (blocks.length == 0) {
                toast("请选中代码，或将光标放入代码块");
                return;
            }
            a = mText.getText().getSpanStart(blocks[0]);
            b = mText.getText().getSpanEnd(blocks[0]);
            // 多行代码按行保存 Span，复制时合并相邻代码行。
            boolean expanded;
            do {
                expanded = false;
                for (RichTextSpans.CodeBlock block : mText.getText().getSpans(0, mText.length(),
                        RichTextSpans.CodeBlock.class)) {
                    int start = mText.getText().getSpanStart(block),
                            end = mText.getText().getSpanEnd(block);
                    if (start <= b + 1 && end >= a - 1 && (start < a || end > b)) {
                        a = Math.min(a, start);
                        b = Math.max(b, end);
                        expanded = true;
                    }
                }
            } while (expanded);
        }
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(
                ClipData.newPlainText("代码", mText.getText().subSequence(a, b).toString()));
        toast("已复制代码");
    }

    private void paste() {
        ClipData clip = ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            return;
        }
        ClipData.Item item = clip.getItemAt(0);
        if (item.getUri() != null && NotePad.Notes.CONTENT_ITEM_TYPE
                .equals(getContentResolver().getType(item.getUri()))) {
            String[] document = readNote(item.getUri());
            if (document != null) {
                showDocument(document);
                return;
            }
        }
        CharSequence text = item.coerceToText(this);
        mText.loadDocument(text == null ? "" : text.toString(), "");
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_IMAGE || result != RESULT_OK || data == null
                || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        int position = mImagePosition;
        toast("正在导入图片…");
        // 图片读取、采样和压缩均在后台，避免大图阻塞键盘和正文滚动。
        mImages.execute(() -> {
            try {
                String fileName = importImage(uri);
                runOnUiThread(() -> {
                    if (!mDestroyed && !mClosed) {
                        mText.insertImage(fileName, position);
                        save();
                    }
                });
            } catch (Exception | OutOfMemoryError e) {
                runOnUiThread(() -> {
                    if (!mDestroyed) {
                        toast("图片导入失败，请选择较小的有效图片");
                    }
                });
            }
        });
    }

    /** 复制到私有目录并限制解码尺寸，重新打开笔记不再依赖外部临时 URI 权限。 */
    private String importImage(Uri uri) throws java.io.IOException {
        File scratch = File.createTempFile("note_image_", ".tmp", getCacheDir());
        Bitmap bitmap = null;
        Bitmap output = null;
        File target = null;
        boolean complete = false;
        try {
            try (InputStream input = getContentResolver().openInputStream(uri);
                    FileOutputStream stream = new FileOutputStream(scratch)) {
                if (input == null) {
                    throw new java.io.IOException("No image stream");
                }
                byte[] buffer = new byte[8192];
                int count, total = 0;
                while ((count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_IMAGE_BYTES) {
                        throw new java.io.IOException("Image too large");
                    }
                    stream.write(buffer, 0, count);
                }
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(scratch.getAbsolutePath(), options);
            if (options.outWidth <= 0 || options.outHeight <= 0) {
                throw new java.io.IOException("Invalid image");
            }
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight)
                    / options.inSampleSize > MAX_IMAGE_EDGE) {
                options.inSampleSize *= 2;
            }
            options.inJustDecodeBounds = false;
            bitmap = BitmapFactory.decodeFile(scratch.getAbsolutePath(), options);
            if (bitmap == null) {
                throw new java.io.IOException("Decode failed");
            }
            output = Bitmap.createBitmap(bitmap.getWidth(), bitmap.getHeight(),
                    Bitmap.Config.RGB_565);
            Canvas canvas = new Canvas(output);
            canvas.drawColor(Color.WHITE);
            canvas.drawBitmap(bitmap, 0, 0, null);
            File directory = new File(getFilesDir(), "note_images");
            if (!directory.isDirectory() && !directory.mkdirs()) {
                throw new java.io.IOException("No image directory");
            }
            String name = UUID.randomUUID().toString() + ".jpg";
            target = new File(directory, name);
            try (FileOutputStream stream = new FileOutputStream(target)) {
                if (!output.compress(Bitmap.CompressFormat.JPEG, 85, stream)) {
                    throw new java.io.IOException("Encode failed");
                }
            }
            complete = true;
            return name;
        } finally {
            scratch.delete();
            if (!complete && target != null) {
                target.delete();
            }
            if (bitmap != null) {
                bitmap.recycle();
            }
            if (output != null) {
                output.recycle();
            }
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        mDestroyed = true;
        if (mText != null) {
            mText.removeCallbacks(mRefreshStatistics);
        }
        mImages.shutdown();
        super.onDestroy();
    }
}
