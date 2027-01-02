package com.example.carmedia;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * A see-through rounded box with a thin lit edge and a soft halo, for the Crayon and Neon styles.
 */
final class NeonShape extends Drawable {
    /** Rings that add up to the halo, widest first. */
    private static final int RINGS = 7;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint core = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final int from;
    private final int to;
    private final boolean dark;
    private final float radius;
    private final float line;
    private final float halo;
    private final int strength;

    /**
     * @param from colour of the edge at the top left, running to {@code to} at the bottom right
     * @param line width of the lit edge in pixels
     * @param halo how far the glow reaches either side of it
     * @param strength how bright each ring of the glow is, out of 255
     */
    NeonShape(int from, int to, boolean dark, float radius, float line, float halo,
            int strength) {
        this.from = from;
        this.to = to;
        this.dark = dark;
        this.radius = radius;
        this.line = line;
        this.halo = halo;
        this.strength = strength;
        edge.setStyle(Paint.Style.STROKE);
        core.setStyle(Paint.Style.STROKE);
        core.setStrokeWidth(line / 2);
        core.setColor(Color.WHITE);
        core.setAlpha(110);
    }

    @Override protected void onBoundsChange(Rect bounds) {
        box.set(bounds);
        // The halo stays inside the bounds, so that no parent clips it.
        box.inset(halo, halo);
        edge.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom,
                from, to, Shader.TileMode.CLAMP));
        // A little lighter at the top, like a pane of tinted glass.
        fill.setShader(new LinearGradient(0, box.top, 0, box.bottom,
                dark ? Color.argb(140, 54, 56, 78) : Color.argb(205, 255, 255, 255),
                dark ? Color.argb(175, 14, 14, 24) : Color.argb(180, 238, 240, 248),
                Shader.TileMode.CLAMP));
    }

    @Override public void draw(Canvas canvas) {
        canvas.drawRoundRect(box, radius, radius, fill);
        for (int ring = RINGS; ring > 0; ring--) {
            edge.setStrokeWidth(line + 2 * halo * ring / RINGS);
            edge.setAlpha(strength);
            canvas.drawRoundRect(box, radius, radius, edge);
        }
        edge.setStrokeWidth(line);
        edge.setAlpha(255);
        canvas.drawRoundRect(box, radius, radius, edge);
        canvas.drawRoundRect(box, radius, radius, core);
    }

    @Override public void getOutline(Outline outline) {
        outline.setRoundRect(getBounds(), radius);
    }

    @Override public void setAlpha(int alpha) {
    }

    @Override public void setColorFilter(ColorFilter filter) {
    }

    @Override public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
