package com.example.android.notepad;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.text.Spannable;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.CharacterStyle;
import android.text.style.ImageSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.LineBackgroundSpan;
import android.text.style.MetricAffectingSpan;
import android.text.style.ReplacementSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.text.style.URLSpan;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;

/** 原生富文本的绘制与格式编解码。只保存已知 Span，不执行外部标记或脚本。 */
final class RichTextSpans {
    private RichTextSpans() {
    }
    // 标题和任务 Span 仅用于读取早期测试笔记；当前工具栏不再提供创建入口。
    static final class Heading extends MetricAffectingSpan {
        final int level;
        Heading(int level) {
            this.level = Math.max(1, Math.min(6, level));
        }

        private void apply(TextPaint paint) {
            float[] scales = {1.65f, 1.45f, 1.28f, 1.16f, 1.08f, 1f};
            paint.setTextSize(paint.getTextSize() * scales[level - 1]);
            paint.setTypeface(Typeface.create(paint.getTypeface(), Typeface.BOLD));
        }

        @Override
        public void updateDrawState(TextPaint paint) {
            apply(paint);
        }

        @Override
        public void updateMeasureState(TextPaint paint) {
            apply(paint);
        }
    }
    static final class Code extends MetricAffectingSpan {
        final boolean block;
        Code() {
            this(false);
        }

        Code(boolean block) {
            this.block = block;
        }

        @Override
        public void updateDrawState(TextPaint paint) {
            updateMeasureState(paint);
            paint.bgColor = Color.rgb(241, 245, 249);
        }

        @Override
        public void updateMeasureState(TextPaint paint) {
            paint.setTypeface(Typeface.MONOSPACE);
        }
    }
    static final class CodeBlock implements LeadingMarginSpan, LineBackgroundSpan {
        final int padding;
        CodeBlock(int padding) {
            this.padding = padding;
        }

        @Override
        public int getLeadingMargin(boolean first) {
            return padding;
        }

        @Override
        public void drawLeadingMargin(Canvas c, Paint p, int x, int dir, int top, int baseline,
                int bottom, CharSequence text, int start, int end, boolean first,
                android.text.Layout layout) {
        }

        @Override
        public void drawBackground(Canvas c, Paint p, int left, int right, int top, int baseline,
                int bottom, CharSequence text, int start, int end, int line) {
            int color = p.getColor();
            p.setColor(Color.rgb(241, 245, 249));
            c.drawRect(left, top, right, bottom, p);
            p.setColor(color);
        }
    }
    /** 列表标记与正文分开绘制，编辑、搜索和复制正文时不混入装饰字符。 */
    static class ListMark implements LeadingMarginSpan {
        final int number; // 0 表示圆点，其余为有序列表的编号。
        final int size;
        ListMark(int number, int size) {
            this.number = number;
            this.size = size;
        }

        @Override
        public int getLeadingMargin(boolean first) {
            return size;
        }

        @Override
        public void drawLeadingMargin(Canvas c, Paint p, int x, int dir, int top, int baseline,
                int bottom, CharSequence text, int start, int end, boolean first,
                android.text.Layout layout) {
            if (!first || !(text instanceof Spanned)
                    || start != ((Spanned) text).getSpanStart(this)) {
                return;
            }
            if (number == 0) {
                c.drawCircle(x + dir * size * .35f, (top + bottom) / 2f, Math.max(2, size * .07f),
                        p);
            } else {
                c.drawText(number + ".", x, baseline, p);
            }
        }
    }
    static final class Task implements LeadingMarginSpan {
        boolean checked;
        final int size;
        Task(boolean checked, int size) {
            this.checked = checked;
            this.size = size;
        }

        @Override
        public int getLeadingMargin(boolean first) {
            return size;
        }

