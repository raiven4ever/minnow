package io.github.raiven4ever.minnow;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.widget.FrameLayout;
import android.widget.ImageView;

import com.caverock.androidsvg.SVG;
import com.caverock.androidsvg.SVGParseException;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public final class ChessView extends FrameLayout {
    static final int SLIDE_MS = 310;
    public interface Listener { void onSquareClick(int square); }

    private static final String TYPES = "KQRBNP";
    private static final String[] NAMES = {"king", "queen", "rook", "bishop", "knight", "pawn"};
    private static final int INK = 0xff142827;
    private final ImageView[] cells = new ImageView[64];
    private final Map<Character, Bitmap> icons = new HashMap<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private Chess.Move arrow;
    private Listener listener;
    private String board;
    private int side, selected = -1, from = -1, to = -1;
    private long targets;
    private boolean moving;
    private ImageView fading;

    public ChessView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        for (int i = 0; i < cells.length; i++) {
            int square = i;
            ImageView cell = new ImageView(context);
            cell.setFocusable(true);
            cell.setOnClickListener(v -> {
                if (!moving && listener != null) listener.onSquareClick(square);
            });
            cells[i] = cell;
            addView(cell, new LayoutParams(0, 0));
        }
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int unit = MeasureSpec.getSize(widthSpec) / 8;
        // A scrolling parent can offer unlimited height on tablets and in landscape.
        int maxSide = (int) (520 * getResources().getDisplayMetrics().density);
        unit = Math.min(unit, Math.min(maxSide, getResources().getDisplayMetrics().heightPixels) / 8);
        if (MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED)
            unit = Math.min(unit, MeasureSpec.getSize(heightSpec) / 8);
        if (unit != side) {
            finishMove();
            side = unit;
            for (int i = 0; i < cells.length; i++) {
                LayoutParams lp = (LayoutParams) cells[i].getLayoutParams();
                lp.width = lp.height = side;
                lp.leftMargin = i % 8 * side;
                lp.topMargin = (i / 8) * side;
            }
            if (side > 0) loadArtwork();
        }
        super.onMeasure(MeasureSpec.makeMeasureSpec(side * 8, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(side * 8, MeasureSpec.EXACTLY));
    }

    private void loadArtwork() {
        for (char type : TYPES.toCharArray()) {
            try {
                SVG svg = SVG.getFromAsset(getContext().getAssets(), "symbols/chess_" + name(type) + ".svg");
                svg.setDocumentWidth(side);
                svg.setDocumentHeight(side);
                Bitmap mask = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(mask);
                canvas.scale(.86f, .86f, side / 2f, side / 2f);
                svg.renderToCanvas(canvas);
                icons.put(type, piece(mask, 0xfffffff7, INK));
                icons.put(Character.toLowerCase(type), piece(mask, INK, 0xfff4f5de));
            } catch (IOException | SVGParseException e) {
                throw new IllegalStateException(e);
            }
        }
        syncImages();
    }

    private Bitmap piece(Bitmap mask, int fill, int edge) {
        Bitmap image = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        tint.setColorFilter(new android.graphics.PorterDuffColorFilter(edge, android.graphics.PorterDuff.Mode.SRC_IN));
        for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI / 8;
            canvas.drawBitmap(mask, (float)Math.cos(angle)*side*.022f, (float)Math.sin(angle)*side*.022f, tint);
        }
        tint.setColorFilter(new android.graphics.PorterDuffColorFilter(fill, android.graphics.PorterDuff.Mode.SRC_IN));
        canvas.drawBitmap(mask, 0, 0, tint);
        return image;
    }

    void orient(boolean white) {
        setRotation(white ? 0 : 180);
        for (ImageView cell : cells) cell.setRotation(getRotation());
    }

    private void syncImages() {
        if (board == null) return;
        for (int i = 0; i < cells.length; i++) {
            Bitmap icon = icons.get(board.charAt(i));
            if (cells[i].getTag() == icon) continue;
            cells[i].setTag(icon);
            if (icon == null) cells[i].setImageDrawable(null);
            else cells[i].setImageDrawable(new android.graphics.drawable.BitmapDrawable(getResources(), icon));
        }
    }

    public void showPosition(String next, int selection, int start, int end, long legal, Chess.Move suggestion) {
        // Finalizing an accepted move can happen before its preview slide ends.
        if (moving && next.equals(board) && start == from && end == to && suggestion == null) return;
        finishMove();
        String old = board;
        board = next;
        selected = selection;
        from = start;
        to = end;
        targets = legal;
        arrow = suggestion;
        updateLabels();
        if (old != null && !old.equals(next) && from >= 0 && to >= 0
                && old.charAt(from) != '.' && isLaidOut() && side > 0) {
            animateMove(old);
        } else {
            syncImages();
        }
        invalidate();
    }

    private void animateMove(String old) {
        moving = true;
        // Install the final position first so an interrupted slide cannot lose the mover.
        syncImages();
        char type = Character.toUpperCase(old.charAt(from));
        int victim = to;
        if (type == 'P' && from % 8 != to % 8 && old.charAt(to) == '.') {
            victim = (from / 8) * 8 + to % 8;
        }
        if (old.charAt(victim) != '.') {
            fading = new ImageView(getContext());
            fading.setRotation(getRotation());
            fading.setImageBitmap(icons.get(old.charAt(victim)));
            fading.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(fading, new LayoutParams((LayoutParams) cells[victim].getLayoutParams()));
            fading.animate().alpha(0f).setStartDelay(108).setDuration(140).start();
        }
        if (type == 'K' && Math.abs(to - from) == 2) {
            slide(to > from ? from + 3 : from - 4, (from + to) / 2, 1f);
        }
        slide(from, to, 2f);
    }

    private void slide(int source, int destination, float elevation) {
        ImageView piece = cells[destination];
        piece.setTranslationX((source % 8 - destination % 8) * side);
        piece.setTranslationY((source / 8 - destination / 8) * side);
        piece.setTranslationZ(elevation);
        piece.animate().translationX(0f)
                .translationY(0f)
                .setStartDelay(0).setDuration(SLIDE_MS)
                .withEndAction(source == from ? this::finishMove : null).start();
    }

    // Restore square hit areas on completion, reset, or resize.
    private void finishMove() {
        if (!moving) return;
        moving = false;
        if (fading != null) {
            fading.animate().cancel();
            removeView(fading);
            fading = null;
        }
        for (ImageView cell : cells) {
            if (cell.getTranslationZ() == 0) continue;
            cell.animate().cancel();
            cell.setTranslationX(0);
            cell.setTranslationY(0);
            cell.setTranslationZ(0);
            cell.setAlpha(1f);
        }
        syncImages();
    }

    @Override protected void onDetachedFromWindow() {
        finishMove();
        super.onDetachedFromWindow();
    }

    private boolean legal(int i) {
        return (targets & (1L << i)) != 0;
    }

    private static String name(char piece) {
        return NAMES[TYPES.indexOf(Character.toUpperCase(piece))];
    }

    private void updateLabels() {
        for (int i = 0; i < cells.length; i++) {
            char piece = board.charAt(i);
            String label = piece == '.' ? "empty" :
                    (Character.isUpperCase(piece) ? "white " : "black ") + name(piece);
            cells[i].setSelected(i == selected);
            cells[i].setContentDescription("" + (char) ('a' + i % 8) + (8 - i / 8)
                    + " " + label + (legal(i) ? " legal move" : ""));
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        for (int i = 0; i < cells.length; i++) {
            int x = i % 8 * side, y = i / 8 * side;
            paint.setColor((i + i / 8) % 2 == 0 ? 0xffedf0d8 : 0xff83a66b);
            canvas.drawRect(x, y, x + side, y + side, paint);
            if (legal(i) || i == from || i == to) {
                paint.setColor(legal(i) ? 0xafefc97a : 0x80e2e941);
                canvas.drawRect(x, y, x + side, y + side, paint);
            }
            if (i == selected) {
                float border = side / 20f;
                paint.setColor(INK);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(border);
                canvas.drawRect(x + border, y + border, x + side - border, y + side - border, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (arrow == null) return;
        float x = (arrow.from() % 8 + .5f) * side, y = (arrow.from() / 8 + .5f) * side;
        float dx = (arrow.to() % 8 - arrow.from() % 8) * side;
        float dy = (arrow.to() / 8 - arrow.from() / 8) * side;
        float length = (float)Math.hypot(dx,dy);
        canvas.save();
        canvas.translate(x,y);
        canvas.rotate((float)Math.toDegrees(Math.atan2(dy, dx)));
        Path p = new Path();
        p.moveTo(0, -.09f*side);
        p.lineTo(length-.44f*side, -.09f*side);
        p.lineTo(length-.44f*side, -.26f*side);
        p.lineTo(length, 0);
        p.lineTo(length-.44f*side, .26f*side);
        p.lineTo(length-.44f*side, .09f*side);
        p.lineTo(0, .09f*side);
        p.close();
        paint.setColor(0xef007458);
        canvas.drawPath(p,paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(side*.035f);
        paint.setColor(0xffffffff);
        canvas.drawPath(p, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.restore();
    }
}

