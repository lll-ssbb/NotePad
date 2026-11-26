package com.example.android.notepad;
import android.content.Context;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
/** 固定在编辑区域底部；窗口随输入法缩小时，工具栏自然位于键盘上方。 */
public class EditorToolbar extends LinearLayout {
    /** 工具栏不直接读写笔记，通过回调交由编辑页统一分发动作。 */
    public interface OnAction {
        void run(String action);
    }
    private OnAction mListener;
    private final HorizontalScrollView mFormats;
    public EditorToolbar(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        View divider = new View(context);
        divider.setBackgroundColor(0xffdce2e9);
        addView(divider, new LayoutParams(-1, NoteCategories.dp(context, 1)));
        mFormats = new HorizontalScrollView(context);
        mFormats.setHorizontalScrollBarEnabled(false);
        LinearLayout formats = new LinearLayout(context);
        String[] labels = {
            "B", "I", "U", "S",
            "无序列表", "有序列表", "引用", "行内代码", "代码块", "复制代码", "清除段落格式"
        };
        String[] actions = {
            "bold", "italic",
            "underline", "strike", "bullet", "ordered", "quote", "inlineCode", "code",
            "copyCode", "paragraph"
        };
        for (int i = 0; i < labels.length; i++) {
            addButton(formats, labels[i], actions[i], false);
        }
        mFormats.addView(formats);
        mFormats.setVisibility(GONE);
        addView(mFormats, new LayoutParams(-1, -2));
        LinearLayout main = new LinearLayout(context);
        String[] mainLabels = {
            "图片", "链接", "分割线", "T"
        };
        String[] mainActions = {
            "image", "link", "rule", "formats"
        };
        for (int i = 0; i < mainLabels.length; i++) {
            addButton(main, mainLabels[i], mainActions[i], true);
        }
        addView(main, new LayoutParams(-1, -2));
    }
    public void setOnAction(OnAction listener) {
        mListener = listener;
    }
    /** 常驻栏等宽分配；格式栏允许横向滚动，避免小屏幕将文字挤出屏幕。 */
    private void addButton(LinearLayout row, String label, String action, boolean weighted) {
        TextView button = new TextView(getContext());
        button.setText(label);
        String description = label;
        switch (action) {
            case "formats":
                description = "展开或收起文字格式";
                break;
            case "bold":
                description = "加粗选中文字";
                break;
            case "italic":
                description = "倾斜选中文字";
                break;
            case "underline":
                description = "选中文字添加下划线";
                break;
            case "strike":
                description = "选中文字添加删除线";
                break;
            default:
                break;
        }
        button.setContentDescription(description);
        button.setGravity(Gravity.CENTER);
        button.setTextSize(14);
        button.setTextColor(0xff334155);
        int padding = NoteCategories.dp(getContext(), 12);
        button.setPadding(padding, 0, padding, 0);
        button.setMinWidth(NoteCategories.dp(getContext(), 48));
        button.setFocusable(false); // 点击工具时保留正文光标和输入法。
        android.util.TypedValue background = new android.util.TypedValue();
        getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, background, true);
        button.setBackgroundResource(background.resourceId);
        if ("bold".equals(action)) {
            button.setTypeface(null, Typeface.BOLD);
        }
        if ("italic".equals(action)) {
            button.setTypeface(null, Typeface.ITALIC);
        }
        if ("underline".equals(action)) {
            button.setPaintFlags(button.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        }
        if ("strike".equals(action)) {
            button.setPaintFlags(button.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        }
        row.addView(button, new LayoutParams(weighted ? 0 : -2,
            NoteCategories.dp(getContext(), 48), weighted ? 1 : 0));
        button.setOnClickListener(view -> {
            if ("formats".equals(action)) {
                boolean show = mFormats.getVisibility() != VISIBLE;
                mFormats.setVisibility(show ? VISIBLE : GONE);
                button.setText(show ? "收起" : "T");
            } else if (mListener != null) {
                mListener.run(action);
            }
        });
    }
}
