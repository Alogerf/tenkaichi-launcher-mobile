package net.kdt.pojavlaunch.customcontrols.buttons;

import static net.kdt.pojavlaunch.LwjglGlfwKeycode.GLFW_KEY_UNKNOWN;
import static org.lwjgl.glfw.CallbackBridge.sendKeyPress;
import static org.lwjgl.glfw.CallbackBridge.sendMouseButton;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import net.kdt.pojavlaunch.LwjglGlfwKeycode;
import net.kdt.pojavlaunch.MainActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.customcontrols.ControlData;
import net.kdt.pojavlaunch.customcontrols.ControlLayout;
import net.kdt.pojavlaunch.customcontrols.handleview.EditControlSideDialog;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

import org.lwjgl.glfw.CallbackBridge;

@SuppressLint({"ViewConstructor", "AppCompatCustomView"})
public class ControlButton extends TextView implements ControlInterface {
    private final Paint mRectPaint = new Paint();
    protected ControlData mProperties;
    private final ControlLayout mControlLayout;

    /* Cache value from the ControlData radius for drawing purposes */
    private float mComputedRadius;

    protected boolean mIsToggled = false;
    protected boolean mIsPointerOutOfBounds = false;

    public ControlButton(ControlLayout layout, ControlData properties) {
        super(layout.getContext());
        mControlLayout = layout;
        setGravity(Gravity.CENTER);
        setAllCaps(LauncherPreferences.PREF_BUTTON_ALL_CAPS);
        setTextColor(Color.WHITE);
        setPadding(4, 4, 4, 4);
        setTextSize(14); // Nullify the default size setting
        setOutlineProvider(null); // Disable shadow casting, removing one drawing pass

        //setOnLongClickListener(this);

        //When a button is created, the width/height has yet to be processed to fit the scaling.
        setProperties(preProcessProperties(properties, layout));

        injectBehaviors();
    }

    @Override
    public View getControlView() {return this;}

    public ControlData getProperties() {
        return mProperties;
    }

    public void setProperties(ControlData properties, boolean changePos) {
        mProperties = properties;
        ControlInterface.super.setProperties(properties, changePos);
        mComputedRadius = ControlInterface.super.computeCornerRadius(mProperties.cornerRadius);

        if (mProperties.isToggle) {
            //For the toggle layer
            final TypedValue value = new TypedValue();
            getContext().getTheme().resolveAttribute(R.attr.colorAccent, value, true);
            mRectPaint.setColor(value.data);
            mRectPaint.setAlpha(128);
        } else {
            mRectPaint.setColor(Color.WHITE);
            mRectPaint.setAlpha(60);
        }

        setText(properties.name);
        applyTenkaichiHudStyle(properties);
    }

