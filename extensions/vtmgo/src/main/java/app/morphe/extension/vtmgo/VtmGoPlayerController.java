package app.morphe.extension.vtmgo;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Runtime controller for all VTM GO player enhancements:
 * - Playback speed (0.5x - 2.0x)
 * - Video quality cap / Force Max (respects DRM/license bounds)
 * - Aspect ratio / zoom modes (Fit, Fill, Zoom, 4:3, 16:9)
 * - Swipe gestures (left: brightness, right: volume) with HUD
 * - Subtitle persistence across episodes & custom size/opacity styling
 * - Floating compact quick-controls pill bar
 */
public final class VtmGoPlayerController {

    private static final int OVERLAY_TAG_ID = 0x56544D01;
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static WeakReference<Object> activeExoPlayerPlayer = new WeakReference<>(null);
    private static WeakReference<FrameLayout> activePlayerView = new WeakReference<>(null);
    private static WeakReference<FrameLayout> activeAspectRatioContainer = new WeakReference<>(null);
    private static WeakReference<TextView> activeSubtitleTextView = new WeakReference<>(null);

    private static float naturalVideoAspectRatio = 16f / 9f;

    // Dynamically populated at patch time by PlaybackSpeedPatch to survive R8 obfuscation
    public static volatile String playbackParamsClassName = "androidx.media3.common.PlaybackParameters";
    public static volatile String internalPlayerClassName = null;
    public static volatile String setPlaybackParamsMethodName = null;
    public static volatile String internalHandlerFieldName = null;

    private VtmGoPlayerController() {
    }

    // -------------------------------------------------------------------------
    // ExoPlayerPlayer lifecycle & Playback Speed
    // -------------------------------------------------------------------------

    public static void onExoPlayerPlay(Object exoPlayerPlayer) {
        if (exoPlayerPlayer == null) return;
        activeExoPlayerPlayer = new WeakReference<>(exoPlayerPlayer);
        float speed = VtmGoSettings.getPlaybackSpeed();
        applyPlaybackSpeed(exoPlayerPlayer, speed);
        // Re-apply shortly after start in case ExoPlayer resets parameters on prepare
        if (Math.abs(speed - 1.0f) > 0.01f) {
            MAIN_HANDLER.postDelayed(() -> applyPlaybackSpeed(exoPlayerPlayer, VtmGoSettings.getPlaybackSpeed()), 600);
        }
    }

    public static void setPlaybackSpeed(float speed) {
        VtmGoSettings.putFloat(VtmGoSettings.KEY_PLAYBACK_SPEED, speed);
        Object player = activeExoPlayerPlayer.get();
        if (player != null) {
            applyPlaybackSpeed(player, speed);
        }
    }

