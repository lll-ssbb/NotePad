package com.example.android.notepad;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

/** 编辑工具的原生线条图标，使用统一的 24 × 24 坐标，兼容低版本 Android。 */
final class EditorIconDrawable extends Drawable {
    private final String mAction;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean mExpanded;

    EditorIconDrawable(String action) {
        mAction = action;
        mPaint.setColor(0xff40464e);
        mPaint.setStrokeWidth(1.8f);
        mPaint.setStrokeCap(Paint.Cap.ROUND);
        mPaint.setStrokeJoin(Paint.Join.ROUND);
    }

    void setExpanded(boolean expanded) {
        mExpanded = expanded;
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        int saved = canvas.save();
        canvas.translate(bounds.left, bounds.top);
        canvas.scale(bounds.width() / 24f, bounds.height() / 24f);
        mPaint.setStyle(Paint.Style.STROKE);
        switch (mAction) {
            case "image" :
                canvas.drawRoundRect(new android.graphics.RectF(3, 3, 21, 21), 2, 2, mPaint);
                canvas.drawCircle(8, 8, 1.5f, mPaint);
                path(canvas, 4, 18, 10, 12, 14, 16, 18, 11, 21, 14);
                break;
            case "link" :
                canvas.save();
                canvas.rotate(-40, 12, 12);
                canvas.drawRoundRect(new android.graphics.RectF(3, 8, 13, 16), 4, 4, mPaint);
                canvas.drawRoundRect(new android.graphics.RectF(11, 8, 21, 16), 4, 4, mPaint);
                canvas.restore();
                break;
            case "rule" :
                line(canvas, 3, 12, 21, 12);
                break;
            case "formats" :
                if (mExpanded) {
                    path(canvas, 5, 15, 12, 8, 19, 15);
                } else {
                    line(canvas, 3, 4, 21, 4);
                    line(canvas, 12, 4, 12, 21);
                }
                break;
            case "bold" :
            case "italic" :
            case "underline" :
            case "strike" :
                // B/I/U/S 是通用的排版符号，作为图标绘制，不显示按钮文字标签。
                mPaint.setStyle(Paint.Style.FILL);
                mPaint.setTypeface(Typeface.create("sans-serif",
                        "bold".equals(mAction)
                                ? Typeface.BOLD
                                : "italic".equals(mAction) ? Typeface.ITALIC : Typeface.NORMAL));
                mPaint.setTextSize(21);
                mPaint.setTextAlign(Paint.Align.CENTER);
                String symbol = "bold".equals(mAction)
                        ? "B"
                        : "italic".equals(mAction) ? "I" : "underline".equals(mAction) ? "U" : "S";
                canvas.drawText(symbol, 12, 19, mPaint);
                mPaint.setStyle(Paint.Style.STROKE);
                if ("underline".equals(mAction)) {
                    line(canvas, 5, 22, 19, 22);
                }
                if ("strike".equals(mAction)) {
                    line(canvas, 4, 12, 20, 12);
                }
                break;
            case "bullet" :
            case "ordered" :
                for (int i = 0; i < 3; i++) {
                    int y = 5 + i * 7;
                    line(canvas, 9, y, 21, y);
                    if ("bullet".equals(mAction)) {
                        mPaint.setStyle(Paint.Style.FILL);
                        canvas.drawCircle(3, y, 1.3f, mPaint);
                        mPaint.setStyle(Paint.Style.STROKE);
                    } else {
                        mPaint.setStyle(Paint.Style.FILL);
                        mPaint.setTypeface(Typeface.DEFAULT);
                        mPaint.setTextSize(7);
                        mPaint.setTextAlign(Paint.Align.CENTER);
                        canvas.drawText(Integer.toString(i + 1), 3, y + 2.5f, mPaint);
                        mPaint.setStyle(Paint.Style.STROKE);
                    }
                }
                break;
            case "quote" :
                for (int x : new int[]{4, 14}) {
                    path(canvas, x + 5, 6, x, 6, x, 13, x + 5, 13, x + 5, 17, x + 2, 20);
                }
                break;
            case "inlineCode" :
            case "code" :
                path(canvas, 8, 7, 3, 12, 8, 17);
                path(canvas, 16, 7, 21, 12, 16, 17);
                line(canvas, 14, 5, 10, 19);
                if ("code".equals(mAction)) {
                    line(canvas, 3, 2, 21, 2);
                    line(canvas, 3, 22, 21, 22);
                }
                break;
            case "copyCode" :
                canvas.drawRoundRect(new android.graphics.RectF(8, 7, 21, 21), 2, 2, mPaint);
                path(canvas, 16, 4, 16, 2, 3, 2, 3, 16, 5, 16);
                break;
            case "paragraph" :
                line(canvas, 4, 4, 18, 4);
                line(canvas, 11, 4, 8, 17);
                path(canvas, 13, 19, 18, 14, 22, 18, 18, 22, 13, 22, 11, 20);
                break;
            default :
                break;
        }
        canvas.restoreToCount(saved);
    }

    private void line(Canvas canvas, float x1, float y1, float x2, float y2) {
        canvas.drawLine(x1, y1, x2, y2, mPaint);
    }

    private void path(Canvas canvas, float... points) {
        Path path = new Path();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) {
            path.lineTo(points[i], points[i + 1]);
        }
        canvas.drawPath(path, mPaint);
    }

    @Override
    public void setAlpha(int alpha) {
        mPaint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        mPaint.setColorFilter(filter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    @Override
    public int getIntrinsicWidth() {
        return 24;
    }

    @Override
    public int getIntrinsicHeight() {
        return 24;
    }
}
