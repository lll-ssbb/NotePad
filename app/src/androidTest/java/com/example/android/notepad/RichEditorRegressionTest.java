package com.example.android.notepad;

import android.graphics.Typeface;
import android.test.InstrumentationTestCase;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.text.style.URLSpan;
import android.text.style.UnderlineSpan;
import android.text.style.StrikethroughSpan;
import android.view.KeyEvent;

/** 针对选区、格式持久化和链接范围的回归测试；不修改用户已有笔记。 */
public class RichEditorRegressionTest extends InstrumentationTestCase {
    private RichNoteEditText editor() {
        return new RichNoteEditText(getInstrumentation().getTargetContext(), null);
    }

    private boolean boldAt(RichNoteEditText editor, int position) {
        for (StyleSpan span : editor.getText().getSpans(position, position + 1, StyleSpan.class)) {
            if (span.getStyle() == Typeface.BOLD) {
                return true;
            }
        }
        return false;
    }

    public void testFourFormatsToggleAndRoundTrip() throws Throwable {
        runTestOnUiThread(() -> {
            String[] actions = {"bold", "italic", "underline", "strike"};
            for (String action : actions) {
                RichNoteEditText view = editor();
                view.loadDocument("abcdef", "");
                view.setSelection(1, 4);
                view.performFormat(action);
                RichNoteEditText restored = editor();
                restored.loadDocument(view.getText().toString(), view.richText());
                Class<?> type = "underline".equals(action)
                        ? UnderlineSpan.class
                        : "strike".equals(action) ? StrikethroughSpan.class : StyleSpan.class;
                Object[] spans = restored.getText().getSpans(0, 6, type);
                assertEquals(action, 1, spans.length);
                assertEquals(1, restored.getText().getSpanStart(spans[0]));
                assertEquals(4, restored.getText().getSpanEnd(spans[0]));
                restored.setSelection(1, 4);
                restored.performFormat(action);
                assertEquals(0, restored.getText().getSpans(0, 6, type).length);
            }
        });
    }

    public void testAdjacentBoldRangesCancelTogether() throws Throwable {
        runTestOnUiThread(() -> {
            RichNoteEditText view = editor();
            view.loadDocument("abcdef", "");
            view.setSelection(0, 3);
            view.performFormat("bold");
            view.setSelection(3, 6);
            view.performFormat("bold");
            view.setSelection(0, 6);
            view.performFormat("bold");
            assertFalse(boldAt(view, 0));
            assertFalse(boldAt(view, 5));
        });
    }

    public void testPartialTogglePreservesOutsideAndItalic() throws Throwable {
        runTestOnUiThread(() -> {
            RichNoteEditText view = editor();
            view.loadDocument("abcdef", "");
            view.setSelection(0, 6);
            view.performFormat("bold");
            view.performFormat("italic");
            view.setSelection(2, 4);
            view.performFormat("bold");
            assertTrue(boldAt(view, 0));
            assertFalse(boldAt(view, 2));
            assertTrue(boldAt(view, 5));
            boolean italic = false;
            for (StyleSpan span : view.getText().getSpans(2, 4, StyleSpan.class)) {
                italic |= span.getStyle() == Typeface.ITALIC;
            }
            assertTrue(italic);
            view.getText().append("z");
            assertFalse(boldAt(view, 6));
        });
    }

    public void testGapBecomesUniformBold() throws Throwable {
        runTestOnUiThread(() -> {
            RichNoteEditText view = editor();
            view.loadDocument("abcdef", "");
            view.setSelection(0, 2);
            view.performFormat("bold");
            view.setSelection(4, 6);
            view.performFormat("bold");
            view.setSelection(0, 6);
            view.performFormat("bold");
            for (int i = 0; i < 6; i++) {
                assertTrue(boldAt(view, i));
            }
        });
    }

