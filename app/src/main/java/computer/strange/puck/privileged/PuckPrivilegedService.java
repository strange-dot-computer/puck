package computer.strange.puck.privileged;

import static java.lang.invoke.MethodType.methodType;

import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;

/** Loaded by Shizuku in its UserService process. */
public final class PuckPrivilegedService extends IPuckPrivilegedService.Stub {
    private static final String TAG = "PuckPrivileged";
    private static final int INJECT_MODE_ASYNC = 0;

    private final MethodHandle inject;
    private final MethodHandle setDisplayId;
    private final MethodHandle setActionButton;
    private final MethodHandle getImePolicy;
    private final MethodHandle setImePolicy;
    private final MethodHandle getDisplayInfo;
    private final MethodHandle getUniqueId;

    // Binder serializes the one-way motion transactions on this Stub.
    private final MotionEvent.PointerProperties[] properties = {new MotionEvent.PointerProperties()};
    private final MotionEvent.PointerCoords[] coordinates = {new MotionEvent.PointerCoords()};

    public PuckPrivilegedService() throws Throwable {
        var lookup = MethodHandles.publicLookup();
        var getService = Class.forName("android.os.ServiceManager").getMethod("getService", String.class);
        Class<?> input = Class.forName("android.hardware.input.IInputManager");
        Class<?> window = Class.forName("android.view.IWindowManager");
        Class<?> display = Class.forName("android.hardware.display.IDisplayManager");
        Class<?> displayInfo = Class.forName("android.view.DisplayInfo");

        Object inputManager = systemInterface(getService, input, "input");
        Object windowManager = systemInterface(getService, window, "window");
        Object displayManager = systemInterface(getService, display, "display");

        inject = lookup.findVirtual(input, "injectInputEvent",
                methodType(boolean.class, InputEvent.class, int.class)).bindTo(inputManager);
        setDisplayId = lookup.findVirtual(InputEvent.class, "setDisplayId",
                methodType(void.class, int.class));
        setActionButton = lookup.findVirtual(MotionEvent.class, "setActionButton",
                methodType(void.class, int.class));
        getImePolicy = lookup.findVirtual(window, "getDisplayImePolicy",
                methodType(int.class, int.class)).bindTo(windowManager);
        setImePolicy = lookup.findVirtual(window, "setDisplayImePolicy",
                methodType(void.class, int.class, int.class)).bindTo(windowManager);
        getDisplayInfo = lookup.findVirtual(display, "getDisplayInfo",
                methodType(displayInfo, int.class)).bindTo(displayManager)
                .asType(methodType(Object.class, int.class));
        getUniqueId = lookup.findGetter(displayInfo, "uniqueId", String.class)
                .asType(methodType(String.class, Object.class));
    }

    @Override
    public void injectMotionEvent(int displayId, long downTime, long eventTime, int action,
                                  float x, float y, boolean stylus, boolean pressed,
                                  int button, int actionButton) {
        var coords = preparePointer(x, y, stylus);
        coords.pressure = pressed ? 1f : 0f;
        coords.size = 1f;
        injectMotion(displayId, downTime, eventTime, action,
                stylus ? InputDevice.SOURCE_STYLUS : InputDevice.SOURCE_MOUSE,
                !stylus && pressed ? button : 0, actionButton);
    }

    @Override
    public void injectScrollEvent(int displayId, float x, float y, float hScroll, float vScroll) {
        var coords = preparePointer(x, y, false);
        coords.setAxisValue(MotionEvent.AXIS_HSCROLL, hScroll);
        coords.setAxisValue(MotionEvent.AXIS_VSCROLL, vScroll);
        long now = SystemClock.uptimeMillis();
        injectMotion(displayId, now, now, MotionEvent.ACTION_SCROLL, InputDevice.SOURCE_MOUSE, 0, 0);
    }

    @Override
    public boolean injectKeyEvent(int displayId, int keyCode) {
        long downTime = SystemClock.uptimeMillis();
        try {
            boolean down = inject(displayId, new KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, 0));
            boolean up = inject(displayId, new KeyEvent(
                    downTime, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, keyCode, 0));
            return down && up;
        } catch (Throwable error) {
            throw operationFailed("inject key", error);
        }
    }

    @Override
    public int getDisplayImePolicy(int displayId) {
        try {
            return (int) getImePolicy.invokeExact(displayId);
        } catch (Throwable error) {
            throw operationFailed("get display IME policy", error);
        }
    }

    @Override
    public void setDisplayImePolicy(int displayId, int policy) {
        try {
            setImePolicy.invokeExact(displayId, policy);
        } catch (Throwable error) {
            throw operationFailed("set display IME policy", error);
        }
    }

    @Override
    public String getDisplayUniqueId(int displayId) {
        try {
            Object info = (Object) getDisplayInfo.invokeExact(displayId);
            return info == null ? null : (String) getUniqueId.invokeExact(info);
        } catch (Throwable error) {
            throw operationFailed("get display unique ID", error);
        }
    }

    @Override
    public void destroy() {
        System.exit(0);
    }

    private MotionEvent.PointerCoords preparePointer(float x, float y, boolean stylus) {
        properties[0].id = 0;
        properties[0].toolType = stylus ? MotionEvent.TOOL_TYPE_STYLUS : MotionEvent.TOOL_TYPE_MOUSE;
        var coords = coordinates[0];
        coords.clear();
        coords.x = x;
        coords.y = y;
        return coords;
    }

    private void injectMotion(int displayId, long downTime, long eventTime, int action,
                              int source, int buttonState, int actionButton) {
        var event = MotionEvent.obtain(downTime, eventTime, action, 1, properties, coordinates,
                0, buttonState, 1f, 1f, 0, 0, source, 0);
        try {
            if (actionButton != 0) {
                setActionButton.invokeExact(event, actionButton);
            }
            if (!inject(displayId, event)) {
                Log.w(TAG, "InputManager rejected motion action " + action + " on display " + displayId);
            }
        } catch (Throwable error) {
            Log.w(TAG, "Unable to inject motion", error);
        } finally {
            event.recycle();
        }
    }

    private boolean inject(int displayId, InputEvent event) throws Throwable {
        setDisplayId.invokeExact(event, displayId);
        return (boolean) inject.invokeExact(event, INJECT_MODE_ASYNC);
    }

    private static Object systemInterface(Method getService, Class<?> type, String name)
            throws ReflectiveOperationException {
        var binder = (IBinder) getService.invoke(null, name);
        var stub = Class.forName(type.getName() + "$Stub");
        return stub.getMethod("asInterface", IBinder.class).invoke(null, binder);
    }

    private static IllegalStateException operationFailed(String operation, Throwable error) {
        Log.w(TAG, "Unable to " + operation, error);
        return new IllegalStateException("Unable to " + operation, error);
    }
}