        @Override
        public void drawLeadingMargin(Canvas c, Paint p, int x, int dir, int top, int baseline,
                int bottom, CharSequence text, int start, int end, boolean first,
                android.text.Layout layout) {
            if (!first || !(text instanceof Spanned)
                    || start != ((Spanned) text).getSpanStart(this)) {
                return;
            }
            int saved = c.save();
            Paint box = new Paint(Paint.ANTI_ALIAS_FLAG);
            float edge = size * .62f;
            float y = baseline + p.getFontMetrics().ascent * .78f;
            box.setColor(checked ? Color.rgb(37, 99, 235) : Color.rgb(82, 97, 118));
            box.setStrokeWidth(Math.max(2, size * .055f));
            box.setStyle(Paint.Style.STROKE);
            c.drawRect(x, y, x + edge, y + edge, box);
            if (checked) {
                c.drawLine(x + edge * .18f, y + edge * .5f, x + edge * .42f, y + edge * .76f, box);
                c.drawLine(x + edge * .42f, y + edge * .76f, x + edge * .85f, y + edge * .22f, box);
            }
            c.restoreToCount(saved);
        }
    }
    /** 与具体任务关联，取消完成时只移除任务效果，不影响用户手动设置的删除线。 */
    static final class TaskStyle extends CharacterStyle {
        final Task task;
        TaskStyle(Task task) {
            this.task = task;
        }

        @Override
        public void updateDrawState(TextPaint paint) {
            if (task.checked) {
                paint.setStrikeThruText(true);
                paint.setColor(Color.rgb(100, 116, 139));
            }
        }
    }
    static final class Rule extends ReplacementSpan {
        int width;
        Rule(int width) {
            this.width = width;
        }

        @Override
        public int getSize(Paint p, CharSequence text, int start, int end,
                Paint.FontMetricsInt fm) {
            return width;
        }

        @Override
        public void draw(Canvas c, CharSequence text, int start, int end, float x, int top, int y,
                int bottom, Paint paint) {
            Paint line = new Paint(paint);
            line.setColor(Color.rgb(148, 163, 184));
            line.setStrokeWidth(2);
            c.drawLine(x, (top + bottom) / 2f, x + width, (top + bottom) / 2f, line);
        }
    }
    static final class LocalImage extends ImageSpan {
        final String fileName;
        LocalImage(Context context, String fileName, int width) {
            super(drawable(context, fileName, width));
            this.fileName = fileName;
        }

