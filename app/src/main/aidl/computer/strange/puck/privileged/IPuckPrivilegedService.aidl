package computer.strange.puck.privileged;

interface IPuckPrivilegedService {
    oneway void injectMotionEvent(int displayId, long downTime, long eventTime, int action,
                                  float x, float y, boolean stylus, boolean pressed,
                                  int button, int actionButton) = 0;
    oneway void injectScrollEvent(int displayId, float x, float y, float hScroll, float vScroll) = 1;
    boolean injectKeyEvent(int displayId, int keyCode) = 2;
    int getDisplayImePolicy(int displayId) = 3;
    void setDisplayImePolicy(int displayId, int policy) = 4;
    @nullable String getDisplayUniqueId(int displayId) = 5;

    // Shizuku calls this transaction when removing the UserService.
    oneway void destroy() = 16777114;
}
