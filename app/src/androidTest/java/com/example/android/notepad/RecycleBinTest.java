package com.example.android.notepad;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.test.InstrumentationTestCase;

/** 回收站的数据回归测试。每个用例只操作自己创建的笔记，并按 ID 清理。 */
public class RecycleBinTest extends InstrumentationTestCase {
    private final java.util.ArrayList<Uri> mCreated = new java.util.ArrayList<>();

    private ContentResolver resolver() {
        return getInstrumentation().getTargetContext().getContentResolver();
    }

    private Uri create(String title) {
        ContentValues values = new ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_TITLE, title);
        values.put(NotePad.Notes.COLUMN_NAME_NOTE, "回收站测试正文");
        values.put(NotePad.Notes.COLUMN_NAME_CATEGORY, 3);
        values.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, 123456789L);
        Uri uri = resolver().insert(NotePad.Notes.CONTENT_URI, values);
        assertNotNull(uri);
        mCreated.add(uri);
        return uri;
    }

    private int count(Uri collection, long id) {
        try (Cursor cursor = resolver().query(collection, new String[]{"_id"}, "_id = ?",
                new String[]{String.valueOf(id)}, null)) {
            return cursor.getCount();
        }
    }

    @Override
    protected void tearDown() throws Exception {
        try {
            for (Uri uri : mCreated) {
                // Provider 的物理删除仅用于显式清理临时记录，界面回收不调用它。
                resolver().delete(uri, null, null);
            }
        } finally {
            super.tearDown();
        }
    }

    public void testMoveHidesFromHomeAndDirectEditorQuery() {
        Uri uri = create("回收可见性测试");
        long id = ContentUris.parseId(uri);
        assertEquals(1, TrashOperations.setTrashed(resolver(), new long[]{id}, true));
        assertEquals(0, count(NotePad.Notes.CONTENT_URI, id));
        assertEquals(1, count(NotePad.Notes.TRASH_URI, id));
        try (Cursor cursor = resolver().query(uri, null, null, null, null)) {
            assertEquals(0, cursor.getCount());
        }
    }

    public void testRestorePreservesContentCategoryAndTimes() {
        Uri uri = create("恢复完整数据测试");
        long id = ContentUris.parseId(uri);
        String before;
        try (Cursor cursor = resolver().query(uri, null, null, null, null)) {
            assertTrue(cursor.moveToFirst());
            before = cursor.getString(cursor.getColumnIndexOrThrow(NotePad.Notes.COLUMN_NAME_NOTE));
        }
        TrashOperations.setTrashed(resolver(), new long[]{id}, true);
        assertEquals(1, TrashOperations.setTrashed(resolver(), new long[]{id}, false));
        assertEquals(0, count(NotePad.Notes.TRASH_URI, id));
        try (Cursor cursor = resolver().query(uri, null, null, null, null)) {
            assertTrue(cursor.moveToFirst());
            assertEquals(before,
                    cursor.getString(cursor.getColumnIndexOrThrow(NotePad.Notes.COLUMN_NAME_NOTE)));
            assertEquals(3, cursor
                    .getInt(cursor.getColumnIndexOrThrow(NotePad.Notes.COLUMN_NAME_CATEGORY)));
            assertEquals(123456789L, cursor.getLong(
                    cursor.getColumnIndexOrThrow(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE)));
        }
    }

    public void testBulkTargetsIdsAndIsRepeatSafe() {
        long first = ContentUris.parseId(create("批量第一篇"));
        long second = ContentUris.parseId(create("批量第二篇"));
        long untouched = ContentUris.parseId(create("不应被操作的笔记"));
        assertEquals(2, TrashOperations.setTrashed(resolver(), new long[]{second, first}, true));
        assertEquals(0, TrashOperations.setTrashed(resolver(), new long[]{first, second}, true));
        assertEquals(1, count(NotePad.Notes.CONTENT_URI, untouched));
        assertEquals(2, TrashOperations.setTrashed(resolver(), new long[]{first, second}, false));
        assertEquals(0, TrashOperations.setTrashed(resolver(), new long[]{first, second}, false));
        assertEquals(1, count(NotePad.Notes.CONTENT_URI, first));
        assertEquals(1, count(NotePad.Notes.CONTENT_URI, second));
    }

    public void testTrashSearchDoesNotLeakNormalNotes() {
        long trashed = ContentUris.parseId(create("唯一关键词回收站"));
        long active = ContentUris.parseId(create("唯一关键词正常"));
        TrashOperations.setTrashed(resolver(), new long[]{trashed}, true);
        String selection = "(title LIKE ? OR note LIKE ?) AND category = ? AND _id IN (?,?)";
        String[] args = {"%唯一关键词%", "%唯一关键词%", "3", "" + trashed, "" + active};
        try (Cursor cursor = resolver().query(NotePad.Notes.TRASH_URI, new String[]{"_id"},
                selection, args, null)) {
            assertEquals(1, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            assertEquals(trashed, cursor.getLong(0));
        }
    }

    public void testEmptySelectionDoesNothing() {
        long id = ContentUris.parseId(create("空选区保护"));
        assertEquals(0, TrashOperations.setTrashed(resolver(), new long[0], true));
        assertEquals(1, count(NotePad.Notes.CONTENT_URI, id));
    }

    public void testPermanentDeleteOnlyRemovesSelectedTrash() {
        long first = ContentUris.parseId(create("彻底删除第一篇"));
        long second = ContentUris.parseId(create("彻底删除第二篇"));
        long untouched = ContentUris.parseId(create("保留的回收笔记"));
        long active = ContentUris.parseId(create("保留的正常笔记"));
        TrashOperations.setTrashed(resolver(), new long[]{first, second, untouched}, true);
        assertEquals(2,
                TrashOperations.permanentlyDelete(resolver(), new long[]{first, second, active}));
        assertEquals(0, count(NotePad.Notes.TRASH_URI, first));
        assertEquals(0, count(NotePad.Notes.CONTENT_URI, first));
        assertEquals(0, TrashOperations.setTrashed(resolver(), new long[]{first, second}, false));
        assertEquals(1, count(NotePad.Notes.TRASH_URI, untouched));
        assertEquals(1, count(NotePad.Notes.CONTENT_URI, active));
        assertEquals(0, TrashOperations.permanentlyDelete(resolver(), new long[]{first, second}));
    }

    public void testPermanentDeleteDoesNotRemoveRestoredOrEmptySelection() {
        long id = ContentUris.parseId(create("确认期间已恢复的笔记"));
        TrashOperations.setTrashed(resolver(), new long[]{id}, true);
        TrashOperations.setTrashed(resolver(), new long[]{id}, false);
        assertEquals(0, TrashOperations.permanentlyDelete(resolver(), new long[]{id}));
        assertEquals(0, TrashOperations.permanentlyDelete(resolver(), new long[0]));
        assertEquals(1, count(NotePad.Notes.CONTENT_URI, id));
    }

    public void testSelectionRefreshKeepsOnlyCurrentModeVisible() throws Throwable {
        long id = ContentUris.parseId(create("多选切换模式测试"));
        android.content.Context context = getInstrumentation().getTargetContext();
        android.content.SharedPreferences preferences = context.getSharedPreferences("note_display",
                0);
        boolean previousMode = preferences.getBoolean("cards_mode", false);
        preferences.edit().putBoolean("cards_mode", true).commit();
        NotesList activity = (NotesList) getInstrumentation()
                .startActivitySync(new android.content.Intent(context, NotesList.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            getInstrumentation().waitForIdleSync();
            android.os.SystemClock.sleep(300);
            runTestOnUiThread(() -> {
                android.widget.ListView list = activity.getListView();
                int position = -1;
                for (int i = 0; i < list.getAdapter().getCount(); i++) {
                    if (list.getAdapter().getItemId(i) == id) {
                        position = i;
                        break;
                    }
                }
                assertTrue("应加载本测试创建的笔记", position >= 0);
                list.getOnItemLongClickListener().onItemLongClick(list, null, position, id);
                assertEquals(android.view.View.GONE, list.getVisibility());
                assertEquals(android.view.View.VISIBLE,
                        activity.findViewById(R.id.notes_grid).getVisibility());
                android.view.View row = list.getAdapter().getView(position, null, list);
                assertTrue(((android.widget.CheckBox) row.findViewById(R.id.note_selection))
                        .isChecked());
                activity.findViewById(R.id.view_mode_list).performClick();
                assertEquals(android.view.View.VISIBLE, list.getVisibility());
                assertEquals(android.view.View.GONE,
                        activity.findViewById(R.id.notes_grid).getVisibility());
            });
        } finally {
            runTestOnUiThread(activity::finish);
            getInstrumentation().waitForIdleSync();
            preferences.edit().putBoolean("cards_mode", previousMode).commit();
        }
    }

    public void testRichTextAndImageSurviveRestore() throws Throwable {
        Uri uri = create("富文本图片恢复测试");
        String fileName = java.util.UUID.randomUUID() + ".jpg";
        java.io.File directory = new java.io.File(
                getInstrumentation().getTargetContext().getFilesDir(), "note_images");
        directory.mkdirs();
        java.io.File image = new java.io.File(directory, fileName);
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(4, 4,
                android.graphics.Bitmap.Config.ARGB_8888);
        try (java.io.FileOutputStream stream = new java.io.FileOutputStream(image)) {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, stream);
        } finally {
            bitmap.recycle();
        }
        try {
            final String[] document = new String[2];
            runTestOnUiThread(() -> {
                RichNoteEditText view = new RichNoteEditText(
                        getInstrumentation().getTargetContext(), null);
                view.loadDocument("bold link", "");
                view.setSelection(0, 4);
                view.performFormat("bold");
                view.performFormat("italic");
                view.insertLink("link", "https://example.com", 5, 9);
                view.insertImage(fileName, view.length());
                document[0] = view.getText().toString();
                document[1] = view.richText();
            });
            ContentValues values = new ContentValues();
            values.put(NotePad.Notes.COLUMN_NAME_NOTE, document[0]);
            values.put(NotePad.Notes.COLUMN_NAME_RICH_TEXT, document[1]);
            resolver().update(uri, values, null, null);
            long id = ContentUris.parseId(uri);
            TrashOperations.setTrashed(resolver(), new long[]{id}, true);
            TrashOperations.setTrashed(resolver(), new long[]{id}, false);
            try (Cursor cursor = resolver().query(uri, null, null, null, null)) {
                assertTrue(cursor.moveToFirst());
                assertEquals(document[0], cursor
                        .getString(cursor.getColumnIndexOrThrow(NotePad.Notes.COLUMN_NAME_NOTE)));
                assertEquals(document[1], cursor.getString(
                        cursor.getColumnIndexOrThrow(NotePad.Notes.COLUMN_NAME_RICH_TEXT)));
            }
            assertTrue("回收和恢复均不可删除图片", image.isFile());
            runTestOnUiThread(() -> {
                RichNoteEditText view = new RichNoteEditText(
                        getInstrumentation().getTargetContext(), null);
                view.loadDocument(document[0], document[1]);
                assertEquals(2,
                        view.getText().getSpans(0, 4, android.text.style.StyleSpan.class).length);
                assertEquals(1, view.getText().getSpans(0, view.length(),
                        RichTextSpans.LocalImage.class).length);
            });
        } finally {
            image.delete();
        }
    }

    public void testUpgradeFromVersionFourKeepsExistingNote() {
        // 独立内存数据库模拟旧版本，绝不对真实用户数据库降级或清空。
        android.database.sqlite.SQLiteDatabase db = android.database.sqlite.SQLiteDatabase
                .create(null);
        try {
            db.execSQL(
                    "CREATE TABLE notes (_id INTEGER PRIMARY KEY, title TEXT, note TEXT, created INTEGER,"
                            + " modified INTEGER, category INTEGER NOT NULL DEFAULT 0, rich_text TEXT NOT NULL DEFAULT '')");
            db.execSQL("INSERT INTO notes (_id,title,note,modified) VALUES (1,'旧笔记','旧正文',100)");
            NotePadProvider.DatabaseHelper helper = new NotePadProvider.DatabaseHelper(
                    getInstrumentation().getTargetContext());
            try {
                helper.onUpgrade(db, 4, 5);
            } finally {
                helper.close();
            }
            try (Cursor cursor = db.rawQuery("SELECT title,note,deleted_at FROM notes WHERE _id=1",
                    null)) {
                assertTrue(cursor.moveToFirst());
                assertEquals("旧笔记", cursor.getString(0));
                assertEquals("旧正文", cursor.getString(1));
                assertEquals(0, cursor.getLong(2));
            }
        } finally {
            db.close();
        }
    }
}
