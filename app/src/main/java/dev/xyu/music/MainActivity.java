package dev.xyu.music;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(248, 249, 252));
        getWindow().setNavigationBarColor(Color.rgb(248, 249, 252));
        getWindow().getDecorView().setSystemUiVisibility(
                android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(24), dp(48), dp(24), dp(24));
        page.setBackgroundColor(Color.rgb(248, 249, 252));

        TextView title = new TextView(this);
        title.setText("XYU Music");
        title.setTextColor(Color.rgb(27, 34, 48));
        title.setTextSize(30);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        page.addView(title, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("你的音乐，由你选择音源");
        subtitle.setTextColor(Color.rgb(100, 110, 128));
        subtitle.setTextSize(16);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subtitleParams = matchWrap();
        subtitleParams.topMargin = dp(10);
        page.addView(subtitle, subtitleParams);

        TextView status = new TextView(this);
        status.setText("项目骨架已就绪" + System.lineSeparator() + "音源导入与播放功能正在开发中");
        status.setTextColor(Color.rgb(67, 77, 96));
        status.setTextSize(16);
        status.setGravity(Gravity.CENTER);
        status.setLineSpacing(dp(8), 1f);
        status.setPadding(dp(20), dp(24), dp(20), dp(24));
        status.setBackgroundColor(Color.WHITE);
        LinearLayout.LayoutParams statusParams = matchWrap();
        statusParams.topMargin = dp(40);
        page.addView(status, statusParams);

        TextView footer = new TextView(this);
        footer.setText("首版计划：搜索 · 播放 · 队列 · 收藏 · 歌词");
        footer.setTextColor(Color.rgb(112, 120, 136));
        footer.setTextSize(13);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerParams = matchWrap();
        footerParams.topMargin = dp(20);
        page.addView(footer, footerParams);

        setContentView(page);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
