package app.sakixi;

interface IShell {
    String exec(String command) = 1;
    // Set the brightness, 0 to 1 on the slider scale; isFinal = false is temporary, without a ramp.
    boolean setBrightness(float slider, boolean isFinal) = 2;
    void destroy() = 16777114; // Code required by Shizuku.
}
