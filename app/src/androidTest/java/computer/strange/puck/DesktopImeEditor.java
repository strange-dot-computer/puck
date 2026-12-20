package computer.strange.puck;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Gravity;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.EditText;
import android.widget.FrameLayout;

public class DesktopImeEditor extends Activity {
    private static final String HIDE_IME = "computer.strange.puck.test.HIDE_DESKTOP_IME";
    private static final String FINISH_EDITOR = "computer.strange.puck.test.FINISH_DESKTOP_EDITOR";

    private EditText editor;
    private String inputCapture;

    private final BroadcastReceiver commands = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (FINISH_EDITOR.equals(intent.getAction())) {
                finishAndRemoveTask();
            } else if (HIDE_IME.equals(intent.getAction()) && editor != null) {
                WindowInsetsController controller = editor.getWindowInsetsController();
                if (controller != null) {
                    controller.hide(WindowInsets.Type.ime());
                }
            }
        }
    };

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        inputCapture = getIntent().getStringExtra("capture_input");
        FrameLayout root = new FrameLayout(this);
        root.setFocusableInTouchMode(true);
        if (inputCapture == null) {
            editor = new EditText(this);
            editor.setContentDescription("Puck desktop test editor");
            editor.setSingleLine(true);
            root.addView(editor, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER));
        }
        setContentView(root);
        root.requestFocus();

        IntentFilter filter = new IntentFilter(HIDE_IME);
        filter.addAction(FINISH_EDITOR);
        registerReceiver(commands, filter, RECEIVER_EXPORTED);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && inputCapture != null) {
            record("focus");
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        return recordMotion(event) || super.dispatchTouchEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        return recordMotion(event) || super.dispatchGenericMotionEvent(event);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (inputCapture == null || event.getKeyCode() != KeyEvent.KEYCODE_DPAD_RIGHT) {
            return super.dispatchKeyEvent(event);
        }
        record("key " + event.getAction());
        return true;
    }

    private boolean recordMotion(MotionEvent event) {
        if (inputCapture == null) {
            return false;
        }
        record("motion " + event.getSource() + " " + event.getActionMasked() + " " + event.getActionButton()
                + " " + event.getAxisValue(MotionEvent.AXIS_HSCROLL) + " " + event.getAxisValue(MotionEvent.AXIS_VSCROLL));
        return true;
    }

    private void record(String event) {
        Log.i("PuckTestInput", inputCapture + " " + getDisplay().getDisplayId() + " " + event);
    }

    @Override
    public void onDestroy() {
        unregisterReceiver(commands);
        super.onDestroy();
    }
}
