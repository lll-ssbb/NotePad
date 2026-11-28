package com.example.android.notepad;

import android.content.ContentResolver;
import android.content.ContentValues;

/** 集中处理回收、恢复和彻底删除；所有操作均按稳定的笔记 ID 执行。 */
final class TrashOperations {
    private TrashOperations() {
    }

    static int setTrashed(ContentResolver resolver, long[] ids, boolean trashed) {
        if (ids.length == 0) {
            return 0;
        }
        String selection = selectedIdsWhere(ids) + " AND " + NotePad.Notes.COLUMN_NAME_DELETED_AT
                + (trashed ? " = 0" : " > 0");
        ContentValues values = new ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_DELETED_AT, trashed ? System.currentTimeMillis() : 0L);
        // 一次 UPDATE 原子完成整批操作；重复回收／恢复不改变原来的时间。
        return resolver.update(NotePad.Notes.CONTENT_URI, values, selection, null);
    }

    /** 彻底删除必须同时匹配已选 ID 和回收状态，防止误删已恢复的笔记。 */
    static int permanentlyDelete(ContentResolver resolver, long[] ids) {
        if (ids.length == 0) {
            return 0;
        }
        String selection = selectedIdsWhere(ids) + " AND " + NotePad.Notes.COLUMN_NAME_DELETED_AT
                + " > 0";
        return resolver.delete(NotePad.Notes.CONTENT_URI, selection, null);
    }

    /** 仅拼接经过正数校验的 long ID，不拼接用户文字，也不受占位参数数量上限影响。 */
    private static String selectedIdsWhere(long[] ids) {
        StringBuilder selection = new StringBuilder(NotePad.Notes._ID + " IN (");
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] <= 0) {
                throw new IllegalArgumentException("笔记 ID 必须为正数");
            }
            if (i > 0) {
                selection.append(',');
            }
            selection.append(ids[i]);
        }
        return selection.append(')').toString();
    }
}