        private static BitmapDrawable drawable(Context context, String fileName, int width) {
            // 仅允许读取应用导入的图片名，格式数据不能任意访问本机路径。
            if (!fileName.matches("[a-f0-9-]+\\.jpg")) {
                throw new IllegalArgumentException("Invalid image name");
            }
            File file = new File(context.getFilesDir(), "note_images/" + fileName);
            Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
            if (bitmap == null) {
                throw new IllegalArgumentException("Image missing");
            }
            BitmapDrawable drawable = new BitmapDrawable(context.getResources(), bitmap);
            int fit = Math.max(1, Math.min(width, bitmap.getWidth()));
            drawable.setBounds(0, 0, fit,
                    Math.max(1, Math.round((float) bitmap.getHeight() * fit / bitmap.getWidth())));
            return drawable;
        }
    }
    /** 仅持久化支持的 Span 类型，忽略系统选区、输入法组合区等临时标记。 */
    static String encode(Spanned text) {
        try {
            JSONArray spans = new JSONArray();
            for (Object span : text.getSpans(0, text.length(), Object.class)) {
                JSONObject entry = new JSONObject();
                String type;
                if (span instanceof StyleSpan) {
                    type = "style";
                    entry.put("value", ((StyleSpan) span).getStyle());
                } else if (span instanceof UnderlineSpan) {
                    type = "underline";
                } else if (span instanceof StrikethroughSpan) {
                    type = "strike";
                } else if (span instanceof Heading) {
                    type = "heading";
                    entry.put("value", ((Heading) span).level);
                } else if (span instanceof Task) {
                    type = "task";
                    entry.put("checked", ((Task) span).checked);
                } else if (span instanceof ListMark) {
                    type = "list";
                    entry.put("value", ((ListMark) span).number);
                } else if (span instanceof android.text.style.QuoteSpan) {
                    type = "quote";
                } else if (span instanceof Code) {
                    type = ((Code) span).block ? "blockCode" : "code";
                } else if (span instanceof CodeBlock) {
                    type = "codeBlock";
                } else if (span instanceof Rule) {
                    type = "rule";
                } else if (span instanceof LocalImage) {
                    type = "image";
                    entry.put("file", ((LocalImage) span).fileName);
                } else if (span instanceof URLSpan) {
                    type = "url";
                    entry.put("url", ((URLSpan) span).getURL());
                } else {
                    continue;
                }
                entry.put("type", type);
                entry.put("start", text.getSpanStart(span));
                entry.put("end", text.getSpanEnd(span));
                entry.put("flags", text.getSpanFlags(span) & Spanned.SPAN_POINT_MARK_MASK);
                spans.put(entry);
            }
            return new JSONObject().put("version", 1).put("text", text.toString())
                    .put("spans", spans).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 按白名单恢复格式；JSON 损坏或图片缺失时仍保留可编辑的纯文本正文。 */
    static void decode(Context context, Spannable text, String encoded, int width) {
        if (encoded == null || encoded.isEmpty()) {
            return;
        }
        try {
            JSONObject document = new JSONObject(encoded);
            // 外部旧客户端改过纯文本时，不能把过期格式错贴到新的文字位置。
            if (!text.toString().equals(document.optString("text"))) {
                return;
            }
            JSONArray spans = document.optJSONArray("spans");
            if (spans == null) {
                return;
            }
            for (int i = 0; i < spans.length(); i++) {
                JSONObject entry = spans.getJSONObject(i);
                int start = entry.optInt("start", -1), end = entry.optInt("end", -1);
                if (start < 0 || end < start || end > text.length()) {
                    continue;
                }
                Object span = null;
                String type = entry.optString("type");
                switch (type) {
                    case "style" :
                        span = new StyleSpan(entry.optInt("value", Typeface.BOLD));
                        break;
                    case "underline" :
                        span = new UnderlineSpan();
                        break;
                    case "strike" :
                        span = new StrikethroughSpan();
                        break;
                    case "heading" :
                        span = new Heading(entry.optInt("value", 1));
                        break;
                    case "task" :
                        span = new Task(entry.optBoolean("checked"),
                                NoteCategories.dp(context, 28));
                        break;
                    case "list" :
                        span = new ListMark(entry.optInt("value"), NoteCategories.dp(context, 32));
                        break;
                    case "quote" :
                        span = new android.text.style.QuoteSpan(0xff94a3b8);
                        break;
                    case "code" :
                        span = new Code();
                        break;
                    case "blockCode" :
                        span = new Code(true);
                        break;
                    case "codeBlock" :
                        span = new CodeBlock(NoteCategories.dp(context, 12));
                        break;
                    case "rule" :
                        span = new Rule(width);
                        break;
                    case "image" :
                        try {
                            span = new LocalImage(context, entry.optString("file"), width);
                        } catch (IllegalArgumentException ignored) { /* 保留图片占位文字，正文仍可编辑。 */
                        }
                        break;
                    case "url" :
                        String url = entry.optString("url");
                        if (url.matches("(?i)https?://.+")) {
                            span = new URLSpan(url);
                        }
                        break;
                    default :
                        break;
                }
                if (span != null) {
                    int flags = entry.optInt("flags", Spanned.SPAN_INCLUSIVE_INCLUSIVE);
                    if (flags != Spanned.SPAN_INCLUSIVE_EXCLUSIVE
                            && flags != Spanned.SPAN_INCLUSIVE_INCLUSIVE
                            && flags != Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                            && flags != Spanned.SPAN_EXCLUSIVE_INCLUSIVE) {
                        flags = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
                    }
                    if (span instanceof ImageSpan || span instanceof Rule
                            || span instanceof URLSpan) {
                        flags = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
                    }
                    if (start == end && flags == Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) {
                        continue;
                    }
                    text.setSpan(span, start, end, flags);
                    if (span instanceof Task) {
                        text.setSpan(new TaskStyle((Task) span), start, end, flags);
                    }
                }
            }
        } catch (JSONException ignored) { /* 无效格式不影响读取旧笔记纯文本。 */
        }
    }
}
