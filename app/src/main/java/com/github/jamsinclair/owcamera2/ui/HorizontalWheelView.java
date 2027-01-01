package com.github.jamsinclair.owcamera2.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.util.Log;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.OverScroller;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.github.jamsinclair.owcamera2.MyDebug;

import java.util.ArrayList;
import java.util.List;

public class HorizontalWheelView extends View {
    private static final String TAG = "HorizontalWheelView";

    public interface OnChangeListener {
        void onProgressChanged(HorizontalWheelView wheel, int value, boolean fromUser);
    }

    private int min_value = 0;
    private int max_value = 18;
    private int current_value = 0;

    private int tickSpacing; // pixels between ticks
    private final int snapSpacing; // size in pixels of snapping region
    private final int indicatorTickHalfHeight; // half size of indicator tick in dp
    private final int bigTickHalfHeight; // half size of big tick in dp
    private final int smallTickHalfHeight; // half size of small tick in dp
    private final List<Integer> big_values; // values to draw a brighter tick at
    private final List<Integer> snap_values; // values to snap at
    private final List<String> text_values; // text to display at each value (only relevant for this included in big_values)
    private int small_tick_freq = 1; // draw a small tick once per small_tick_freq

    private final int min_fling_velocity;

    private final Paint majorTickPaint;
    private final Paint minorTickPaint;
    private final Paint indicatorPaint;
    private final Paint textPaint;
    private final float textTop;

    private final OverScroller scroller;
    private final GestureDetector gestureDetector;

    private OnChangeListener listener;

    public HorizontalWheelView(Context ctx, AttributeSet attrs) {
        super(ctx, attrs);

        final float scale = getResources().getDisplayMetrics().density;
        final float scale_font = getContext().getResources().getDisplayMetrics().scaledDensity;

        this.min_fling_velocity = (int) (210 * scale + 0.5f); // convert dps to pixels
        if( MyDebug.LOG )
            Log.d(TAG, "min_fling_velocity: " + min_fling_velocity);

        this.tickSpacing = Math.max(1, (int) (8 * scale + 0.5f)); // convert dps to pixels
        this.snapSpacing = Math.max(1, (int) (8 * scale + 0.5f)); // convert dps to pixels
        this.indicatorTickHalfHeight = (int) (15 * scale + 0.5f); // convert dps to pixels
        this.bigTickHalfHeight = (int) (12 * scale + 0.5f); // convert dps to pixels
        this.smallTickHalfHeight = (int) (8 * scale + 0.5f); // convert dps to pixels

        snap_values = new ArrayList<>();
        big_values = new ArrayList<>();
        text_values = new ArrayList<>();
        /*{
            int value = min_value;
            while(value < max_value) {
                if( value > min_value ) {
                    snap_values.add(value);
                }
                value += 3;
                //value++;
            }
        }*/

        majorTickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        majorTickPaint.setColor(Color.WHITE);
        majorTickPaint.setStrokeWidth(6f);

        minorTickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        minorTickPaint.setColor(Color.rgb(220, 220, 220));
        minorTickPaint.setStrokeWidth(3f);

        indicatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        indicatorPaint.setColor(Color.rgb(255, 235, 59)); // Yellow 500
        indicatorPaint.setStrokeWidth(8f);

        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(10 * scale_font + 0.5f); // convert sp to pixels
        textPaint.setTextAlign(Paint.Align.CENTER);
        textTop = textPaint.getFontMetrics().top;

        scroller = new OverScroller(ctx);

        gestureDetector = new GestureDetector(ctx, new GestureDetector.SimpleOnGestureListener() {

            @Override
            public boolean onSingleTapUp(@NonNull MotionEvent e) {
                //int dx = (int)e.getX() - getWidth()/2;
                final int scroll = getScrollX();
                int cx = scroll + getWidth()/2;
                int ex = scroll + (int)e.getX();
                final int c_shift = getShift(cx);
                final int e_shift = getShift(ex);
                cx += c_shift;
                ex += e_shift;

                //scrollBy(ex - cx, 0);
                scroller.startScroll(getScrollX(), 0, ex - cx, 0, 150);
                invalidate();

                return true;
            }

            @Override
            public boolean onScroll(@Nullable MotionEvent e1, @NonNull MotionEvent e2, float dx, float dy) {
                scrollBy((int) dx, 0);
                invalidate();
                return true;
            }

            @Override
            public boolean onFling(@Nullable MotionEvent e1, @NonNull MotionEvent e2, float velocityX, float velocityY) {
                if( MyDebug.LOG )
                    Log.d(TAG, "onFling: " + velocityX + " , " + velocityY);
                if( Math.abs(velocityX) <= min_fling_velocity ) {
                    // avoid being too sensitive - otherwise problem that wheel can move after user lifts touch
                    return false;
                }
                scroller.fling(
                        getScrollX(), 0,
                        (int) -velocityX/3, 0,
                        minScroll(), maxScroll(),
                        0, 0);
                invalidate();
                return true;
            }
        });
    }