    private void applyTenkaichiHudStyle(ControlData properties) {
        if (properties == null || properties.name == null) {
            setCompoundDrawables(null, null, null, null);
            return;
        }
        String key = properties.name.trim().toUpperCase(java.util.Locale.ROOT);
        int iconRes = 0;
        switch (key) {
            case "BATER": iconRes = R.drawable.ic_hud_attack; break;
            case "DEF": iconRes = R.drawable.ic_hud_defend; break;
            case "TP": iconRes = R.drawable.ic_hud_tp; break;
            case "DASH": iconRes = R.drawable.ic_hud_dash; break;
            case "PULAR": iconRes = R.drawable.ic_hud_jump; break;
            case "CARREGAR":
            case "KI":
                iconRes = R.drawable.ic_hud_ki;
                break;
            case "FORMAS":
            case "TRANSF": iconRes = R.drawable.ic_hud_transf; break;
            case "VOAR": iconRes = R.drawable.ic_hud_fly; break;
            case "PODERES":
            case "KI 1":
            case "KI 2":
            case "KI 3":
            case "KI 4":
                iconRes = R.drawable.ic_hud_powers;
                break;
            case "AGACH": iconRes = R.drawable.ic_hud_crouch; break;
            case "MIRA": iconRes = R.drawable.ic_hud_lock; break;
            case "CHAT": iconRes = R.drawable.ic_hud_chat; break;
            case "WARPS": iconRes = R.drawable.ic_hud_warps; break;
            case "MOUSE": iconRes = R.drawable.ic_hud_mouse; break;
        }
        if (iconRes == 0) {
            setCompoundDrawables(null, null, null, null);
            setTextColor(Color.WHITE);
            setIncludeFontPadding(false);
            setMaxLines(1);
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            return;
        }

        Drawable raw = ContextCompat.getDrawable(getContext(), iconRes);
        if (raw == null) return;
        Drawable d = DrawableCompat.wrap(raw.mutate());
        boolean darkOnAmber = "BATER".equals(key);
        int fgColor = darkOnAmber ? Color.parseColor("#09090B") : Color.WHITE;
        DrawableCompat.setTint(d, fgColor);

        boolean isCompact = "MIRA".equals(key) || "CHAT".equals(key) || "WARPS".equals(key);
        int iconDp = isCompact ? 13 : ("BATER".equals(key) ? 22 : 18);
        int iconPx = Math.round(net.kdt.pojavlaunch.Tools.dpToPx(iconDp));
        d.setBounds(0, 0, iconPx, iconPx);

        int padPx = Math.round(net.kdt.pojavlaunch.Tools.dpToPx(2));
        setPadding(padPx, padPx, padPx, padPx);
        setIncludeFontPadding(false);
        setMaxLines(1);

        if (isCompact) {
            setCompoundDrawables(d, null, null, null);
            setCompoundDrawablePadding(Math.round(net.kdt.pojavlaunch.Tools.dpToPx(3)));
        } else {
            setCompoundDrawables(null, d, null, null);
            setCompoundDrawablePadding(Math.round(net.kdt.pojavlaunch.Tools.dpToPx(1)));
        }
        setTextColor(fgColor);
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (mIsToggled || (!mProperties.isToggle && isActivated()))
            canvas.drawRoundRect(0, 0, getWidth(), getHeight(), mComputedRadius, mComputedRadius, mRectPaint);
    }


    public void loadEditValues(EditControlSideDialog editControlPopup){
        editControlPopup.loadValues(getProperties());
    }

    /** Add another instance of the ControlButton to the parent layout */
    public void cloneButton(){
        ControlData cloneData = new ControlData(getProperties());
        cloneData.dynamicX = "0.5 * ${screen_width}";
        cloneData.dynamicY = "0.5 * ${screen_height}";
        ((ControlLayout) getParent()).addControlButton(cloneData);
    }

