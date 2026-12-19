package io.github.raiven4ever.minnow;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import com.caverock.androidsvg.SVG;

final class Screen {
    static final int PAPER = 0xfff8f8f4, INK = 0xff20291f, MUTED = 0xff586457, GREEN = 0xff395f3b;
    final LinearLayout column;
    private final Activity activity;

    Screen(Activity activity) {
        this.activity = activity;
        activity.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(PAPER));
        activity.setContentView(R.layout.activity_main);
        column = activity.findViewById(R.id.column);
    }

    int dp(int n) { return Math.round(n * activity.getResources().getDisplayMetrics().density); }

    <T extends View> T add(T v, int margin, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(margin), dp(top), dp(margin), 0);
        column.addView(v, lp);
        return v;
    }

    void space() {
        column.addView(new Space(activity), new LinearLayout.LayoutParams(1, dp(16), 1));
    }

    private TextView label(String value, int size, int color, int weight) {
        TextView v = new TextView(activity);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER);
        String family = weight >= 900 ? "sans-serif-black" : weight == 500 ? "sans-serif-medium" : "sans-serif";
        v.setTypeface(Typeface.create(family, weight == 700 ? Typeface.BOLD : Typeface.NORMAL));
        return v;
    }

    TextView text(String value, int size, int color, int weight, int top) {
        return add(label(value, size, color, weight), 20, top);
    }

    void heading(String title) {
        text(title, 32, INK, 900, 10).setGravity(Gravity.START);
    }

    void icon(TextView v, String symbol, int color) {
        if (symbol == null) {
            v.setCompoundDrawables(null,null,null,null);
            return;
        }
        try {
            SVG svg = SVG.getFromAsset(activity.getAssets(), "symbols/" + symbol + ".svg");
            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(dp(24),dp(24),
                    android.graphics.Bitmap.Config.ARGB_8888);
            svg.setDocumentWidth(dp(24));
            svg.setDocumentHeight(dp(24));
            svg.renderToCanvas(new android.graphics.Canvas(bmp));
            android.graphics.drawable.BitmapDrawable d =
                    new android.graphics.drawable.BitmapDrawable(activity.getResources(), bmp);
            d.setTint(color);
            v.setCompoundDrawablePadding(dp(8));
            v.setCompoundDrawablesWithIntrinsicBounds(d,null,null,null);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    TextView action(String title, String symbol, boolean primary, Runnable click) {
        int color = click == null ? 0xff788074 : primary ? 0xffffffff : GREEN;
        TextView v = text(title, 18, color, 500, 12);
        v.setMinHeight(dp(58));
        v.setPadding(dp(16),dp(8),dp(16),dp(8));
        v.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33000000),
                new android.graphics.drawable.ColorDrawable(primary && click != null ? GREEN : 0xffe8ede4),null));
        icon(v, symbol, color);
        v.setEnabled(click != null);
        if (click != null) v.setOnClickListener(view -> click.run());
        v.setFocusable(true);
        return v;
    }

    TextView header(Runnable back) {
        LinearLayout row = add(new LinearLayout(activity), 10, 0);
        TextView home = label("",18,INK,500);
        home.setPadding(dp(12),0,0,0);
        icon(home,"arrow_back",INK);
        home.setContentDescription("Home");
        home.setOnClickListener(v -> back.run());
        home.setFocusable(true);
        row.addView(home, dp(48), dp(48));
        TextView title = label("Maia · 2000",18,INK,700);
        title.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(title,new LinearLayout.LayoutParams(0,-1,1));
        TextView progress = label("",18,GREEN,700);
        progress.setPadding(0,0,dp(10),0);
        row.addView(progress,-2,-1);
        return progress;
    }
}
