package com.example.android.notepad;

import android.content.ContentResolver;
import android.content.ContentValues;

/** 回收和恢复只更新删除时间，不触碰正文、富文本、图片文件或编辑时间。 */
final class TrashOperations {
    private TrashOperations() {
    }

    static int setTrashed(ContentResolver resolver, long[] ids, boolean trashed) {
        if (ids.length == 0) {
            return 0;
        }
        StringBuilder selection = new StringBuilder(NotePad.Notes._ID + " IN (");
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] <= 0) {
                throw new IllegalArgumentException("笔记 ID 必须为正数");
            }
            if (i > 0) {
                selection.append(',');
            }
            // 这里只拼接 long 类型 ID，不拼接标题等输入，也不受 SQL 参数数量上限影响。
            selection.append(ids[i]);
        }
        selection.append(") AND ").append(NotePad.Notes.COLUMN_NAME_DELETED_AT)
                .append(trashed ? " = 0" : " > 0");
        ContentValues values = new ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_DELETED_AT, trashed ? System.currentTimeMillis() : 0L);
        // 一次 UPDATE 原子完成整批操作；重复回收／恢复不改变原来的时间。
        return resolver.update(NotePad.Notes.CONTENT_URI, values, selection.toString(), null);
    }
}
