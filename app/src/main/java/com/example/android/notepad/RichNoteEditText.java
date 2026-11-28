package com.example.android.notepad;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Editable;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.QuoteSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.text.style.URLSpan;
import android.util.AttributeSet;
import android.view.ActionMode;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.widget.EditText;
import android.widget.Toast;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 原生 EditText 富文本编辑器：Span 实时绘制，正文无需切换预览模式。 */
public class RichNoteEditText extends EditText {
    // 在程序删除 Markdown 标记或恢复内容时屏蔽 TextWatcher，避免递归转换。
    private boolean mChanging;
    private int mChangeStart;
    private int mInserted;
    private float mDownX, mDownY;
    private static final int FORMAT_MENU_START = 7100;
    public RichNoteEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
        setSaveEnabled(false); // Activity 显式保存文字与格式，不依赖系统只能保存部分 Span 的机制。
        setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            @Override
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                String[] labels = {"加粗", "斜体", "下划线", "删除线"};
                for (int i = 0; i < labels.length; i++) {
                    menu.add(0, FORMAT_MENU_START + i, i, labels[i])
                            .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
                }
                return true;
            }

            @Override
            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                return false;
            }

            @Override
            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                int index = item.getItemId() - FORMAT_MENU_START;
                if (index < 0 || index > 3) {
                    return false;
                }
                String[] actions = {"bold", "italic", "underline", "strike"};
                performFormat(actions[index]);
                return true;
            }

            @Override
            public void onDestroyActionMode(ActionMode mode) {
            }
        });
        addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                mChangeStart = start;
                mInserted = count;
            }

            @Override
            public void afterTextChanged(Editable text) {
                if (mChanging) {
                    return;
                }
                mChanging = true;
                int cursor = Math.min(text.length(), mChangeStart + mInserted);
                if (mInserted == 1 && mChangeStart < text.length()
                        && text.charAt(mChangeStart) == '\n') {
                    continueParagraph(mChangeStart);
                } else if (mInserted > 0) {
                    convertMarkdown(cursor);
                }
                mChanging = false;
            }
        });
    }

    /** 只在保存时生成格式快照，不在每次按键时序列化整篇笔记。 */
    public String richText() {
        return RichTextSpans.encode(getText());
    }

    /** 恢复旧笔记不执行 Markdown 转换，防止把原本想保留的符号误删。 */
    public void loadDocument(String plain, String rich) {
        mChanging = true;
        setText(plain == null ? "" : plain);
        RichTextSpans.decode(getContext(), getText(), rich, contentWidth());
        setSelection(getText().length());
        mChanging = false;
    }

    private int contentWidth() {
        return Math.max(NoteCategories.dp(getContext(), 120),
                (getWidth() > 0
                        ? getWidth()
                        : getResources().getDisplayMetrics().widthPixels
                                - NoteCategories.dp(getContext(), 68))
                        - getPaddingLeft() - getPaddingRight());
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w == oldw || getText() == null) {
            return;
        }
        for (RichTextSpans.Rule rule : getText().getSpans(0, length(), RichTextSpans.Rule.class)) {
            rule.width = contentWidth();
        }
        for (RichTextSpans.LocalImage image : getText().getSpans(0, length(),
                RichTextSpans.LocalImage.class)) {
            android.graphics.drawable.Drawable drawable = image.getDrawable();
            int width = Math.min(contentWidth(), drawable.getIntrinsicWidth());
            drawable.setBounds(0, 0, width, Math.max(1, Math.round(
                    (float) drawable.getIntrinsicHeight() * width / drawable.getIntrinsicWidth())));
        }
        // 宽度变化后重算替换 Span 的行布局，图片始终完整位于正文内。
        post(this::requestLayout);
    }

    private int start() {
        return Math.max(0, Math.min(getSelectionStart(), getSelectionEnd()));
    }

    private int end() {
        return Math.max(0, Math.max(getSelectionStart(), getSelectionEnd()));
    }

    private int lineStart(int position) {
        return getText().toString().lastIndexOf('\n', Math.max(-1, position - 1)) + 1;
    }

    private int lineEnd(int position) {
        int result = getText().toString().indexOf('\n', position);
        return result < 0 ? length() : result;
    }

    private boolean matches(Object span, String action) {
        switch (action) {
            case "bold" :
                return span instanceof StyleSpan && ((StyleSpan) span).getStyle() == Typeface.BOLD;
            case "italic" :
                return span instanceof StyleSpan
                        && ((StyleSpan) span).getStyle() == Typeface.ITALIC;
            case "underline" :
                return span instanceof UnderlineSpan;
            case "strike" :
                return span instanceof StrikethroughSpan;
            case "inlineCode" :
                return span instanceof RichTextSpans.Code && !((RichTextSpans.Code) span).block;
            default :
                return false;
        }
    }

    private Object inlineSpan(String action) {
        switch (action) {
            case "bold" :
                return new StyleSpan(Typeface.BOLD);
            case "italic" :
                return new StyleSpan(Typeface.ITALIC);
            case "underline" :
                return new UnderlineSpan();
            case "strike" :
                return new StrikethroughSpan();
            default :
                return new RichTextSpans.Code();
        }
    }

    /** 只切换选中部分，保留跨越选区的格式左右两段。 */
    private void toggleInline(String action, int start, int end) {
        Editable text = getText();
        // 多个相邻 Span 也可能共同覆盖选区；不能只检查某一个是否单独覆盖。
        int coveredUntil = start;
        Object[] spans = text.getSpans(start, end, Object.class);
        java.util.Arrays.sort(spans,
                (left, right) -> text.getSpanStart(left) - text.getSpanStart(right));
        for (Object span : spans) {
            if (matches(span, action) && text.getSpanStart(span) <= coveredUntil) {
                coveredUntil = Math.max(coveredUntil, text.getSpanEnd(span));
            }
        }
        boolean covered = coveredUntil >= end;
        for (Object span : spans) {
            if (!matches(span, action)) {
                continue;
            }
            int a = text.getSpanStart(span), b = text.getSpanEnd(span);
            text.removeSpan(span);
            if (a < start) {
                text.setSpan(inlineSpan(action), a, start, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (b > end) {
                text.setSpan(inlineSpan(action), end, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        if (!covered) {
            // 选区边界不继续扩张，之后在选区外输入不会沿用本次格式。
            text.setSpan(inlineSpan(action), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    /** 行内样式只作用于选区；列表、引用、代码块按选区覆盖的自然段处理。 */
    public void performFormat(String action) {
        // 取消不稳定的自定义历史和段落字号功能；旧笔记格式仍可读取。
        if ("undo".equals(action) || "redo".equals(action) || "task".equals(action)
                || action.matches("h[1-6]")) {
            return;
        }
        int a = start(), b = end();
        if (a == b && !"rule".equals(action)) {
            Toast.makeText(getContext(), "请先选中需要设置格式的文字", Toast.LENGTH_SHORT).show();
            return;
        }
        mChanging = true;
        if ("bold".equals(action) || "italic".equals(action) || "underline".equals(action)
                || "strike".equals(action) || "inlineCode".equals(action)) {
            toggleInline(action, a, b);
        } else if ("rule".equals(action)) {
            getText().replace(a, b, "\n\uFFFC\n");
            getText().setSpan(new RichTextSpans.Rule(contentWidth()), a + 1, a + 2,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            setSelection(a + 3);
        } else {
            applyParagraph(action, a, b);
        }
        mChanging = false;
        requestLayout();
        invalidate();
    }

    private boolean paragraphSpan(Object span) {
        return span instanceof RichTextSpans.Heading || span instanceof RichTextSpans.ListMark
                || span instanceof RichTextSpans.Task || span instanceof RichTextSpans.TaskStyle
                || span instanceof QuoteSpan || span instanceof RichTextSpans.CodeBlock
                || span instanceof RichTextSpans.Code && ((RichTextSpans.Code) span).block;
    }

    private void clearParagraph(int a, int b) {
        for (Object span : getText().getSpans(a, b, Object.class)) {
            if (!paragraphSpan(span)) {
                continue;
            }
            int oldStart = getText().getSpanStart(span), oldEnd = getText().getSpanEnd(span);
            // getSpans 包含贴着边界的相邻 Span，不能因此清除上一行或下一行的格式。
            if (a < b && (oldEnd <= a || oldStart >= b) && oldStart != oldEnd) {
                continue;
            }
            if (a == b && oldStart != oldEnd && (oldStart > a || oldEnd <= a)) {
                continue;
            }
            getText().removeSpan(span);
            // 不影响选区之外的段落；多行引用或代码块按原范围保留其余部分。
            if (oldStart < a) {
                getText().setSpan(span, oldStart, a, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (oldEnd > b) {
                Object copy = copyParagraphSpan(span);
                if (copy != null) {
                    getText().setSpan(copy, b, oldEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }
    }

    private Object copyParagraphSpan(Object span) {
        if (span instanceof QuoteSpan) {
            return new QuoteSpan(0xff94a3b8);
        }
        if (span instanceof RichTextSpans.CodeBlock) {
            return new RichTextSpans.CodeBlock(NoteCategories.dp(getContext(), 12));
        }
        if (span instanceof RichTextSpans.Heading) {
            return new RichTextSpans.Heading(((RichTextSpans.Heading) span).level);
        }
        if (span instanceof RichTextSpans.Code) {
            return new RichTextSpans.Code(true);
        }
        return null;
    }

    private void applyParagraph(String action, int from, int to) {
        int first = lineStart(from);
        int last = lineEnd(to > from && getText().charAt(to - 1) == '\n' ? to - 1 : to);
        int number = 1;
        for (int a = first; a <= last;) {
            int b = lineEnd(a);
            clearParagraph(a, b);
            Object span = null;
            if ("bullet".equals(action)) {
                span = new RichTextSpans.ListMark(0, NoteCategories.dp(getContext(), 32));
            } else if ("ordered".equals(action)) {
                span = new RichTextSpans.ListMark(number++, NoteCategories.dp(getContext(), 32));
            } else if ("quote".equals(action)) {
                span = new QuoteSpan(0xff94a3b8);
            } else if ("code".equals(action)) {
                span = new RichTextSpans.CodeBlock(NoteCategories.dp(getContext(), 12));
                getText().setSpan(new RichTextSpans.Code(true), a, b,
                        Spanned.SPAN_INCLUSIVE_INCLUSIVE);
            }
            if (span != null) {
                putParagraph(span, a, b);
            }
            if (b >= last) {
                break;
            }
            a = b + 1;
        }
    }

    private void putParagraph(Object span, int a, int b) {
        getText().setSpan(span, a, b, Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        if (span instanceof RichTextSpans.Task) {
            getText().setSpan(new RichTextSpans.TaskStyle((RichTextSpans.Task) span), a, b,
                    Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        }
    }

    /** 回车沿用列表或引用；空列表再次回车退出，避免无限生成空项目。 */
    private void continueParagraph(int newline) {
        int a = lineStart(newline);
        Object continuation = null;
        for (Object span : getText().getSpans(a, newline, Object.class)) {
            if (!paragraphSpan(span)) {
                continue;
            }
            if (span instanceof RichTextSpans.ListMark) {
                int n = ((RichTextSpans.ListMark) span).number;
                continuation = new RichTextSpans.ListMark(n == 0 ? 0 : n + 1,
                        NoteCategories.dp(getContext(), 32));
            } else if (span instanceof QuoteSpan || span instanceof RichTextSpans.CodeBlock) {
                continuation = copyParagraphSpan(span);
            }
            int spanStart = getText().getSpanStart(span);
            if (spanStart == newline) {
                getText().removeSpan(span);
            } else {
                getText().setSpan(span, spanStart, newline, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        if (getText().subSequence(a, newline).toString().trim().isEmpty() && continuation != null) {
            clearParagraph(a, newline);
            getText().delete(newline, newline + 1);
            setSelection(a);
        } else if (continuation != null) {
            putParagraph(continuation, newline + 1, newline + 1);
            if (continuation instanceof RichTextSpans.CodeBlock) {
                getText().setSpan(new RichTextSpans.Code(true), newline + 1, newline + 1,
                        Spanned.SPAN_INCLUSIVE_INCLUSIVE);
            }
        }
    }

    /** 只解析光标所在行，不在每次输入时重新扫描整篇长笔记。 */
    private void convertMarkdown(int cursor) {
        int a = lineStart(cursor);
        if (cursor - a > 4096) {
            return;
        }
        String line = getText().subSequence(a, cursor).toString();
        String paragraph = null;
        if (line.matches("[-*] ")) {
            paragraph = "bullet";
        } else if (line.matches("[0-9]+\\. ")) {
            paragraph = "ordered";
        } else if ("> ".equals(line)) {
            paragraph = "quote";
        } else if ("``` ".equals(line)) {
            paragraph = "code";
        }
        if (paragraph != null) {
            getText().delete(a, cursor);
            applyParagraph(paragraph, a, a);
            setSelection(a);
            return;
        }
        // 优先匹配双符号，避免把 **粗体** 误识别为单星号斜体。
        String[] expressions = {"\\*\\*([^*\\n]+)\\*\\*$", "__([^_\\n]+)__$", "~~([^~\\n]+)~~$",
                "\\+\\+([^+\\n]+)\\+\\+$", "`([^`\\n]+)`$", "(?<!\\*)\\*([^*\\n]+)\\*$",
                "(?<!_)_([^_\\n]+)_$"};
        String[] actions = {"bold", "bold", "strike", "underline", "inlineCode", "italic",
                "italic"};
        for (int i = 0; i < expressions.length; i++) {
            Matcher match = Pattern.compile(expressions[i]).matcher(line);
            if (!match.find()) {
                continue;
            }
            int start = a + match.start();
            String content = match.group(1);
            getText().replace(start, cursor, content);
            getText().setSpan(inlineSpan(actions[i]), start, start + content.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            setSelection(start + content.length());
            return;
        }
    }

    public void insertLink(String label, String url, int a, int b) {
        mChanging = true;
        a = Math.max(0, Math.min(a, length()));
        b = Math.max(a, Math.min(b, length()));
        // 替换旧链接的一部分时拆开旧范围，避免同一文字叠加两个不同地址。
        if (a < b) {
            for (URLSpan old : getText().getSpans(a, b, URLSpan.class)) {
                int start = getText().getSpanStart(old);
                int end = getText().getSpanEnd(old);
                getText().removeSpan(old);
                if (start < a) {
                    getText().setSpan(new URLSpan(old.getURL()), start, a,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                if (end > b) {
                    getText().setSpan(new URLSpan(old.getURL()), b, end,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }
        getText().replace(a, b, label);
        getText().setSpan(new URLSpan(url), a, a + label.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        setSelection(a + label.length());
        mChanging = false;
    }

    public void insertImage(String fileName, int position) {
        mChanging = true;
        int a = Math.max(0, Math.min(position, length()));
        getText().insert(a, "\n\uFFFC\n");
        getText().setSpan(new RichTextSpans.LocalImage(getContext(), fileName, contentWidth()),
                a + 1, a + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        setSelection(a + 3);
        mChanging = false;
    }

    /** 仅接管四种格式快捷键，其余按键交还系统输入框处理。 */
    public boolean handleShortcut(KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN || !event.isCtrlPressed()) {
            return false;
        }
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_B :
                performFormat("bold");
                return true;
            case KeyEvent.KEYCODE_I :
                performFormat("italic");
                return true;
            case KeyEvent.KEYCODE_U :
                performFormat("underline");
                return true;
            case KeyEvent.KEYCODE_S :
                if (event.isShiftPressed()) {
                    performFormat("strike");
                    return true;
                }
                return false;
            default :
                return false;
        }
    }

    @Override
    public boolean onKeyShortcut(int keyCode, KeyEvent event) {
        return handleShortcut(event) || super.onKeyShortcut(keyCode, event);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            mDownX = event.getX();
            mDownY = event.getY();
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP && getLayout() != null
                && event.getEventTime() - event.getDownTime() < android.view.ViewConfiguration
                        .getLongPressTimeout()
                && Math.abs(event.getX() - mDownX)
                        + Math.abs(event.getY() - mDownY) < NoteCategories.dp(getContext(), 10)) {
            int line = getLayout().getLineForVertical(
                    Math.max(0, (int) event.getY() + getScrollY() - getTotalPaddingTop()));
            float x = event.getX() + getScrollX() - getTotalPaddingLeft();
            float y = event.getY() + getScrollY() - getTotalPaddingTop();
            int offset = getLayout().getOffsetForHorizontal(line, x);
            // 最近字符位置可能落在链接边界；先排除正文行外的空白区域。
            boolean insideText = y >= getLayout().getLineTop(line)
                    && y < getLayout().getLineBottom(line) && x >= getLayout().getLineLeft(line)
                    && x < getLayout().getLineRight(line);
            if (!hasSelection() && insideText) {
                for (URLSpan link : getText().getSpans(offset, offset, URLSpan.class)) {
                    if (offset < getText().getSpanStart(link)
                            || offset >= getText().getSpanEnd(link)) {
                        continue;
                    }
                    try {
                        getContext().startActivity(
                                new Intent(Intent.ACTION_VIEW, Uri.parse(link.getURL())));
                    } catch (android.content.ActivityNotFoundException e) {
                        Toast.makeText(getContext(), "没有可打开链接的浏览器", Toast.LENGTH_SHORT).show();
                    }
                    return true;
                }
            }
        }
        return super.onTouchEvent(event);
    }
}