    public void setTickSpacing(float dp) {
        final float scale = getResources().getDisplayMetrics().density;
        this.tickSpacing = Math.max(1, (int) (dp * scale + 0.5f)); // convert dps to pixels
    }

    @SuppressWarnings("SameReturnValue")
    private int minScroll() {
        return 0;
        //return -getWidth() / 2;
    }

    private int maxScroll() {
        int size = max_value - min_value;
        //return size * tickSpacing + (size-1) * snapSpacing;
        return size * tickSpacing + snap_values.size() * snapSpacing;
    }

    /** For a given coordinate for the view, returns by how much we should shift the view to give a
     *  "sticky" behaviour.
     */
    private int getShift(int coord) {
        return getShift(coord, min_value, tickSpacing, snapSpacing, snap_values);
    }

    /** Static version of getShift, for use in unit testing.
     */
    private static int getShift(int coord, int min_value, int tickSpacing, int snapSpacing, List<Integer> snap_values) {
        int shift = 0;
        int offset = coord;
        /*while( offset > tickSpacing+snapSpacing ) {
            shift += snapSpacing;
            offset -= (tickSpacing+snapSpacing);
        }
        if( offset > tickSpacing ) {
            // we're within a snap region
            shift += (offset - tickSpacing);
        }*/
        int prev_snap = min_value;
        for(int i=0;i<snap_values.size();i++) {
            int next_snap = snap_values.get(i);
            int n_values = next_snap - prev_snap;
            if( offset < n_values*tickSpacing ) {
                break;
            }
            else if( offset <= n_values*tickSpacing+snapSpacing ) {
                // we're within a snap region
                shift += (offset - n_values*tickSpacing);
                break;
            }
            else {
                shift += snapSpacing;
                offset -= (n_values*tickSpacing+snapSpacing);
            }
            prev_snap = next_snap;
        }
        return shift;
    }

    /** Static so we can test in unit testing.
     */
    public static int getXFromValue(int value, int min_scroll, int min_value, int tickSpacing, int snapSpacing, List<Integer> snap_values) {
        int x;
        //x = (value - min_value) * (tickSpacing+snapSpacing) - snapSpacing/2;
        x = min_scroll;
        int prev_snap = min_value;
        for(int i=0;i<snap_values.size();i++) {
            int next_snap = snap_values.get(i);
            if( value <= next_snap ) {
                x += (value-prev_snap) * tickSpacing;
                if( value == next_snap ) {
                    x += snapSpacing/2;
                }
                prev_snap = next_snap;
                break;
            }
            x += (next_snap-prev_snap) * tickSpacing;
            x += snapSpacing;
            prev_snap = next_snap;
        }
        if( value > prev_snap ) {
            x += (value-prev_snap) * tickSpacing;
        }
        return x;
    }

    public static int getValueFromX(int x, int min_value, int tickSpacing, int snapSpacing, List<Integer> snap_values) {
        //int value = Math.round((float) (x+snapSpacing) / (tickSpacing+snapSpacing)) + min_value;
        int shift = getShift(x, min_value, tickSpacing, snapSpacing, snap_values);
        int shifted_x = x - shift;
        int value = Math.round((float) shifted_x / tickSpacing) + min_value;
        return value;
    }

    @Override
    public void scrollTo(int x, int y) {
        scrollTo(x, y, true);
    }

    public void scrollTo(int x, int y, boolean fromUser) {
        if (x < minScroll()) x = minScroll();
        if (x > maxScroll()) x = maxScroll();
        super.scrollTo(x, y);

        int value = getValueFromX(x, min_value, tickSpacing, snapSpacing, snap_values);
        if( value != current_value ) {
            current_value = value;
            if( listener != null )
                listener.onProgressChanged(this, value, fromUser);
        }
    }

