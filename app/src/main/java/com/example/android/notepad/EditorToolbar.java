package com.example.android.notepad;
import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.Toast;
/** 固定在编辑区域底部；窗口随输入法缩小时，工具栏自然位于键盘上方。 */
public class EditorToolbar extends LinearLayout {
    /** 工具栏不直接读写笔记，通过回调交由编辑页统一分发动作。 */
    public interface OnAction {
        void run(String action);
    }
    private OnAction mListener;
    private final HorizontalScrollView mFormats;
    private android.animation.ValueAnimator mFormatAnimator;
    private boolean mFormatsExpanded;

    /** 从当前高度继续动画，快速反复点击时不会跳回起点或误隐藏新打开的工具栏。 */
    private void setFormatsExpanded(boolean expanded) {
        mFormatsExpanded = expanded;
        if (mFormatAnimator != null) {
            mFormatAnimator.cancel();
        }
        int from = mFormats.getVisibility() == GONE ? 0 : mFormats.getHeight();
        int to = expanded ? NoteCategories.dp(getContext(), 56) : 0;
        mFormats.setVisibility(VISIBLE);
        mFormatAnimator = android.animation.ValueAnimator.ofInt(from, to);
        mFormatAnimator.setDuration(180);
        mFormatAnimator.setInterpolator(new android.view.animation.DecelerateInterpolator());
        mFormatAnimator.addUpdateListener(animation -> {
            mFormats.getLayoutParams().height = (Integer) animation.getAnimatedValue();
            mFormats.requestLayout();
        });
        mFormatAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(android.animation.Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (!cancelled && !mFormatsExpanded) {
                    mFormats.setVisibility(GONE);
                }
            }
        });
        mFormatAnimator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (mFormatAnimator != null) {
            mFormatAnimator.cancel();
        }
        mFormats.getLayoutParams().height = NoteCategories.dp(getContext(), 56);
        mFormats.setVisibility(mFormatsExpanded ? VISIBLE : GONE);
        super.onDetachedFromWindow();
    }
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
        ImageButton button = new ImageButton(getContext());
        EditorIconDrawable icon = new EditorIconDrawable(action);
        button.setImageDrawable(icon);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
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
        int padding = NoteCategories.dp(getContext(), 14);
        button.setPadding(padding, padding, padding, padding);
        button.setFocusable(false); // 点击工具时保留正文光标和输入法。
        android.util.TypedValue background = new android.util.TypedValue();
        getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, background, true);
        button.setBackgroundResource(background.resourceId);
        row.addView(button, new LayoutParams(weighted ? 0 : NoteCategories.dp(getContext(), 52),
            NoteCategories.dp(getContext(), 56), weighted ? 1 : 0));
        // 图标保留完整读屏名称，长按可查看用途，不靠图形猜测功能。
        final String hint = description;
        button.setOnLongClickListener(view -> {
            Toast.makeText(getContext(), hint, Toast.LENGTH_SHORT).show();
            return true;
        });
        button.setOnClickListener(view -> {
            if ("formats".equals(action)) {
                boolean show = !mFormatsExpanded;
                setFormatsExpanded(show);
                icon.setExpanded(show);
                button.setSelected(show);
                button.setContentDescription(show ? "收起文字格式" : "展开文字格式");
            } else if (mListener != null) {
                mListener.run(action);
            }
        });
    }
}