    /** Remove any trace of this button from the layout */
    public void removeButton() {
        getControlLayoutParent().getLayout().mControlDataList.remove(getProperties());
        getControlLayoutParent().removeView(this);
    }


    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()){
            case MotionEvent.ACTION_MOVE:
                //Send the event to be taken as a mouse action
                if(getProperties().passThruEnabled && CallbackBridge.isGrabbing()){
                    View gameSurface = getControlLayoutParent().getGameSurface();
                    if(gameSurface != null) gameSurface.dispatchTouchEvent(event);
                }

                //If out of bounds
                if(event.getX() < getControlView().getLeft() || event.getX() > getControlView().getRight() ||
                        event.getY() < getControlView().getTop()  || event.getY() > getControlView().getBottom()){
                    if(getProperties().isSwipeable && !mIsPointerOutOfBounds){
                        //Remove keys
                        if(!triggerToggle()) {
                            sendKeyPresses(false);
                        }
                    }
                    mIsPointerOutOfBounds = true;
                    getControlLayoutParent().onTouch(this, event);
                    break;
                }

                //Else if we now are in bounds
                if(mIsPointerOutOfBounds) {
                    getControlLayoutParent().onTouch(this, event);
                    //RE-press the button
                    if(getProperties().isSwipeable && !getProperties().isToggle){
                        sendKeyPresses(true);
                    }
                }
                mIsPointerOutOfBounds = false;
                break;

            case MotionEvent.ACTION_DOWN: // 0
            case MotionEvent.ACTION_POINTER_DOWN: // 5
                if(!getProperties().isToggle){
                    sendKeyPresses(true);
                }
                break;

            case MotionEvent.ACTION_UP: // 1
            case MotionEvent.ACTION_CANCEL: // 3
            case MotionEvent.ACTION_POINTER_UP: // 6
                if(getProperties().passThruEnabled){
                    View gameSurface = getControlLayoutParent().getGameSurface();
                    if(gameSurface != null) gameSurface.dispatchTouchEvent(event);
                }
                if(mIsPointerOutOfBounds) getControlLayoutParent().onTouch(this, event);
                mIsPointerOutOfBounds = false;

                if(!triggerToggle()) {
                    sendKeyPresses(false);
                }
                break;

            default:
                return false;
        }

        return super.onTouchEvent(event);
    }



    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    public boolean triggerToggle(){
        //returns true a the toggle system is triggered
        if(mProperties.isToggle){
            mIsToggled = !mIsToggled;
            invalidate();
            sendKeyPresses(mIsToggled);
            return true;
        }
        return false;
    }

    public void sendKeyPresses(boolean isDown){
        setActivated(isDown);
        for(int keycode : mProperties.keycodes){
            if(keycode >= GLFW_KEY_UNKNOWN){
                sendKeyPress(keycode, CallbackBridge.getCurrentMods(), isDown);
                CallbackBridge.setModifiers(keycode, isDown);
            }else{
                Log.i("punjabilauncher", "sendSpecialKey("+keycode+","+isDown+")");
                sendSpecialKey(keycode, isDown);
            }
        }
    }

    private void sendSpecialKey(int keycode, boolean isDown){
        switch (keycode) {
            case ControlData.SPECIALBTN_KEYBOARD:
                if(isDown) MainActivity.switchKeyboardState();
                break;

            case ControlData.SPECIALBTN_TOGGLECTRL:
                if(isDown)getControlLayoutParent().toggleControlVisible();
                break;

            case ControlData.SPECIALBTN_VIRTUALMOUSE:
                if(isDown) MainActivity.toggleMouse(getContext());
                break;

            case ControlData.SPECIALBTN_MOUSEPRI:
                sendMouseButton(LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_LEFT, isDown);
                break;

            case ControlData.SPECIALBTN_MOUSEMID:
                sendMouseButton(LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_MIDDLE, isDown);
                break;

            case ControlData.SPECIALBTN_MOUSESEC:
                sendMouseButton(LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_RIGHT, isDown);
                break;

            case ControlData.SPECIALBTN_SCROLLDOWN:
                if (!isDown) CallbackBridge.sendScroll(0, 1d);
                break;

            case ControlData.SPECIALBTN_SCROLLUP:
                if (!isDown) CallbackBridge.sendScroll(0, -1d);
                break;
            case ControlData.SPECIALBTN_MENU:
                mControlLayout.notifyAppMenu();
                break;

            case ControlData.SPECIALBTN_WARPS:
                if (isDown) triggerWarpsMacro();
                break;
        }
    }

    private void triggerWarpsMacro() {
        new Thread(() -> {
            try {
                CallbackBridge.sendKeyPress(LwjglGlfwKeycode.GLFW_KEY_T);
                Thread.sleep(110);
                String cmd = "/warps";
                for (int i = 0; i < cmd.length(); i++) {
                    CallbackBridge.sendChar(cmd.charAt(i), 0);
                    Thread.sleep(12);
                }
                Thread.sleep(50);
                CallbackBridge.sendKeyPress(LwjglGlfwKeycode.GLFW_KEY_ENTER);
            } catch (InterruptedException ignored) {}
        }, "TkWarpsMacro").start();
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }
}
