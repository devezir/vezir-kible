package com.vezir.kible.platform;

import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

/**
 * Safe-area / system-bar insets compatibility for API 8 through API 35+.
 */
public final class WindowCompat {

    public interface InsetsConsumer {
        void onSystemBarInsets(int left, int top, int right, int bottom);
    }

    private WindowCompat() {
    }

    public static void applySystemBarInsets(View root, InsetsConsumer consumer) {
        if (Build.VERSION.SDK_INT >= 30) {
            Api30.setListener(root, consumer);
        } else if (Build.VERSION.SDK_INT >= 20) {
            Api20.setListener(root, consumer);
        } else {
            consumer.onSystemBarInsets(0, 0, 0, 0);
        }
    }

    private static final class Api20 {
        static void setListener(View root, InsetsConsumer consumer) {
            root.setOnApplyWindowInsetsListener(new InsetsListener20(consumer));
        }

        private static final class InsetsListener20 implements View.OnApplyWindowInsetsListener {
            private final InsetsConsumer consumer;

            InsetsListener20(InsetsConsumer consumer) {
                this.consumer = consumer;
            }

            @Override
            @SuppressWarnings("deprecation")
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                consumer.onSystemBarInsets(
                        insets.getSystemWindowInsetLeft(),
                        insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(),
                        insets.getSystemWindowInsetBottom()
                );
                return insets;
            }
        }
    }

    private static final class Api30 {
        static void setListener(View root, InsetsConsumer consumer) {
            root.setOnApplyWindowInsetsListener(new InsetsListener30(consumer));
        }

        private static final class InsetsListener30 implements View.OnApplyWindowInsetsListener {
            private final InsetsConsumer consumer;

            InsetsListener30(InsetsConsumer consumer) {
                this.consumer = consumer;
            }

            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                android.graphics.Insets bars =
                        insets.getInsets(WindowInsets.Type.systemBars());
                consumer.onSystemBarInsets(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            }
        }
    }
}
