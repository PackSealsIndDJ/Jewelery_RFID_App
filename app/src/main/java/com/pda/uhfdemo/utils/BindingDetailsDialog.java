package com.pda.uhfdemo.utils;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.pda.uhfdemo.R;
import com.pda.uhfdemo.entity.BindInfo;

public final class BindingDetailsDialog {

    private BindingDetailsDialog() {
    }

    public static void show(Context context, BindInfo binding) {
        String epc = binding == null ? null : binding.getEpc();
        boolean hasEpc = epc != null && !epc.trim().isEmpty();
        String goodsName = binding == null ? null : binding.getName();
        if (goodsName == null || goodsName.trim().isEmpty()) {
            goodsName = context.getString(R.string.bind_no_goods_info);
        }

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int horizontalPadding = dp(context, 24);
        content.setPadding(horizontalPadding, dp(context, 8), horizontalPadding, dp(context, 8));

        TextView epcLabel = createLabel(context, R.string.bind_details_epc_label);
        content.addView(epcLabel, matchWidthWrapHeight());

        TextView epcValue = new TextView(context);
        epcValue.setText(hasEpc ? epc : context.getString(R.string.bind_invalid_epc));
        epcValue.setTextIsSelectable(true);
        epcValue.setSingleLine(true);
        epcValue.setGravity(Gravity.CENTER_VERTICAL);
        HorizontalScrollView epcScroll = new HorizontalScrollView(context);
        epcScroll.setFillViewport(true);
        epcScroll.addView(epcValue, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams epcParams = matchWidthWrapHeight();
        epcParams.topMargin = dp(context, 4);
        content.addView(epcScroll, epcParams);

        TextView goodsLabel = createLabel(context, R.string.bind_details_goods_label);
        LinearLayout.LayoutParams goodsLabelParams = matchWidthWrapHeight();
        goodsLabelParams.topMargin = dp(context, 16);
        content.addView(goodsLabel, goodsLabelParams);

        TextView goodsValue = new TextView(context);
        goodsValue.setText(goodsName);
        goodsValue.setTextIsSelectable(true);
        LinearLayout.LayoutParams goodsValueParams = matchWidthWrapHeight();
        goodsValueParams.topMargin = dp(context, 4);
        content.addView(goodsValue, goodsValueParams);

        AlertDialog.Builder builder = new AlertDialog.Builder(context)
                .setTitle(R.string.bind_details_title)
                .setView(content)
                .setNegativeButton(R.string.bind_details_close, null);
        if (hasEpc) {
            builder.setPositiveButton(R.string.bind_copy_epc, null);
        }
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(ignored -> {
            if (hasEpc) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                    Object service = context.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (!(service instanceof ClipboardManager)) {
                        Toast.show(context.getString(R.string.bind_copy_failed));
                        return;
                    }
                    ClipboardManager clipboard = (ClipboardManager) service;
                    clipboard.setPrimaryClip(ClipData.newPlainText(
                            context.getString(R.string.bind_details_epc_label), epc));
                    Toast.show(context.getString(R.string.bind_copy_success));
                });
            }
        });
        dialog.show();
    }

    private static TextView createLabel(Context context, int textId) {
        TextView label = new TextView(context);
        label.setText(textId);
        label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return label;
    }

    private static LinearLayout.LayoutParams matchWidthWrapHeight() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }
}