    public static void applyPlaybackSpeed(Object exoPlayerPlayer, float speed) {
        if (exoPlayerPlayer == null) return;
        try {
            Field exoField = findField(exoPlayerPlayer.getClass(), "exoPlayer");
            if (exoField == null) return;
            exoField.setAccessible(true);
            Object exoPlayer = exoField.get(exoPlayerPlayer);
            if (exoPlayer == null) return;

            Class<?> ppClass = Class.forName(playbackParamsClassName);
            Constructor<?> ppCtor = ppClass.getConstructor(float.class, float.class);
            Object params = ppCtor.newInstance(speed, 1.0f);

            // 1) Try direct method on ExoPlayerImpl if not stripped by R8
            for (Method m : exoPlayer.getClass().getMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 1 && pt[0] == ppClass && m.getReturnType() == void.class) {
                    m.setAccessible(true);
                    m.invoke(exoPlayer, params);
                    return;
                }
            }

            // 2) Fallback for R8-stripped ExoPlayerImpl: invoke ExoPlayerImplInternal.setPlaybackParametersInternal
            //    safely on ExoPlayer's own internal playback Handler thread!
            if (internalPlayerClassName == null || setPlaybackParamsMethodName == null) return;
            Class<?> internalClass = Class.forName(internalPlayerClassName);
            Object internalPlayer = findFieldValueByType(exoPlayer, internalClass);
            if (internalPlayer == null) return;

            Method setInternal = internalClass.getDeclaredMethod(setPlaybackParamsMethodName, ppClass);
            setInternal.setAccessible(true);

            Handler playbackHandler = findPlaybackHandler(internalPlayer);
            if (playbackHandler != null) {
                playbackHandler.post(() -> {
                    try {
                        setInternal.invoke(internalPlayer, params);
                    } catch (Throwable ignored) {
                    }
                });
            } else {
                setInternal.invoke(internalPlayer, params);
            }
        } catch (Throwable ignored) {
        }
    }

    private static Object findFieldValueByType(Object target, Class<?> expectedType) {
        Class<?> c = target.getClass();
        while (c != null) {
            for (Field f : c.getDeclaredFields()) {
                if (expectedType.isAssignableFrom(f.getType())) {
                    try {
                        f.setAccessible(true);
                        Object v = f.get(target);
                        if (v != null) return v;
                    } catch (Throwable ignored) {
                    }
                }
            }
            c = c.getSuperclass();
        }
        return null;
    }

    private static Handler findPlaybackHandler(Object internalPlayer) {
        try {
            if (internalHandlerFieldName != null) {
                Field wrapperField = findField(internalPlayer.getClass(), internalHandlerFieldName);
                if (wrapperField != null) {
                    wrapperField.setAccessible(true);
                    Object wrapper = wrapperField.get(internalPlayer);
                    if (wrapper instanceof Handler) return (Handler) wrapper;
                    if (wrapper != null) {
                        Object h = findFieldValueByType(wrapper, Handler.class);
                        if (h instanceof Handler) return (Handler) h;
                    }
                }
            }
            Object direct = findFieldValueByType(internalPlayer, Handler.class);
            if (direct instanceof Handler) return (Handler) direct;
        } catch (Throwable ignored) {
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // Video Quality / Track Selection (Force Max or Manual Height Cap)
    // -------------------------------------------------------------------------

    public static volatile String trackMaxWidthField = "maxVideoWidth";
    public static volatile String trackMaxHeightField = "maxVideoHeight";
    public static volatile String trackForceMaxBitrateField = "forceHighestSupportedBitrate";

    /**
     * Called right after ExoPlayerPlayer builds its TrackSelectionParameters.Builder
     * (in setupTrackSelectorParameters or updateTrackSelection).
     * Applies Force Max bitrate or a user-selected max height cap without exceeding
     * the existing maxAllowedResolution license bound.
     */
    public static void applyQualityToTrackBuilder(Object builder) {
        if (builder == null) return;
        int mode = VtmGoSettings.getVideoQualityMode();
        if (mode == VtmGoSettings.QUALITY_AUTO) return;

        try {
            if (mode == VtmGoSettings.QUALITY_FORCE_MAX) {
                if (trackForceMaxBitrateField != null) {
                    setFieldValue(builder, trackForceMaxBitrateField, true);
                }
            } else if (mode > 0) {
                int capHeight = mode;
                int capWidth = (int) Math.round(capHeight * 16.0 / 9.0) + 16;
                Integer currentMaxH = trackMaxHeightField != null ? getIntFieldValue(builder, trackMaxHeightField) : null;
                Integer currentMaxW = trackMaxWidthField != null ? getIntFieldValue(builder, trackMaxWidthField) : null;
                int finalH = (currentMaxH != null && currentMaxH > 0)
                        ? Math.min(currentMaxH, capHeight) : capHeight;
                int finalW = (currentMaxW != null && currentMaxW > 0)
                        ? Math.min(currentMaxW, capWidth) : capWidth;
                if (trackMaxHeightField != null) setFieldValue(builder, trackMaxHeightField, finalH);
                if (trackMaxWidthField != null) setFieldValue(builder, trackMaxWidthField, finalW);
                if (trackForceMaxBitrateField != null) setFieldValue(builder, trackForceMaxBitrateField, true);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void setVideoQualityMode(int mode) {
        VtmGoSettings.putInt(VtmGoSettings.KEY_VIDEO_QUALITY_MODE, mode);
        Object player = activeExoPlayerPlayer.get();
        if (player != null) {
            try {
                Method m = player.getClass().getDeclaredMethod("updateTrackSelection");
                m.setAccessible(true);
                m.invoke(player);
            } catch (Throwable ignored) {
            }
        }
    }

    // -------------------------------------------------------------------------
    // Aspect Ratio / Zoom Mode
    // -------------------------------------------------------------------------

    public static void onAspectRatioUpdated(FrameLayout aspectRatioContainer, float naturalRatio) {
        if (aspectRatioContainer == null) return;
        activeAspectRatioContainer = new WeakReference<>(aspectRatioContainer);
        if (naturalRatio > 0.1f) {
            naturalVideoAspectRatio = naturalRatio;
        }
        applyAspectRatioMode(aspectRatioContainer, VtmGoSettings.getAspectRatioMode());
    }

    public static void setAspectRatioMode(int mode) {
        VtmGoSettings.putInt(VtmGoSettings.KEY_ASPECT_RATIO_MODE, mode);
        FrameLayout container = activeAspectRatioContainer.get();
        if (container != null) {
            applyAspectRatioMode(container, mode);
        }
    }

    public static void applyAspectRatioMode(FrameLayout container, int mode) {
        if (container == null) return;
        try {
            Method setSizeMode = container.getClass().getMethod("setSizeMode", int.class);
            Method setAspectRatio = container.getClass().getMethod("setAspectRatio", float.class);
            switch (mode) {
                case VtmGoSettings.ASPECT_FILL:
                    setSizeMode.invoke(container, 3); // RESIZE_MODE_FILL
                    break;
                case VtmGoSettings.ASPECT_ZOOM:
                    setSizeMode.invoke(container, 4); // RESIZE_MODE_ZOOM
                    break;
                case VtmGoSettings.ASPECT_4_3:
                    setSizeMode.invoke(container, 0); // RESIZE_MODE_FIT
                    setAspectRatio.invoke(container, 4f / 3f);
                    break;
                case VtmGoSettings.ASPECT_16_9:
                    setSizeMode.invoke(container, 0); // RESIZE_MODE_FIT
                    setAspectRatio.invoke(container, 16f / 9f);
                    break;
                case VtmGoSettings.ASPECT_FIT:
                default:
                    setSizeMode.invoke(container, 0); // RESIZE_MODE_FIT
                    setAspectRatio.invoke(container, naturalVideoAspectRatio);
                    break;
            }
            container.requestLayout();
        } catch (Throwable ignored) {
        }
    }

    // -------------------------------------------------------------------------
    // Subtitle Persistence & Styling
    // -------------------------------------------------------------------------

    public static void onSubtitleSelected(Object subtitle) {
        if (!VtmGoSettings.isPersistSubtitlesEnabled()) return;
        if (subtitle == null) {
            VtmGoSettings.putBoolean(VtmGoSettings.KEY_SAVED_SUBTITLE_ENABLED, false);
            return;
        }
        VtmGoSettings.putBoolean(VtmGoSettings.KEY_SAVED_SUBTITLE_ENABLED, true);
        try {
            Method getLang = subtitle.getClass().getMethod("getLanguage");
            Object lang = getLang.invoke(subtitle);
            if (lang instanceof String) {
                VtmGoSettings.putString(VtmGoSettings.KEY_SAVED_SUBTITLE_LANG, (String) lang);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onVideoLoadedRestoreSubtitles(Object baseVideoPlayerView, Object videoConfig) {
        if (baseVideoPlayerView == null || videoConfig == null) return;
        if (!VtmGoSettings.isPersistSubtitlesEnabled()) return;
        if (!VtmGoSettings.getBoolean(VtmGoSettings.KEY_SAVED_SUBTITLE_ENABLED, false)) return;

        try {
            Method getSubtitles = videoConfig.getClass().getMethod("getSubtitles");
            Object subsObj = getSubtitles.invoke(videoConfig);
            if (!(subsObj instanceof List<?>)) return;
            List<?> subs = (List<?>) subsObj;
            if (subs.isEmpty()) return;

            String preferredLang = VtmGoSettings.getString(VtmGoSettings.KEY_SAVED_SUBTITLE_LANG, "nl");
            Object bestMatch = subs.get(0);
            for (Object sub : subs) {
                if (sub == null) continue;
                try {
                    Object lang = sub.getClass().getMethod("getLanguage").invoke(sub);
                    if (lang instanceof String && ((String) lang).equalsIgnoreCase(preferredLang)) {
                        bestMatch = sub;
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }

            final Object matchToApply = bestMatch;
            MAIN_HANDLER.postDelayed(() -> {
                try {
                    for (Method m : baseVideoPlayerView.getClass().getMethods()) {
                        if ("setSelectedSubtitles".equals(m.getName()) && m.getParameterTypes().length == 1) {
                            m.invoke(baseVideoPlayerView, matchToApply);
                            break;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }, 350);
        } catch (Throwable ignored) {
        }
    }

    public static void applySubtitleStyling(TextView subtitlesTextView) {
        if (subtitlesTextView == null) return;
        subtitlesTextView.post(() -> applySubtitleStylingNow(subtitlesTextView));
    }

    private static void applySubtitleStylingNow(TextView subtitlesTextView) {
        if (subtitlesTextView == null) return;
        VtmGoSettings.init(subtitlesTextView.getContext());
        activeSubtitleTextView = new WeakReference<>(subtitlesTextView);

        try {
            float scale = VtmGoSettings.getSubtitleScale();
            Integer defaultSize = getIntFieldValue(subtitlesTextView, "subtitleDefaultSize");
            if (defaultSize != null && defaultSize > 0) {
                float density = subtitlesTextView.getResources().getDisplayMetrics().density;
                float computedPx = ((scale - 1.0f) * 12.0f * density) + defaultSize;
                subtitlesTextView.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(10f * density, computedPx));
            }
            setFieldValue(subtitlesTextView, "captionScale", scale);

            int opacityPercent = VtmGoSettings.getSubtitleBgOpacity();
            int alpha = Math.max(0, Math.min(255, Math.round(opacityPercent * 2.55f)));
            int bgColor = Color.argb(alpha, 0, 0, 0);
            setFieldValue(subtitlesTextView, "subtitleBackgroundColor", bgColor);

            Field bgDrawableField = findField(subtitlesTextView.getClass(), "subtitleBackgroundDrawable");
            if (bgDrawableField != null) {
                bgDrawableField.setAccessible(true);
                Object drawableObj = bgDrawableField.get(subtitlesTextView);
                if (drawableObj instanceof Drawable) {
                    ((Drawable) drawableObj).setColorFilter(
                            new PorterDuffColorFilter(bgColor, PorterDuff.Mode.SRC));
                }
            }
            subtitlesTextView.invalidate();
        } catch (Throwable ignored) {
        }
    }

    public static void refreshActiveSubtitles() {
        TextView tv = activeSubtitleTextView.get();
        if (tv != null) {
            MAIN_HANDLER.post(() -> applySubtitleStyling(tv));
        }
    }

    // -------------------------------------------------------------------------
    // Player View Attachment: Swipe Gestures + Quick Controls Pill Bar
    // -------------------------------------------------------------------------

    public static void onPlayerViewAttached(FrameLayout playerView) {
        if (playerView == null) return;
        playerView.post(() -> onPlayerViewAttachedNow(playerView));
    }

    private static void onPlayerViewAttachedNow(FrameLayout playerView) {
        if (playerView == null) return;
        VtmGoSettings.init(playerView.getContext());
        activePlayerView = new WeakReference<>(playerView);

        // Cache aspectRatioContainer reference if present
        try {
            Field arField = findField(playerView.getClass(), "aspectRatioContainer");
            if (arField != null) {
                arField.setAccessible(true);
                Object ar = arField.get(playerView);
                if (ar instanceof FrameLayout) {
                    activeAspectRatioContainer = new WeakReference<>((FrameLayout) ar);
                    applyAspectRatioMode((FrameLayout) ar, VtmGoSettings.getAspectRatioMode());
                }
            }
        } catch (Throwable ignored) {
        }

        // Avoid double-attaching our overlay
        if (playerView.findViewWithTag(OVERLAY_TAG_ID) != null) return;

        Context ctx = playerView.getContext();
        float density = ctx.getResources().getDisplayMetrics().density;

        FrameLayout overlayRoot = new FrameLayout(ctx);
        overlayRoot.setTag(OVERLAY_TAG_ID);
        overlayRoot.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        // Center HUD pill for brightness / volume / quick feedback (invisible until dragging or tapping speed)
        TextView hudView = new TextView(ctx);
        hudView.setTextColor(Color.WHITE);
        hudView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        hudView.setPadding((int) (18 * density), (int) (10 * density), (int) (18 * density), (int) (10 * density));
        GradientDrawable hudBg = new GradientDrawable();
        hudBg.setColor(0xCC000000);
        hudBg.setCornerRadius(24 * density);
        hudView.setBackground(hudBg);
        hudView.setVisibility(View.GONE);
        FrameLayout.LayoutParams hudLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
        );
        overlayRoot.addView(hudView, hudLp);

        Runnable hideHudRunnable = () -> hudView.setVisibility(View.GONE);

        // Inject native Speed + Player Settings buttons directly inside VTM GO's native vgControls bar
        // (no floating button on top of the video; fades in/out with VTM GO's own player controls!)
        if (VtmGoSettings.isPlayerOverlayEnabled()) {
            injectNativePlayerControlButtons(playerView, ctx, density, hudView, hideHudRunnable);
        }

        // Attach non-blocking vertical swipe listener for brightness & volume
        attachSwipeGestureHandler(playerView, ctx, density, hudView, hideHudRunnable);

        playerView.addView(overlayRoot);
    }

    private static void injectNativePlayerControlButtons(
            FrameLayout playerView,
            Context ctx,
            float density,
            TextView hudView,
            Runnable hideHudRunnable
    ) {
        try {
            int subtitlesId = ctx.getResources().getIdentifier("ivSubtitles", "id", ctx.getPackageName());
            View subtitlesBtn = subtitlesId != 0 ? playerView.findViewById(subtitlesId) : null;
            if (subtitlesBtn == null || !(subtitlesBtn.getParent() instanceof LinearLayout)) {
                return;
            }
            LinearLayout controlsRow = (LinearLayout) subtitlesBtn.getParent();
            final int NATIVE_TAG = 0x56544D04;
            if (controlsRow.findViewWithTag(NATIVE_TAG) != null) return;

            int insertIdx = controlsRow.indexOfChild(subtitlesBtn);
            if (insertIdx < 0) insertIdx = controlsRow.getChildCount();

            // Native-style Speed button (cycles 0.5x - 2.0x)
            TextView speedBtn = new TextView(ctx);
            speedBtn.setTag(NATIVE_TAG);
            speedBtn.setText(formatSpeed(VtmGoSettings.getPlaybackSpeed()));
            speedBtn.setTextColor(Color.WHITE);
            speedBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            speedBtn.setPadding((int) (8 * density), (int) (4 * density), (int) (8 * density), (int) (4 * density));
            speedBtn.setGravity(Gravity.CENTER);
            speedBtn.setOnClickListener(v -> {
                float current = VtmGoSettings.getPlaybackSpeed();
                int nextIdx = 0;
                for (int i = 0; i < VtmGoSettings.SPEED_VALUES.length; i++) {
                    if (Math.abs(VtmGoSettings.SPEED_VALUES[i] - current) < 0.05f) {
                        nextIdx = (i + 1) % VtmGoSettings.SPEED_VALUES.length;
                        break;
                    }
                }
                float next = VtmGoSettings.SPEED_VALUES[nextIdx];
                setPlaybackSpeed(next);
                String label = formatSpeed(next);
                speedBtn.setText(label);
                showHud(hudView, hideHudRunnable, "Speed: " + label);
            });
            LinearLayout.LayoutParams speedLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            speedLp.leftMargin = (int) (8 * density);
            controlsRow.addView(speedBtn, insertIdx, speedLp);

            // Native-style Gear button (opens dedicated Player Settings dialog)
            TextView gearBtn = new TextView(ctx);
            gearBtn.setText("⚙");
            gearBtn.setTextColor(Color.WHITE);
            gearBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            gearBtn.setPadding((int) (8 * density), (int) (2 * density), (int) (8 * density), (int) (2 * density));
            gearBtn.setGravity(Gravity.CENTER);
            gearBtn.setOnClickListener(v -> {
                Activity act = findActivity(ctx);
                if (act != null) {
                    VtmGoSettingsDialog.showPlayerSettings(act, () ->
                            speedBtn.setText(formatSpeed(VtmGoSettings.getPlaybackSpeed())));
                }
            });
            LinearLayout.LayoutParams gearLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            gearLp.leftMargin = (int) (6 * density);
            controlsRow.addView(gearBtn, insertIdx + 1, gearLp);
        } catch (Throwable ignored) {
        }
    }

    private static void attachSwipeGestureHandler(
            FrameLayout playerView,
            Context ctx,
            float density,
            TextView hudView,
            Runnable hideHudRunnable
    ) {
        final float touchSlop = 22 * density;
        final AudioManager audioManager = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);

        // We attach a transparent gesture-observer view at index 0 of our overlay? No:
        // hooking dispatchTouchEvent is cleanest, or listening on playerView via OnTouchListener
        // fallback. Here we observe via a lightweight OnTouchListener on a child or playerView.
        // Because BaseVideoPlayerView may already have PinchOnTouchListener, we chain it!
        final View.OnTouchListener existingListener = getExistingTouchListener(playerView);

        playerView.setOnTouchListener(new View.OnTouchListener() {
            private float downX, downY;
            private boolean isVerticalDragging = false;
            private boolean isLeftSide = false;
            private float startBrightness = 0.5f;
            private int startVolume = 0;
            private int maxVolume = 15;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (VtmGoSettings.isSwipeGesturesEnabled() && event.getPointerCount() == 1) {
                    int action = event.getActionMasked();
                    if (action == MotionEvent.ACTION_DOWN) {
                        downX = event.getX();
                        downY = event.getY();
                        isVerticalDragging = false;
                        isLeftSide = downX < (v.getWidth() * 0.5f);
                        Activity act = findActivity(ctx);
                        if (act != null && act.getWindow() != null) {
                            float b = act.getWindow().getAttributes().screenBrightness;
                            startBrightness = (b < 0f) ? 0.5f : b;
                        }
                        if (audioManager != null) {
                            maxVolume = Math.max(1, audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                            startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
                        }
                    } else if (action == MotionEvent.ACTION_MOVE) {
                        float dx = event.getX() - downX;
                        float dy = downY - event.getY(); // up = positive
                        if (!isVerticalDragging && Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx) * 1.5f) {
                            isVerticalDragging = true;
                        }
                        if (isVerticalDragging) {
                            float height = Math.max(1f, v.getHeight() * 0.65f);
                            float deltaFraction = dy / height;
                            if (isLeftSide) {
                                Activity act = findActivity(ctx);
                                if (act != null && act.getWindow() != null) {
                                    float newBrightness = Math.max(0.01f, Math.min(1.0f, startBrightness + deltaFraction));
                                    Window window = act.getWindow();
                                    WindowManager.LayoutParams attrs = window.getAttributes();
                                    attrs.screenBrightness = newBrightness;
                                    window.setAttributes(attrs);
                                    int pct = Math.round(newBrightness * 100f);
                                    showHud(hudView, hideHudRunnable, "☀ " + pct + "%");
                                }
                            } else if (audioManager != null) {
                                int newVol = Math.max(0, Math.min(maxVolume,
                                        Math.round(startVolume + deltaFraction * maxVolume)));
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0);
                                int pct = Math.round((newVol * 100f) / maxVolume);
                                showHud(hudView, hideHudRunnable, "🔊 " + pct + "%");
                            }
                            return true;
                        }
                    } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                        if (isVerticalDragging) {
                            isVerticalDragging = false;
                            return true;
                        }
                    }
                }
                return existingListener != null && existingListener.onTouch(v, event);
            }
        });
    }

    private static View.OnTouchListener getExistingTouchListener(View view) {
        try {
            Method getListenerInfo = View.class.getDeclaredMethod("getListenerInfo");
            getListenerInfo.setAccessible(true);
            Object listenerInfo = getListenerInfo.invoke(view);
            if (listenerInfo != null) {
                Field f = listenerInfo.getClass().getDeclaredField("mOnTouchListener");
                f.setAccessible(true);
                Object l = f.get(listenerInfo);
                if (l instanceof View.OnTouchListener) {
                    return (View.OnTouchListener) l;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void showHud(TextView hudView, Runnable hideRunnable, String text) {
        MAIN_HANDLER.removeCallbacks(hideRunnable);
        hudView.setText(text);
        hudView.setVisibility(View.VISIBLE);
        MAIN_HANDLER.postDelayed(hideRunnable, 1100);
    }

    private static String formatSpeed(float speed) {
        if (speed == (int) speed) {
            return (int) speed + ".0x";
        }
        return speed + "x";
    }

    private static String shortAspectLabel(int mode) {
        switch (mode) {
            case VtmGoSettings.ASPECT_FILL: return "Fill";
            case VtmGoSettings.ASPECT_ZOOM: return "Zoom";
            case VtmGoSettings.ASPECT_4_3: return "4:3";
            case VtmGoSettings.ASPECT_16_9: return "16:9";
            default: return "Fit";
        }
    }

    private static String shortQualityLabel(int mode) {
        if (mode == VtmGoSettings.QUALITY_AUTO) return "Auto";
        if (mode == VtmGoSettings.QUALITY_FORCE_MAX) return "Max";
        return mode + "p";
    }

    private static Activity findActivity(Context context) {
        Context c = context;
        while (c instanceof ContextWrapper) {
            if (c instanceof Activity) return (Activity) c;
            c = ((ContextWrapper) c).getBaseContext();
        }
        return null;
    }

    private static Field findField(Class<?> clazz, String name) {
        Class<?> c = clazz;
        while (c != null) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static void setFieldValue(Object target, String name, Object value) {
        try {
            Field f = findField(target.getClass(), name);
            if (f != null) {
                f.setAccessible(true);
                f.set(target, value);
            }
        } catch (Throwable ignored) {
        }
    }

    private static Integer getIntFieldValue(Object target, String name) {
        try {
            Field f = findField(target.getClass(), name);
            if (f != null) {
                f.setAccessible(true);
                Object v = f.get(target);
                if (v instanceof Integer) return (Integer) v;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
