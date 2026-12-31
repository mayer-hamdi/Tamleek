package com.meyer.unified;
interface IVdService {
    String createDisplay(int width, int height, int dpi) = 1;
    String launchWhatsApp(int displayId, String pkg, String number, String text) = 2;
    String pressBack(int displayId) = 3;
    String releaseDisplay() = 4;
    String launchImages(int displayId, String pkg, String number, String text, String urisCsv) = 5;
    String setKeepAwake(boolean on) = 6;
    String pulse() = 7;
    void destroy() = 16777114;
}
