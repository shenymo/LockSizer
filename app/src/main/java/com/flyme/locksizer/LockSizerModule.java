package com.flyme.locksizer;

import android.content.Context;
import android.util.Log;
import android.view.View;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

public final class LockSizerModule extends XposedModule {
    private static final String TAG = "LockSizer";
    private static final String SYSTEM_UI = "com.android.systemui";
    private static final String AUTO_COLOR_UTIL_CLASS =
            "com.flyme.keyguard.autocolor.AutoColorUtil";
    private static final String DATE_CONTAINER_ID_NAME = "date_box_and_keyguard_lunar_date";
    private static final String FACE_ANIMATOR_ID_NAME = "face_animator_view";
    private static final String[] CLOCK_CLASS_NAMES = {
            "com.flyme.keyguard.clock.DigitalClockAndWeatherForLockScreen",
            "com.flyme.keyguard.clock.FlymeDigitalClockLockScreen"
    };

    @Override
    public void onPackageLoaded(XposedModuleInterface.PackageLoadedParam param) {
        if (!param.isFirstPackage() || !SYSTEM_UI.equals(param.getPackageName())) {
            return;
        }
        ModuleConfig.attachToModule(this);
        hookLockscreenClockFactories(param.getDefaultClassLoader());
        hookLockscreenDateContainers(param.getDefaultClassLoader());
        hookFaceAnimatorViews(param.getDefaultClassLoader());
    }

    private void hookLockscreenClockFactories(ClassLoader loader) {
        for (String className : CLOCK_CLASS_NAMES) {
            try {
                Class<?> clazz = Class.forName(className, false, loader);
                Method method = clazz.getDeclaredMethod("getTimeView", char.class, int.class);
                method.setAccessible(true);
                hook(method).intercept(chain -> {
                    Object result = chain.proceed();
                    applyConfiguredAlpha(asView(result));
                    return result;
                });
            } catch (Throwable t) {
                log(Log.WARN, TAG, "Failed to hook " + className + ".getTimeView", t);
            }
        }
    }

    private void hookLockscreenDateContainers(ClassLoader loader) {
        for (String className : CLOCK_CLASS_NAMES) {
            try {
                Class<?> clazz = Class.forName(className, false, loader);
                Method method = clazz.getDeclaredMethod("onFinishInflate");
                method.setAccessible(true);
                hook(method).intercept(chain -> {
                    Object result = chain.proceed();
                    applyAlphaToNamedChild(chain.getThisObject(), DATE_CONTAINER_ID_NAME);
                    return result;
                });
            } catch (Throwable t) {
                log(Log.WARN, TAG, "Failed to hook " + className + ".onFinishInflate", t);
            }
        }
    }

    private void hookFaceAnimatorViews(ClassLoader loader) {
        try {
            Class<?> sectionClass = Class.forName(
                    "com.flyme.systemui.keyguard.ui.view.layout.sections.FaceRecognitionSection",
                    false,
                    loader);
            Class<?> constraintLayoutClass = Class.forName(
                    "androidx.constraintlayout.widget.ConstraintLayout",
                    false,
                    loader);
            Method addViews = sectionClass.getDeclaredMethod("addViews", constraintLayoutClass);
            addViews.setAccessible(true);
            hook(addViews).intercept(chain -> {
                Object result = chain.proceed();
                applyAlphaToNamedChild(chain.getArg(0), FACE_ANIMATOR_ID_NAME);
                return result;
            });
        } catch (Throwable t) {
            log(Log.WARN, TAG, "Failed to hook FaceRecognitionSection.addViews", t);
        }
        try {
            Class<?> faceViewClass = Class.forName(
                    "com.flyme.systemui.facerecognition.FaceRecognitionAnimationView",
                    false,
                    loader);
            Method setFaceColorFilter = faceViewClass.getDeclaredMethod("setFaceColorFilter", int.class);
            setFaceColorFilter.setAccessible(true);
            hook(setFaceColorFilter).intercept(chain -> {
                Object target = chain.getThisObject();
                int requestedColor = ((Integer) chain.getArg(0)).intValue();
                if (target instanceof View) {
                    int forcedColor = resolveCurrentTimeColor(((View) target).getContext(), requestedColor);
                    return chain.proceed(new Object[]{Integer.valueOf(forcedColor)});
                }
                return chain.proceed();
            });
        } catch (Throwable t) {
            log(Log.WARN, TAG, "Failed to hook FaceRecognitionAnimationView.setFaceColorFilter", t);
        }
        try {
            Class<?> faceViewClass = Class.forName(
                    "com.flyme.systemui.facerecognition.FaceRecognitionAnimationView",
                    false,
                    loader);
            Method setVisible = faceViewClass.getDeclaredMethod("setVisible", boolean.class);
            setVisible.setAccessible(true);
            hook(setVisible).intercept(chain -> {
                Object result = chain.proceed();
                applyConfiguredAlpha(asView(chain.getThisObject()));
                return result;
            });
        } catch (Throwable t) {
            log(Log.WARN, TAG, "Failed to hook FaceRecognitionAnimationView.setVisible", t);
        }
    }

    private static View asView(Object object) {
        return object instanceof View ? (View) object : null;
    }

    private static void applyConfiguredAlpha(View view) {
        if (view == null) {
            return;
        }
        view.setAlpha(ModuleConfig.getClockAlphaFraction());
    }

    private static void applyAlphaToNamedChild(Object maybeRoot, String idName) {
        if (!(maybeRoot instanceof View) || idName == null) {
            return;
        }
        View root = (View) maybeRoot;
        Context context = root.getContext();
        if (context == null) {
            return;
        }
        int viewId = context.getResources().getIdentifier(idName, "id", SYSTEM_UI);
        if (viewId == 0) {
            return;
        }
        View target = root.findViewById(viewId);
        applyConfiguredAlpha(target);
    }

    private static int resolveCurrentTimeColor(Context context, int fallback) {
        if (context == null) {
            return fallback;
        }
        try {
            ClassLoader loader = context.getClassLoader();
            if (loader == null) {
                loader = LockSizerModule.class.getClassLoader();
            }
            Class<?> autoColorUtilClass = Class.forName(AUTO_COLOR_UTIL_CLASS, false, loader);
            Method getInstance = autoColorUtilClass.getDeclaredMethod("getInstance", Context.class);
            getInstance.setAccessible(true);
            Object autoColorUtil = getInstance.invoke(null, context);
            if (autoColorUtil == null) {
                return fallback;
            }
            Method getCurrentColor = autoColorUtilClass.getDeclaredMethod(
                    "getCurrentColor",
                    boolean.class,
                    int.class);
            getCurrentColor.setAccessible(true);
            Object color = getCurrentColor.invoke(autoColorUtil, true, 2);
            return color instanceof Integer ? (Integer) color : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