    @Override
    public void computeScroll() {
        if( scroller.computeScrollOffset() ) {
            scrollTo(scroller.getCurrX(), 0);
            invalidate();
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        final int centreX = getWidth() / 2;
        final int centreY = indicatorTickHalfHeight;

        final int scroll = getScrollX();
        final int shift = getShift(scroll);

        final int fade_width = getWidth() / 5;
        final int fade_left = scroll + fade_width;
        final int fade_right = scroll + getWidth() - fade_width;

        //canvas.drawRect(scroll, 0, scroll+getWidth(), getHeight(), indicatorPaint); // test
        //canvas.drawRect(scroll, centreY - indicatorTickHalfHeight, scroll+getWidth(), centreY + indicatorTickHalfHeight, majorTickPaint); // test

        int small_tick_freq_offset = 0;
        if( !big_values.isEmpty() ) {
            small_tick_freq_offset = big_values.get(0);
        }

        for(int value = min_value; value <= max_value; value++) {
            int x = (value - min_value) * tickSpacing + getWidth() / 2;
            x += shift;

            int alpha = 255;
            if( x < fade_left ) {
                alpha = (int)((255.0f*(x-scroll))/(float)fade_width);
                alpha = Math.max(0, alpha);
            }
            else if( x > fade_right ) {
                alpha = (int)((255.0f*(getWidth()-(x-scroll)))/(float)fade_width);
                alpha = Math.max(0, alpha);
            }
            majorTickPaint.setAlpha(alpha);
            minorTickPaint.setAlpha(alpha);
            textPaint.setAlpha(alpha);
            if( big_values.contains(value) ) {
                canvas.drawLine(x, centreY - bigTickHalfHeight, x, centreY + bigTickHalfHeight, majorTickPaint);
                canvas.drawText(text_values.get(value-min_value), x, centreY + bigTickHalfHeight - textTop, textPaint);
            }
            else if( (value-small_tick_freq_offset) % small_tick_freq == 0 /*|| value == min_value || value == max_value*/ ){
                canvas.drawLine(x, centreY - smallTickHalfHeight, x, centreY + smallTickHalfHeight, minorTickPaint);
            }

            /*if( value < max_value ) {
                int halfX = x + halfTickSpacing;
                canvas.drawLine(halfX, centreY - 30, halfX, centreY + 30, minorTickPaint);
            }*/
        }

        int real_centre_x = centreX + scroll;
        canvas.drawLine(real_centre_x, centreY - indicatorTickHalfHeight, real_centre_x, centreY + indicatorTickHalfHeight, indicatorPaint);
    }

    // suppress ClickableViewAccessibility: we don't have taps (only scroll) so no need to override performClick() for accessibility
    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if( event.getAction() == MotionEvent.ACTION_DOWN ) {
            // stop a fling if in progress
            if( !scroller.isFinished() ) {
                scroller.forceFinished(true);
            }
        }
        /*boolean handled =*/ gestureDetector.onTouchEvent(event);
        /*if( !handled && event.getAction() == MotionEvent.ACTION_UP ) {
            snapToNearest();
        }*/
        return true;
    }

    /*private void snapToNearest() {
        int nearest = Math.round((float) getScrollX() / tickSpacing);
        int target = nearest * tickSpacing;
        scroller.startScroll(getScrollX(), 0, target - getScrollX(), 0, 150);
        invalidate();
    }*/

    public void setMin(int min_value) {
        this.min_value = min_value;
        invalidate();
    }

    public void setMax(int max_value) {
        this.max_value = max_value;
        invalidate();
    }

    public void setProgress(int value) {
        // we don't set current_value here - this is done via scrollTo() (and indeed we must not change
        // current_value here, otherwise scrollTo won't call the listener).
        int x;
        if( value <= min_value )
            x = minScroll();
        else if( value >= max_value) {
            x = maxScroll();
        }
        else {
            x = getXFromValue(value, minScroll(), min_value, tickSpacing, snapSpacing, snap_values);
        }
        scrollTo(x, 0, false);
        /*if( this.current_value != value ) {
            throw new RuntimeException("failed to scroll to correct position");
        }*/
        invalidate();
    }

    public void setSmallTickFreq(int small_tick_freq) {
        this.small_tick_freq = small_tick_freq;
    }

    public void setSnapValues(List<Integer> snap_values) {
        this.snap_values.clear();
        this.snap_values.addAll(snap_values);
    }

    public void setBigTickValues(List<Integer> big_values) {
        this.big_values.clear();
        this.big_values.addAll(big_values);
    }

    public void setTextValues(List<String> text_values) {
        this.text_values.clear();
        this.text_values.addAll(text_values);
    }

    public int getMin() {
        return this.min_value;
    }

    public int getMax() {
        return this.max_value;
    }

    public int getProgress() {
        return this.current_value;
    }

    public void setOnChangeListener(OnChangeListener l) {
        this.listener = l;
    }
}
