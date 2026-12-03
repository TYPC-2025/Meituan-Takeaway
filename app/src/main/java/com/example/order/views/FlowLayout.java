package com.example.order.views;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/** 简单的可换行流式布局：子标签按宽度自动折行。 */
public class FlowLayout extends LinearLayout {
    private final List<List<View>> rows = new ArrayList<>();
    private final List<Integer> rowHeights = new ArrayList<>();

    public FlowLayout(Context context) { super(context); setOrientation(VERTICAL); }
    public FlowLayout(Context context, AttributeSet attrs) { super(context, attrs); setOrientation(VERTICAL); }

    public List<View> getChildren() {
        List<View> children = new ArrayList<>();
        for (int i = 0; i < getChildCount(); i++) children.add(getChildAt(i));
        return children;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        rows.clear(); rowHeights.clear();
        int widthSize = MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight();
        List<View> row = new ArrayList<>();
        int rowWidth = 0, rowHeight = 0;
        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            measureChild(child, widthMeasureSpec, heightMeasureSpec);
            int childW = child.getMeasuredWidth(), childH = child.getMeasuredHeight();
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) child.getLayoutParams();
            int marginW = lp.leftMargin + lp.rightMargin;
            int marginH = lp.topMargin + lp.bottomMargin;
            if (rowWidth + childW + marginW > widthSize && !row.isEmpty()) {
                rows.add(row); rowHeights.add(rowHeight);
                row = new ArrayList<>(); rowWidth = 0; rowHeight = 0;
            }
            row.add(child); rowWidth += childW + marginW;
            rowHeight = Math.max(rowHeight, childH + marginH);
        }
        if (!row.isEmpty()) { rows.add(row); rowHeights.add(rowHeight); }

        int totalHeight = getPaddingTop() + getPaddingBottom();
        for (int h : rowHeights) totalHeight += h;
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec),
                resolveSize(totalHeight, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int x = getPaddingLeft(), y = getPaddingTop();
        int rowIndex = 0;
        for (List<View> row : rows) {
            int rowHeight = rowHeights.get(rowIndex++);
            x = getPaddingLeft();
            for (View child : row) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) child.getLayoutParams();
                int left = x + lp.leftMargin, top = y + lp.topMargin;
                child.layout(left, top, left + child.getMeasuredWidth(), top + child.getMeasuredHeight());
                x += child.getMeasuredWidth() + lp.leftMargin + lp.rightMargin;
            }
            y += rowHeight;
        }
    }
}
