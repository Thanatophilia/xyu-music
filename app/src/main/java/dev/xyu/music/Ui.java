package dev.xyu.music;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared visual tokens and original vector icons for the Android interface. */
public final class Ui {
    public final Context context;
    public final boolean dark;
    public final int ink, secondary, accent, background, grouped, surface, fill, line, tint;
    public Ui(Context context) {
        this.context = context;
        dark = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        ink = Color.parseColor(dark ? "#F5F5F7" : "#1C1C1E");
        secondary = Color.parseColor(dark ? "#B5B5BA" : "#636366");
        accent = Color.parseColor(dark ? "#FF6077" : "#D92C43");
        background = Color.parseColor(dark ? "#000000" : "#FFFFFF");
        grouped = Color.parseColor(dark ? "#000000" : "#F2F2F7");
        surface = Color.parseColor(dark ? "#1C1C1E" : "#FFFFFF");
        fill = Color.parseColor(dark ? "#2C2C2E" : "#EFEFF4");
        line = Color.parseColor(dark ? "#38383A" : "#E5E5EA");
        tint = Color.parseColor(dark ? "#3E202A" : "#FCE9ED");
    }
    public int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    public LinearLayout column() { LinearLayout view = new LinearLayout(context); view.setOrientation(LinearLayout.VERTICAL); return view; }
    public LinearLayout row() { LinearLayout view = new LinearLayout(context); view.setGravity(Gravity.CENTER_VERTICAL); return view; }
    public GradientDrawable shape(int color,int radius) { GradientDrawable value = new GradientDrawable(); value.setColor(color); value.setCornerRadius(dp(radius)); return value; }
    public RippleDrawable ripple(int color,int radius) { return new RippleDrawable(ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x14000000),shape(color,radius),shape(Color.WHITE,radius)); }
    public TextView text(String value,int size,int color,boolean bold) {
        TextView view = new TextView(context); view.setText(value); view.setTextSize(Math.max(16,size)); view.setTextColor(color);
        view.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif",Typeface.NORMAL)); view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(3),1); return view;
    }
    public Button button(String value,Runnable action) {
        Button view = new Button(context); view.setText(value); view.setTextSize(17); view.setAllCaps(false); view.setTextColor(accent);
        view.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL)); view.setMinHeight(dp(48)); view.setMinimumHeight(dp(48));
        view.setMinWidth(0); view.setMinimumWidth(0); view.setPadding(dp(14),dp(10),dp(14),dp(10)); view.setBackground(ripple(fill,10));
        view.setStateListAnimator(null); view.setElevation(0); view.setOnClickListener(v -> action.run()); return view;
    }
    public Button plain(String value,Runnable action) { Button view = button(value,action); view.setBackground(ripple(Color.TRANSPARENT,10)); return view; }
    public Button primary(String value,Runnable action) { Button view = button(value,action); view.setTextColor(Color.WHITE); view.setBackground(ripple(accent,12)); return view; }
    public EditText input(String hint,boolean multiline) {
        EditText view = new EditText(context); view.setTextSize(17); view.setTextColor(ink); view.setHintTextColor(secondary); view.setHint(hint);
        view.setSingleLine(!multiline); view.setPadding(dp(14),dp(12),dp(14),dp(12)); view.setBackground(shape(fill,10)); return view;
    }
    public ImageButton iconButton(String icon,String label,Runnable action) {
        ImageButton view = new ImageButton(context); view.setImageDrawable(icon(icon,accent)); view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setPadding(dp(12),dp(12),dp(12),dp(12)); view.setMinimumWidth(dp(48)); view.setMinimumHeight(dp(48)); view.setContentDescription(label);
        view.setTooltipText(label); view.setBackground(ripple(Color.TRANSPARENT,24)); view.setOnClickListener(v -> action.run()); return view;
    }
    public ImageView image(String name,int color) { ImageView view = new ImageView(context); view.setImageDrawable(icon(name,color)); view.setScaleType(ImageView.ScaleType.FIT_CENTER); view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); return view; }
    public Drawable icon(String name,int color) { return new Icon(name,color); }
    public void gap(LinearLayout view,int height) { view.addView(new View(context),new LinearLayout.LayoutParams(1,dp(height))); }
    public void divider(LinearLayout view,int indent) { View lineView = new View(context); lineView.setBackgroundColor(line); LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,dp(1)); params.leftMargin = dp(indent); view.addView(lineView,params); }
    public LinearLayout group() { LinearLayout view = column(); view.setBackground(shape(surface,12)); view.setClipToOutline(true); return view; }
    public View empty(String icon,String title) {
        LinearLayout box = column(); box.setGravity(Gravity.CENTER); box.setPadding(dp(20),dp(52),dp(20),dp(52));
        ImageView image = image(icon,secondary); box.addView(image,new LinearLayout.LayoutParams(dp(56),dp(56))); gap(box,18);
        TextView label = text(title,23,ink,true); label.setGravity(Gravity.CENTER); box.addView(label); return box;
    }
    public View navigationRow(String icon,String title,String value,Runnable action) {
        LinearLayout row = row(); row.setMinimumHeight(dp(64)); row.setPadding(dp(14),dp(10),dp(12),dp(10)); row.setBackground(ripple(Color.TRANSPARENT,12));
        ImageView leading = image(icon,accent); row.addView(leading,new LinearLayout.LayoutParams(dp(28),dp(28)));
        TextView name = text(title,17,ink,false); LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0,-2,1); nameParams.leftMargin = dp(12); row.addView(name,nameParams);
        if (!value.isEmpty()) { TextView count = text(value,17,secondary,false); row.addView(count); }
        ImageView trailing = image("chevron",secondary); LinearLayout.LayoutParams trailingParams = new LinearLayout.LayoutParams(dp(20),dp(20)); trailingParams.leftMargin = dp(8); row.addView(trailing,trailingParams);
        row.setOnClickListener(v -> action.run()); return row;
    }
    public void styleDialog(AlertDialog dialog) {
        styleText(dialog.getWindow().getDecorView());
        for (int which : new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}) {
            Button button = dialog.getButton(which); if (button != null) { button.setTextSize(17); button.setTextColor(accent); }
        }
    }
    private void styleText(View view) {
        if (view instanceof TextView) { TextView text = (TextView)view; float sp = text.getTextSize()/context.getResources().getDisplayMetrics().scaledDensity; if (sp < 17) text.setTextSize(17); }
        if (view instanceof ViewGroup) { ViewGroup group = (ViewGroup)view; for (int i = 0; i < group.getChildCount(); i++) styleText(group.getChildAt(i)); }
    }
    private static final class Icon extends Drawable {
        private final String name;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(String name,int color) { this.name = name; paint.setColor(color); paint.setStrokeWidth(1.8f); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND); }
        private void path(Canvas canvas,float... points) { Path p = new Path(); p.moveTo(points[0],points[1]); for (int i = 2; i < points.length; i += 2) p.lineTo(points[i],points[i+1]); canvas.drawPath(p,paint); }
        private void triangle(Canvas canvas,float x,float y,float width,float height) { Path p = new Path(); p.moveTo(x,y); p.lineTo(x+width,y+height/2); p.lineTo(x,y+height); p.close(); canvas.drawPath(p,paint); }
        @Override public void draw(Canvas canvas) {
            int saved = canvas.save(); canvas.translate(getBounds().left,getBounds().top); canvas.scale(getBounds().width()/24f,getBounds().height()/24f); paint.setStyle(Paint.Style.STROKE);
            switch (name) {
                case "search": canvas.drawCircle(10.5f,10.5f,6.5f,paint); path(canvas,15,15,21,21); break;
                case "discover": path(canvas,4,4,10,4,10,10,4,10,4,4); path(canvas,14,4,20,4,20,10,14,10,14,4); path(canvas,4,14,10,14,10,20,4,20,4,14); path(canvas,14,14,20,14,20,20,14,20,14,14); break;
                case "album": path(canvas,4,3,20,3,20,21,4,21,4,3); canvas.drawCircle(12,12,4,paint); path(canvas,12,8,12,16); break;
                case "chart": path(canvas,4,20,4,12,8,12,8,20); path(canvas,10,20,10,7,14,7,14,20); path(canvas,16,20,16,4,20,4,20,20); break;
                case "library": path(canvas,4,5,4,20,9,20,9,5,4,5); path(canvas,13,5,13,20); path(canvas,17,4,21,19); break;
                case "source": path(canvas,3,10,3,14); path(canvas,7,6,7,18); path(canvas,12,3,12,21); path(canvas,17,6,17,18); path(canvas,21,10,21,14); break;
                case "note": path(canvas,10,17,10,5,20,3,20,15); path(canvas,10,8,20,6); canvas.drawOval(4,15,10,20,paint); canvas.drawOval(14,13,20,18,paint); break;
                case "more": paint.setStyle(Paint.Style.FILL); canvas.drawCircle(5,12,1.6f,paint); canvas.drawCircle(12,12,1.6f,paint); canvas.drawCircle(19,12,1.6f,paint); break;
                case "play": paint.setStyle(Paint.Style.FILL); triangle(canvas,7,4,13,16); break;
                case "pause": paint.setStyle(Paint.Style.FILL); canvas.drawRoundRect(6,4,10,20,1,1,paint); canvas.drawRoundRect(14,4,18,20,1,1,paint); break;
                case "next": paint.setStyle(Paint.Style.FILL); triangle(canvas,3,5,8,14); triangle(canvas,11,5,8,14); canvas.drawRect(20,5,22,19,paint); break;
                case "previous": canvas.rotate(180,12,12); paint.setStyle(Paint.Style.FILL); triangle(canvas,3,5,8,14); triangle(canvas,11,5,8,14); canvas.drawRect(20,5,22,19,paint); break;
                case "queue": path(canvas,4,5,20,5); path(canvas,4,11,20,11); path(canvas,4,17,14,17); path(canvas,18,15,18,21); path(canvas,15,18,21,18); break;
                case "plus": path(canvas,12,5,12,19); path(canvas,5,12,19,12); break;
                case "close": path(canvas,6,6,18,18); path(canvas,18,6,6,18); break;
                case "chevron": path(canvas,9,5,16,12,9,19); break;
                case "back": path(canvas,15,5,8,12,15,19); break;
                case "down": path(canvas,5,9,12,16,19,9); break;
                case "clock": canvas.drawCircle(12,12,9,paint); path(canvas,12,6,12,12,16,14); break;
                case "heart": case "heart.fill": { if (name.endsWith("fill")) paint.setStyle(Paint.Style.FILL); Path p = new Path(); p.moveTo(12,21); p.cubicTo(2,14,0,9,4,5); p.cubicTo(7,2,11,4,12,7); p.cubicTo(13,4,17,2,20,5); p.cubicTo(24,9,22,14,12,21); canvas.drawPath(p,paint); break; }
                case "folder": path(canvas,3,7,3,20,21,20,21,7,12,7,10,4,3,4,3,7); break;
                case "import": path(canvas,12,3,12,15); path(canvas,7,10,12,15,17,10); path(canvas,4,15,4,21,20,21,20,15); break;
                case "link": canvas.save(); canvas.rotate(-40,12,12); canvas.drawRoundRect(3,8,13,16,4,4,paint); canvas.drawRoundRect(11,8,21,16,4,4,paint); canvas.restore(); break;
                case "backup": path(canvas,5,3,15,3,20,8,20,21,5,21,5,3); path(canvas,15,3,15,8,20,8); path(canvas,8,14,16,14); path(canvas,8,18,14,18); break;
                case "lyrics": canvas.drawRoundRect(3,3,21,18,4,4,paint); path(canvas,7,18,7,22,12,18); path(canvas,7,8,17,8); path(canvas,7,13,14,13); break;
                case "shuffle": path(canvas,3,6,6,6,17,18,21,18); path(canvas,17,15,21,18,17,21); path(canvas,3,18,6,18,9,15); path(canvas,14,9,17,6,21,6); path(canvas,17,3,21,6,17,9); break;
                case "loop": case "single": path(canvas,4,10,4,7,7,4,20,4); path(canvas,17,1,20,4,17,7); path(canvas,20,14,20,17,17,20,4,20); path(canvas,7,17,4,20,7,23); if (name.equals("single")) { path(canvas,10,10,12,8,12,16); } break;
                case "sequence": path(canvas,3,12,20,12); path(canvas,15,6,21,12,15,18); break;
                case "check": path(canvas,4,12,9,17,20,6); break;
                default: canvas.drawCircle(12,12,8,paint);
            }
            canvas.restoreToCount(saved);
        }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return 24; }
        @Override public int getIntrinsicHeight() { return 24; }
    }
}