    public void testKeyboardShortcuts() throws Throwable {
        runTestOnUiThread(() -> {
            RichNoteEditText view = editor();
            view.loadDocument("abc", "");
            view.setSelection(0, 3);
            int[] keys = {KeyEvent.KEYCODE_B, KeyEvent.KEYCODE_I, KeyEvent.KEYCODE_U,
                    KeyEvent.KEYCODE_S};
            for (int key : keys) {
                int meta = KeyEvent.META_CTRL_ON
                        | (key == KeyEvent.KEYCODE_S ? KeyEvent.META_SHIFT_ON : 0);
                assertTrue(view
                        .handleShortcut(new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, key, 0, meta)));
            }
            assertEquals(2, view.getText().getSpans(0, 3, StyleSpan.class).length);
            assertEquals(1, view.getText().getSpans(0, 3, UnderlineSpan.class).length);
            assertEquals(1, view.getText().getSpans(0, 3, StrikethroughSpan.class).length);
        });
    }

    public void testMarkdownTypedCharacterByCharacter() throws Throwable {
        runTestOnUiThread(() -> {
            String[] source = {"**abc**", "*abc*", "~~abc~~", "++abc++", "`abc`"};
            Class<?>[] types = {StyleSpan.class, StyleSpan.class, StrikethroughSpan.class,
                    UnderlineSpan.class, RichTextSpans.Code.class};
            for (int i = 0; i < source.length; i++) {
                RichNoteEditText view = editor();
                for (char c : source[i].toCharArray()) {
                    view.getText().append(c);
                }
                assertEquals(source[i], "abc", view.getText().toString());
                assertEquals(1, view.getText().getSpans(0, 3, types[i]).length);
            }
        });
    }

    public void testLinkReplacementAndPersistence() throws Throwable {
        runTestOnUiThread(() -> {
            RichNoteEditText view = editor();
            view.loadDocument("abcdef", "");
            view.insertLink("abcdef", "https://example.com/old", 0, 6);
            view.insertLink("XY", "https://example.com/new", 2, 4);
            assertEquals("abXYef", view.getText().toString());
            URLSpan[] middle = view.getText().getSpans(2, 4, URLSpan.class);
            // getSpans 查询会包括相接边界，逐字符验证实际覆盖的地址只有一个。
            for (int position = 2; position < 4; position++) {
                int count = 0;
                for (URLSpan span : middle) {
                    if (view.getText().getSpanStart(span) <= position
                            && view.getText().getSpanEnd(span) > position) {
                        assertEquals("https://example.com/new", span.getURL());
                        count++;
                    }
                }
                assertEquals(1, count);
            }
            RichNoteEditText restored = editor();
            restored.loadDocument(view.getText().toString(), view.richText());
            assertEquals(3, restored.getText().getSpans(0, 6, URLSpan.class).length);
        });
    }

    public void testMismatchedMetadataDoesNotApply() throws Throwable {
        runTestOnUiThread(() -> {
            RichNoteEditText view = editor();
            view.loadDocument("abc", "");
            view.setSelection(0, 3);
            view.performFormat("bold");
            String rich = view.richText();
            view.loadDocument("different", rich);
            assertEquals(0, view.getText().getSpans(0, view.length(), StyleSpan.class).length);
        });
    }

    /** 记录打开链接的意图，不实际启动浏览器或访问网络。 */
    private static class LinkContext extends android.view.ContextThemeWrapper {
        android.content.Intent opened;

        LinkContext(android.content.Context context) {
            super(context, R.style.NotePadTheme);
        }

        @Override
        public void startActivity(android.content.Intent intent) {
            opened = intent;
        }
    }

    private void tap(RichNoteEditText view, float x, float y, long duration) {
        long now = android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent down = android.view.MotionEvent.obtain(now, now,
                android.view.MotionEvent.ACTION_DOWN, x, y, 0);
        android.view.MotionEvent up = android.view.MotionEvent.obtain(now, now + duration,
                android.view.MotionEvent.ACTION_UP, x, y, 0);
        view.onTouchEvent(down);
        view.onTouchEvent(up);
        down.recycle();
        up.recycle();
    }

    public void testLinkTapExcludesWhitespaceAndLongPress() throws Throwable {
        runTestOnUiThread(() -> {
            LinkContext context = new LinkContext(getInstrumentation().getTargetContext());
            RichNoteEditText view = new RichNoteEditText(context, null);
            view.setLayoutParams(new android.widget.LinearLayout.LayoutParams(800, 400));
            view.setGravity(android.view.Gravity.TOP | android.view.Gravity.LEFT);
            view.insertLink("example", "https://example.com", 0, 0);
            view.measure(android.view.View.MeasureSpec.makeMeasureSpec(800, 1073741824),
                    android.view.View.MeasureSpec.makeMeasureSpec(400, 1073741824));
            view.layout(0, 0, 800, 400);
            float y = view.getTotalPaddingTop() + view.getLayout().getLineBottom(0) / 2f;
            float x = view.getTotalPaddingLeft() + view.getLayout().getPrimaryHorizontal(2);
            tap(view, 780, y, 30);
            assertNull("行尾空白不应打开链接", context.opened);
            tap(view, x, 390, 30);
            assertNull("正文下方空白不应打开链接", context.opened);
            tap(view, x, y, android.view.ViewConfiguration.getLongPressTimeout() + 20);
            assertNull("长按应交给文字选择", context.opened);
            view.setSelection(0);
            tap(view, x, y, 30);
            assertNotNull("短按链接应产生打开意图", context.opened);
            assertEquals("https://example.com", context.opened.getDataString());
        });
    }

    public void testSaveAndReopenActivity() throws Throwable {
        android.content.Context context = getInstrumentation().getTargetContext();
        android.content.ContentValues values = new android.content.ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_TITLE, "富文本回归测试专用");
        values.put(NotePad.Notes.COLUMN_NAME_NOTE, "abcdef");
        android.net.Uri uri = context.getContentResolver().insert(NotePad.Notes.CONTENT_URI,
                values);
        assertNotNull(uri);
        android.app.Activity activity = null;
        try {
            android.content.Intent intent = new android.content.Intent(
                    android.content.Intent.ACTION_EDIT, uri, context, NoteEditor.class)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            activity = getInstrumentation().startActivitySync(intent);
            final android.app.Activity first = activity;
            runTestOnUiThread(() -> {
                RichNoteEditText view = (RichNoteEditText) first.findViewById(R.id.note);
                view.setSelection(0, 3);
                view.performFormat("bold");
                view.performFormat("italic");
                view.insertLink("def", "https://example.com", 3, 6);
                first.finish();
            });
            getInstrumentation().waitForIdleSync();
            activity = getInstrumentation().startActivitySync(intent);
            final android.app.Activity reopened = activity;
            runTestOnUiThread(() -> {
                RichNoteEditText view = (RichNoteEditText) reopened.findViewById(R.id.note);
                assertEquals("abcdef", view.getText().toString());
                assertEquals(2, view.getText().getSpans(0, 3, StyleSpan.class).length);
                assertEquals(1, view.getText().getSpans(3, 6, URLSpan.class).length);
            });
        } finally {
            if (activity != null) {
                final android.app.Activity last = activity;
                runTestOnUiThread(last::finish);
                getInstrumentation().waitForIdleSync();
            }
            context.getContentResolver().delete(uri, null, null);
        }
    }

    private android.view.View described(android.view.View view, String description) {
        if (description.contentEquals(
                view.getContentDescription() == null ? "" : view.getContentDescription())) {
            return view;
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                android.view.View found = described(group.getChildAt(i), description);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    public void testToolbarRapidToggleSettles() throws Throwable {
        final EditorToolbar[] toolbar = new EditorToolbar[1];
        runTestOnUiThread(() -> {
            toolbar[0] = new EditorToolbar(getInstrumentation().getTargetContext(), null);
            android.view.View toggle = described(toolbar[0], "展开或收起文字格式");
            assertNotNull(toggle);
            for (int i = 0; i < 9; i++) {
                toggle.performClick();
            }
        });
        android.os.SystemClock.sleep(250);
        runTestOnUiThread(() -> {
            android.view.View formats = toolbar[0].getChildAt(1);
            assertEquals(android.view.View.VISIBLE, formats.getVisibility());
            assertEquals(NoteCategories.dp(toolbar[0].getContext(), 56),
                    formats.getLayoutParams().height);
            described(toolbar[0], "收起文字格式").performClick();
        });
        android.os.SystemClock.sleep(250);
        runTestOnUiThread(() -> assertEquals(android.view.View.GONE,
                toolbar[0].getChildAt(1).getVisibility()));
    }

    public void testHomeModeSwitchAndPaletteDialog() throws Throwable {
        android.content.Context context = getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs = context.getSharedPreferences("note_display", 0);
        boolean previousMode = prefs.getBoolean("cards_mode", false);
        // 此测试只切换显示，不删除和修改任何用户笔记。
        android.app.Activity activity = getInstrumentation()
                .startActivitySync(new android.content.Intent(context, NotesList.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            getInstrumentation().waitForIdleSync();
            runTestOnUiThread(() -> {
                for (int i = 0; i < 8; i++) {
                    activity.findViewById(R.id.view_mode_cards).performClick();
                    activity.findViewById(R.id.view_mode_list).performClick();
                }
                AppearanceSettings.showPicker(activity);
            });
            getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            android.os.SystemClock.sleep(300);
            getInstrumentation().waitForIdleSync();
            runTestOnUiThread(() -> {
                assertTrue(activity.findViewById(R.id.view_mode_list).isSelected());
                assertEquals(1f, ((NotesList) activity).getListView().getAlpha());
                assertEquals(1f, activity.findViewById(R.id.page_root).getAlpha());
                assertEquals(0, activity.getWindow().getAttributes().flags
                        & android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            });
        } finally {
            prefs.edit().putBoolean("cards_mode", previousMode).apply();
            runTestOnUiThread(activity::finish);
            getInstrumentation().waitForIdleSync();
        }
    }
}
